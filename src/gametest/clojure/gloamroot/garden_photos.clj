(ns gloamroot.garden-photos
  "Builds a small garden in the real client, plants and aims a caster by hand, takes photos of it at work,
  then reopens the world to check it remembers."
  (:require [gloamroot.client.render :as render]
            [gloamroot.rules :as rules]
            [gloamroot.world :as world])
  (:import (java.util.function Function)
           (net.fabricmc.fabric.api.client.gametest.v1.context ClientGameTestContext TestSingleplayerContext)
           (net.fabricmc.fabric.api.client.gametest.v1.screenshot TestScreenshotOptions)
           (net.minecraft.client Minecraft Options)
           (net.minecraft.core BlockPos)
           (net.minecraft.server MinecraftServer)
           (net.minecraft.world Container)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.phys AABB)
           (org.apache.commons.lang3.function FailableConsumer FailableFunction)
           (gloamroot.shell LivingBlock)))

(set! *warn-on-reflection* true)

(def pool [0 -59 0])
(def caster [-6 -59 0])

(def garden
  ["gamerule send_command_feedback false" "gamerule advance_time false" "gamerule advance_weather false" "time set 12900" "weather clear"
   "fill -14 -60 -12 12 -60 12 grass_block"
   "fill 3 -60 -3 6 -60 2 farmland[moisture=7]"
   "fill 3 -59 -3 6 -59 2 wheat[age=1]"
   "setblock 0 -59 0 gloamroot:stillpool"
   "setblock 2 -59 -1 gloamroot:rainbell"
   "setblock 2 -59 1 gloamroot:rainbell"
   "setblock -8 -59 -1 gloamroot:emberbell"
   "setblock -8 -59 1 gloamroot:emberbell"
   "setblock -7 -59 -2 gloamroot:emberbell"])

(defn- commands! [^TestSingleplayerContext game commands]
  (doseq [^String c commands] (.runCommand (.getServer game) c)))

(defn- state-at [^TestSingleplayerContext game pos]
  (.computeOnServer (.getServer game)
                    (reify FailableFunction
                      (apply [_ server] (some-> (world/living-at (.overworld ^MinecraftServer server) pos) .data)))))

(defn- pool-mana [game] (some-> (state-at game pool) rules/mana))

(defn- fill! [^TestSingleplayerContext game pos amount]
  (.runOnServer (.getServer game)
                (reify FailableConsumer
                  (accept [_ server]
                    (let [e (world/living-at (.overworld ^MinecraftServer server) pos)]
                      (.remember e (assoc (.data e) :mana amount) true))))))

(defn- lands-at [^TestSingleplayerContext game]
  (.computeOnServer (.getServer game)
                    (reify FailableFunction
                      (apply [_ server]
                        (let [level (.overworld ^MinecraftServer server)]
                          (world/landing level caster (:aim (.data (world/living-at level caster)))))))))

(defn- check! [ok message] (when-not ok (throw (AssertionError. (str message)))))

(defn- use-on!
  "What a player does: look at a block and right-click it with something in hand."
  [^ClientGameTestContext context game item [x y z]]
  (commands! game [(str "item replace entity @a weapon.mainhand with " item)])
  (.waitTicks context 3)
  (.lookAt (.getInput context) (BlockPos. (int x) (int y) (int z)))
  (.waitTicks context 3)
  (.pressKey (.getInput context) ^Function (reify Function (apply [_ options] (.-keyUse ^Options options))))
  (.waitTicks context 6))

(defn- photo [^ClientGameTestContext context ^String title]
  (let [^TestScreenshotOptions options (.withSize (TestScreenshotOptions/of title) 1280 720)]
    (.takeScreenshot context options)))

(def workshop "A second pool, over a Changestone, away from the garden." [0 -59 8])

(defn- found-near
  "What lies within a block of a pool, as [item count place], measured from the pool's corner."
  [^TestSingleplayerContext game [x y z]]
  (.computeOnServer (.getServer game)
                    (reify FailableFunction
                      (apply [_ server]
                        (into []
                              (map (fn [^ItemEntity item]
                                     [(str (.getItem (.getItem item)))
                                      (.getCount (.getItem item))
                                      (mapv #(/ (Math/round (* 100.0 (- (double %1) (double %2)))) 100.0)
                                            [(.getX item) (.getY item) (.getZ item)] [x y z])]))
                              (.getEntitiesOfClass (.overworld ^MinecraftServer server) ItemEntity
                                                   (.inflate (AABB. (BlockPos. (int x) (int y) (int z))) 1.0)))))))

(defn- in-pool
  "How many of an item lie inside the basin."
  [found item]
  (reduce + (for [[it n [x y z]] found
                  :when (and (= it item) (< 0.0 x 1.0) (< 0.0 y 0.6) (< 0.0 z 1.0))]
              n)))

(defn- throw-in!
  "Looks at a block with n of something in hand and drops them one by one, as a player would."
  [^ClientGameTestContext context game item n [x y z]]
  (commands! game [(str "item replace entity @a weapon.mainhand with " item " " n)])
  (.waitTicks context 3)
  (.lookAt (.getInput context) (BlockPos. (int x) (int y) (int z)))
  (.waitTicks context 3)
  (dotimes [_ n]
    (.pressKey (.getInput context) ^Function (reify Function (apply [_ options] (.-keyDrop ^Options options))))
    (.waitTicks context 1)))

(defn- craft-by-hand! [^ClientGameTestContext context game]
  ;; From a few steps back, looking level: a lob.
  (commands! game ["setblock 0 -60 8 gloamroot:changestone" "setblock 0 -59 8 gloamroot:stillpool"
                   "gamemode survival @a" "tp @a 0.5 -59 10.9"])
  (.waitTicks context 5)
  (fill! game workshop 9500)
  (throw-in! context game "iron_ingot" 3 (update workshop 1 inc))
  (.lookAt (.getInput context) (BlockPos. 0 -59 8))
  (.waitTicks context 6)
  (dotimes [i 8]
    (.waitTicks context 3)
    (photo context (str "5-infusing-" i)))
  (.waitTicks context 30)
  ;; Minecraft scatters what you throw, and from here about one in ten flies over. A player would throw another.
  (loop [spare 7]
    (when (and (pos? spare) (not= 500 (:mana (state-at game workshop))))
      (throw-in! context game "iron_ingot" 1 (update workshop 1 inc))
      (.waitTicks context 30)
      (recur (dec spare))))
  (.lookAt (.getInput context) (BlockPos. 0 -59 8))
  (.waitTicks context 3)
  (photo context "6-dewsteel")
  (let [found (found-near game workshop)]
    (println "gloamroot: three ingots thrown in by hand became" found "leaving" (state-at game workshop))
    (check! (= 3 (in-pool found "gloamroot:dewsteel_ingot")) "thrown iron should land in the pool and change")
    (check! (= 500 (:mana (state-at game workshop))) "three Dewsteel should cost 9000"))
  ;; Right at the rim, looking down: a drop.
  (commands! game ["kill @e[type=item]" "tp @a 0.5 -59 9.4"])
  (fill! game workshop 100)
  (throw-in! context game "blaze_rod" 1 workshop)
  (.waitTicks context 26)
  (photo context "7-not-enough-mana")
  (let [found (found-near game workshop)]
    (println "gloamroot: a pool too poor for a blaze rod holds" found)
    (check! (= 1 (in-pool found "minecraft:blaze_rod")) "a blaze rod dropped at the rim should land in the pool and stay")))

;; --- the kitchen: a Hearthbell cooks, a Supperbell eats, a caster brings the mana back

(def kitchen-pool [-1 -59 -8])
(def kitchen-caster [3 -59 -8])
(def supper [4 -59 -7])

(defn- slot-of
  "What lies in the output of a furnace."
  [^TestSingleplayerContext game [x y z]]
  (.computeOnServer (.getServer game)
                    (reify FailableFunction
                      (apply [_ server]
                        (let [e (.getBlockEntity (.overworld ^MinecraftServer server) (BlockPos. (int x) (int y) (int z)))]
                          (str (.getItem ^Container e 2)))))))

(defn- cook-by-hand! [^ClientGameTestContext context ^TestSingleplayerContext game]
  (commands! game ["setblock -1 -59 -8 gloamroot:stillpool" "setblock 1 -59 -9 gloamroot:hearthbell"
                   "setblock 0 -59 -11 furnace[facing=south]{Items:[{Slot:0b,id:\"minecraft:potato\",count:8}]}"
                   "setblock 1 -59 -11 smoker[facing=south]{Items:[{Slot:0b,id:\"minecraft:beef\",count:8}]}"
                   "setblock 2 -59 -11 blast_furnace[facing=south]{Items:[{Slot:0b,id:\"minecraft:raw_gold\",count:8}]}"
                   "setblock 3 -59 -8 gloamroot:sporecaster" "setblock 4 -59 -7 gloamroot:supperbell"
                   "kill @e[type=item]" "gamemode survival @a" "tp @a 4.5 -59 -3.6"])
  (.runOnServer (.getServer game)
                (reify FailableConsumer
                  (accept [_ server] (world/aim-at! (.overworld ^MinecraftServer server) kitchen-caster [-0.5 -58.7 -7.5]))))
  (fill! game kitchen-pool 3000)
  ;; Three dishes, one at a time, thrown from a few steps back.
  (doseq [[i [dish wait]] (map-indexed vector [["bread" 84] ["cooked_chicken" 94] ["cooked_beef" 60]])]
    (throw-in! context game dish 1 (update supper 1 inc))
    (.lookAt (.getInput context) (BlockPos. 3 -59 -9))
    (.waitTicks context 36)
    (photo context (str "8-supper-" i))
    (.waitTicks context (- (int wait) 36)))
  (println "gloamroot: after bread, chicken and most of a steak the Supperbell has" (state-at game supper))
  (check! (= ["minecraft:cooked_beef" "minecraft:cooked_chicken" "minecraft:bread"] (:foods (state-at game supper)))
          "three dishes thrown by hand should all be eaten, in order")
  (commands! game ["gamemode spectator @a" "tp @a 1.2 -56.9 -4.3 180 28"])
  (.waitTicks context 8)
  (dotimes [i 5]
    (.waitTicks context 7)
    (photo context (str "9-kitchen-" i)))
  (let [cooked (mapv #(slot-of game [% -59 -11]) [0 1 2])]
    (println "gloamroot: the kitchen has made" cooked "and its caster holds" (rules/mana (state-at game kitchen-caster)))
    (check! (every? #(re-find #"baked_potato|cooked_beef|gold_ingot" %) cooked) "all three furnaces should cook")))

(defn- plant-by-hand! [^ClientGameTestContext context game]
  (commands! game ["gamemode creative @a" "tp @a -5.5 -59 2.2"])
  (.waitTicks context 5)
  (use-on! context game "gloamroot:sporecaster" (update caster 1 dec))
  (let [[x y z] (:aim (state-at game caster))]
    (println "gloamroot: planted by hand, facing" [x y z])
    (check! (and z (< (double z) -0.9) (= 0.0 y)) "a caster should face the way its planter does")
    (check! (nil? (lands-at game)) "facing north there is nothing to hit"))
  (commands! game ["tp @a -3 -59 2.6"])
  (.waitTicks context 5)
  (use-on! context game "gloamroot:dowsing_twig" caster)
  (use-on! context game "gloamroot:dowsing_twig" pool)
  (println "gloamroot: after two touches of the twig it faces" (:aim (state-at game caster)) "and lands at" (lands-at game))
  (check! (= pool (lands-at game)) "two touches of the twig should aim the caster at the pool"))

(defn- run-hoppers!
  "A chest of iron over a pool, with a Broomsedge beside it to sweep up. Then a pool that has run dry, with what it holds in plain view."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (commands! game ["gamemode spectator @a" "kill @e[type=item]"
                   "setblock 10 -59 12 gloamroot:stillpool" "setblock 11 -59 12 gloamroot:broomsedge" "setblock 12 -59 12 barrel"
                   "setblock 10 -58 12 hopper" "setblock 10 -57 12 chest"
                   "item replace block 10 -57 12 container.0 with iron_ingot 3"
                   "setblock 5 -59 12 gloamroot:stillpool" "setblock 5 -58 12 hopper"
                   "item replace block 5 -58 12 container.0 with iron_ingot 4"
                   "tp @a 11.2 -58.6 9.4 0 22"])
  (fill! game [10 -59 12] 10000)
  (fill! game [5 -59 12] 2900)
  (.waitTicks context 30)
  (photo context "17-hopper-fed")
  (.waitTicks context 60)
  (commands! game ["setblock 5 -58 12 air" "tp @a 5.5 -58.9 10.6 0 32"])
  (.waitTicks context 10)
  (photo context "18-waiting-for-mana")
  (fill! game [5 -59 12] 9000)
  (.waitTicks context 30)
  (photo context "19-made-and-waiting")
  (commands! game ["summon item 11.9 -58.5 11.3 {Item:{id:\"minecraft:cobblestone\",count:32}}" "tp @a 11.4 -59.5 10.2 0 24"])
  (.waitTicks context 45)
  (photo context "20-broomsedge")
  (let [barrel (.computeOnServer (.getServer game)
                                 (reify FailableFunction
                                   (apply [_ server]
                                     (let [^Container slots (.getBlockEntity (.overworld ^MinecraftServer server) (BlockPos. 12 -59 12))]
                                       (str (.getItem slots 0))))))]
    (println "gloamroot: the Broomsedge swept into the barrel" barrel)
    (check! (= "3 gloamroot:dewsteel_ingot" barrel) "three iron should end as three Dewsteel in the barrel")))

(defn- study!
  "Looks at a flower from a spot in the air, with something in hand. Returns whether its reach is shown."
  [^ClientGameTestContext context game item [x y z] from]
  (commands! game ["gamemode spectator @a" (str "tp @a " from) (str "item replace entity @a weapon.mainhand with " item)])
  (.waitTicks context 5)
  (.lookAt (.getInput context) (BlockPos. (int x) (int y) (int z)))
  (.waitTicks context 5)
  (.computeOnClient context (reify FailableFunction
                              (apply [_ client] (render/studied? (world/living-at (.-level ^Minecraft client) [x y z]))))))

(defn- show-reach! [^ClientGameTestContext context game]
  (doseq [[title pos from] [["21-reach-rainbell" [2 -59 1] "2.5 -57.2 4.6"]
                            ["22-reach-broomsedge" [11 -59 12] "11.5 -57.2 8.9"]]]
    (check! (false? (study! context game "stick" pos from)) "a stick should show nothing")
    (check! (true? (study! context game "gloamroot:dowsing_twig" pos from)) (str "the twig should show how far a flower reaches: " title))
    (photo context title)))

(defn- meet-by-hand!
  "Plants a Supperbell from the west. It should look back at its planter."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (commands! game ["gamemode creative @a" "tp @a -13.0 -59 8.5"])
  (.waitTicks context 5)
  (use-on! context game "gloamroot:supperbell" [-12 -60 8])
  (let [facing (.computeOnServer (.getServer game)
                                 (reify FailableFunction
                                   (apply [_ server]
                                     (let [state (.getBlockState (.overworld ^MinecraftServer server) (BlockPos. -12 -59 8))]
                                       (when (instance? LivingBlock (.getBlock state))
                                         (str (.getValue state LivingBlock/FACING)))))))]
    (println "gloamroot: a Supperbell planted from the west looks" facing)
    (photo context "10-face-to-face")
    (check! (= "west" facing) "a plant should look at whoever plants it")))

(defn- show-the-new!
  "The wild plants in a row, copper at its four ages beside gold and stone, and a root in a bank."
  [^ClientGameTestContext context game]
  (commands! game (concat ["gamemode spectator @a" "kill @e[type=item]" "fill -12 -59 16 12 -55 26 air" "fill -12 -60 16 12 -60 26 grass_block"
                           "fill 6 -59 23 11 -57 25 stone" "fill 6 -56 23 11 -56 25 grass_block"
                           "setblock 7 -58 22 gloamroot:greyroot[facing=north]" "setblock 9 -58 22 gloamroot:greyroot[facing=north,grown=false]"]
                          (map-indexed #(str "setblock " (- (* 2 (long %1)) 6) " -59 21 " %2)
                                       ["poppy" "gloamroot:duskwort" "gloamroot:cinderwort" "gloamroot:rillstar" "gloamroot:mawroot" "gloamroot:ashlily"])
                          (for [i (range 4)] (str "setblock " (- (* 2 (long i)) 11) " -59 18 gloamroot:copper_sporecaster[green=" i "]"))
                          (for [i (range 4)] (str "setblock " (- (* 2 (long i)) 2) " -59 18 gloamroot:copper_basin[green=" i "]"))
                          ["setblock -3 -59 18 gloamroot:sporecaster" "setblock 6 -59 18 gloamroot:stillpool"
                           "tp @a 1.5 -57.6 18.6 0 24"]))
  (.waitTicks context 30)
  (photo context "13-wild-plants")
  (doseq [i (range 4)] (fill! game [(- (* 2 (long i)) 2) -59 18] (* 500 (inc (long i)))))
  (commands! game ["tp @a 8.8 -57.8 19.4 0 12"])
  (.waitTicks context 10)
  (photo context "14-greyroot")
  (commands! game ["tp @a -7.6 -57.2 14.4 0 30"])
  (.waitTicks context 10)
  (photo context "15-copper-casters")
  (commands! game ["tp @a 1.6 -57.0 14.4 0 32"])
  (.waitTicks context 10)
  (photo context "16-copper-basins"))

(def pockets ["emberbell" "rainbell" "supperbell" "hearthbell" "broomsedge" "stillpool" "sporecaster" "changestone" "dewsteel_ingot" "dewpearl" "dowsing_twig"
              "duskwort" "cinderwort" "rillstar" "mawroot" "ashlily" "greyroot" "copper_sporecaster" "copper_basin"
              "copper_sporecaster[block_state={green:\"3\"}]" "copper_basin[block_state={green:\"3\"}]"])

(defn- turn-out-pockets!
  "Everything the mod adds, as it looks in the hand, the hotbar and the inventory."
  [^ClientGameTestContext context game]
  (let [toggle-hud  #(.runOnClient context (reify FailableConsumer (accept [_ client] (.toggle (.-hud (.-gui ^Minecraft client))))))
        inventory   (reify Function (apply [_ options] (.-keyInventory ^Options options)))]
    (commands! game (into ["clear @a" "gamemode survival @a" "tp @a 0.5 -59 5.5 180 10"]
                          (map-indexed (fn [i item] (str "item replace entity @a " (if (< i 9) (str "hotbar." i) (str "inventory." (- i 9))) " with gloamroot:" item)) pockets)))
    (toggle-hud)
    (.waitTicks context 10)
    ;; At the window's own size: Minecraft lays the hotbar out for the window, not for a larger photo.
    (.takeScreenshot context "11-hotbar")
    (.pressKey (.getInput context) ^Function inventory)
    (.waitTicks context 5)
    (.takeScreenshot context "12-inventory")
    (.pressKey (.getInput context) ^Function inventory)
    (.waitTicks context 3)
    (toggle-hud)))

(defn shoot [^ClientGameTestContext context]
  (with-open [game (.create (.worldBuilder context))]
    (commands! game garden)
    (.runOnClient context (reify FailableConsumer (accept [_ client] (.toggle (.-hud (.-gui ^Minecraft client))))))
    (.waitForChunksRender (.getConnection game))
    (plant-by-hand! context game)
    (photo context "1-aimed-by-hand")
    (commands! game ["gamemode spectator @a" "tp @a -3 -56.6 5.4 180 27"
                     "summon item -8.3 -58.5 0.5 {Item:{id:\"minecraft:coal\",count:16},PickupDelay:32767}"
                     "summon item -7.2 -58.5 -0.4 {Item:{id:\"minecraft:coal\",count:16},PickupDelay:32767}"])
    (.waitTicks context 60)
    (fill! game caster 900)
    (.waitTicks context 14)
    (dotimes [i 4]
      (.waitTicks context 7)
      (photo context (str "2-in-flight-" i)))
    (.waitTicks context 160)
    (photo context "3-garden-at-work")
    (commands! game ["tp @a -2.6 -58.6 2.6 122 14"])
    (.waitTicks context 6)
    (dotimes [i 4]
      (.waitTicks context 9)
      (photo context (str "4-the-caster-" i)))
    (println "gloamroot: pool filled by bursts alone" (pool-mana game))
    (craft-by-hand! context game)
    (cook-by-hand! context game)
    (run-hoppers! context game)
    (show-reach! context game)
    (meet-by-hand! context game)
    (show-the-new! context game)
    (turn-out-pockets! context game)
    (let [before (pool-mana game)
          save   (.getWorldSave game)]
      (when-not (pos? (long before)) (throw (AssertionError. "the pool should hold mana")))
      (def ^:private remembered [before save])))
  (let [[before ^net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save] remembered]
    (with-open [game (.open save)]
      (let [after (pool-mana game)]
        (println "gloamroot: pool before closing" before "after reopening" after)
        (when-not (and after (<= (abs (- (long before) (long after))) 400))
          (throw (AssertionError. (str "the pool forgot its mana: " before " -> " after))))))))
