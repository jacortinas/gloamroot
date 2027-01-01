(ns gloamroot.garden-photos
  "Builds a small garden in the real client, plants and aims a caster by hand, takes photos of it at work,
  then reopens the world to check it remembers."
  (:require [gloamroot.client.render :as render]
            [gloamroot.farm :as farm]
            [gloamroot.rules :as rules]
            [gloamroot.tree-farm :as tree-farm]
            [gloamroot.world :as world])
  (:import (java.util.function Function)
           (net.fabricmc.fabric.api.client.gametest.v1.context ClientGameTestContext TestSingleplayerContext)
           (net.fabricmc.fabric.api.client.gametest.v1.screenshot TestScreenshotOptions)
           (net.fabricmc.loader.api FabricLoader)
           (net.minecraft.client Minecraft Options)
           (net.minecraft.core BlockPos)
           (net.minecraft.server MinecraftServer)
           (net.minecraft.world Container)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.item ItemStack Items)
           (net.minecraft.world.phys AABB)
           (org.apache.commons.lang3.function FailableConsumer FailableFunction)
           (net.minecraft.world.item.crafting RecipeHolder RecipeMap)
           (gloamroot.shell Infusion LivingBlock)))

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
                   "setblock 3 -59 -8 gloamroot:strandcaster" "setblock 4 -59 -7 gloamroot:supperbell"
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
  (use-on! context game "gloamroot:strandcaster" (update caster 1 dec))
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
  "A chest of iron over a pool, with a Broomsedge beside it to sweep up. Then a pool that has run dry, with what it holds in plain view, and out of the Broomsedge's reach."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (commands! game ["gamemode spectator @a" "kill @e[type=item]"
                   "setblock 10 -59 12 gloamroot:stillpool" "setblock 11 -59 12 gloamroot:broomsedge" "setblock 12 -59 12 barrel"
                   "setblock 10 -58 12 hopper" "setblock 10 -57 12 chest"
                   "item replace block 10 -57 12 container.0 with iron_ingot 3"
                   "setblock 3 -59 12 gloamroot:stillpool" "setblock 3 -58 12 hopper"
                   "item replace block 3 -58 12 container.0 with iron_ingot 4"
                   "tp @a 11.2 -58.6 9.4 0 22"])
  (fill! game [10 -59 12] 10000)
  (fill! game [3 -59 12] 2900)
  (.waitTicks context 30)
  (photo context "17-hopper-fed")
  (.waitTicks context 60)
  (commands! game ["setblock 3 -58 12 air" "tp @a 3.5 -58.9 10.6 0 32"])
  (.waitTicks context 10)
  (photo context "18-waiting-for-mana")
  (fill! game [3 -59 12] 9000)
  (.waitTicks context 30)
  (photo context "19-made-and-waiting")
  (commands! game ["summon item 11.9 -58.5 11.3 {Item:{id:\"minecraft:cobblestone\",count:32}}" "tp @a 11.4 -59.5 10.2 0 24"])
  (.waitTicks context 62)
  (photo context "20-broomsedge")
  (let [barrel (.computeOnServer (.getServer game)
                                 (reify FailableFunction
                                   (apply [_ server]
                                     (let [^Container slots (.getBlockEntity (.overworld ^MinecraftServer server) (BlockPos. 12 -59 12))]
                                       (str (.getItem slots 0))))))]
    (println "gloamroot: the Broomsedge swept into the barrel" barrel)
    (check! (= "3 gloamroot:dewsteel_ingot" barrel) "three iron should end as three Dewsteel in the barrel")))

(defn- run-the-old-farm!
  "The farm from an old Botania guide, for ten seconds, and the crate from below."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [there (fn [pos] (mapv + pos [15 -60 1]))]
    (commands! game ["fill 13 -60 -2 25 -60 10 grass_block" "gamemode spectator @a" "tp @a 21.4 -56.4 8.6 148 27"])
    (.runOnServer (.getServer game)
                  (reify FailableConsumer
                    (accept [_ server]
                      (let [level (.overworld ^MinecraftServer server)
                            place (fn ^BlockPos [pos] (let [[x y z] (there pos)] (BlockPos. (int x) (int y) (int z))))]
                        (doseq [[pos block] farm/blocks] (.setBlock level (place pos) (farm/state block) 3))
                        (world/aim-at! level (there farm/caster) (world/middle (there farm/pool)))
                        (.setItem ^Container (.getBlockEntity level (place farm/chest)) 0 (ItemStack. Items/CHARCOAL 32))))))
    (.waitTicks context 200)
    (photo context "31-old-farm")
    (let [lit (count (filter #(pos? (long (:burn (state-at game (there %)) 0))) farm/flowers))]
      (println "gloamroot: ten seconds in, the old farm has" lit "flowers lit")
      (check! (<= 2 lit) "the crate should be feeding the flowers"))
    (commands! game ["tp @a 19.7 -60.8 4.5 90 -48"])
    (.waitTicks context 8)
    (photo context "32-crate-from-below")
    (commands! game ["tp @a 13.6 -57.6 6.4 -140 14"])
    (.waitTicks context 8)
    (photo context "33-redstone-side")))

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

;; --- a Forkthorn, and what the twig, Jade and JEI have to say

(def fork [0 -59 34])
(def fork-caster [-4 -59 38])
(def broom [8 -59 34])

(defn- fan-out!
  "A caster drinks from the pool beside it and fires into a Forkthorn, cornerwise. That feeds a pool, a Rainbell and more."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [toggle-hud #(.runOnClient context (reify FailableConsumer (accept [_ client] (.toggle (.-hud (.-gui ^Minecraft client))))))]
    (commands! game ["gamemode creative @a" "kill @e[type=item]" "fill -10 -60 28 12 -60 42 grass_block" "fill -10 -59 28 12 -55 42 air"
                     "setblock 0 -59 34 gloamroot:forkthorn" "setblock 4 -59 34 gloamroot:stillpool" "setblock 0 -59 30 gloamroot:stillpool"
                     "setblock -4 -59 34 gloamroot:rainbell" "setblock 0 -59 38 gloamroot:hearthbell"
                     "setblock -4 -59 38 gloamroot:strandcaster" "setblock -5 -59 38 gloamroot:stillpool"
                     "setblock 8 -59 34 gloamroot:broomsedge" "setblock 9 -59 34 barrel"
                     "tp @a -1.4 -59 36.6"])
    (.waitTicks context 10)
    (fill! game [-5 -59 38] 6000)
    (use-on! context game "gloamroot:dowsing_twig" fork-caster)
    (use-on! context game "gloamroot:dowsing_twig" fork)
    (check! (= fork (.computeOnServer (.getServer game)
                                      (reify FailableFunction
                                        (apply [_ server]
                                          (let [level (.overworld ^MinecraftServer server)]
                                            (world/landing level fork-caster (:aim (.data (world/living-at level fork-caster)))))))))
            "two touches of the twig should aim the caster at the Forkthorn")
    (commands! game ["gamemode spectator @a" "item replace entity @a weapon.mainhand with air" "tp @a -1.9 -57.0 36.6 218 34"])
    (.waitTicks context 60)
    (dotimes [i 6]
      (.waitTicks context 7)
      (photo context (str "23-forkthorn-" i)))
    ;; The flowers drink from the pools too, until they are full.
    (.waitTicks context 100)
    (println "gloamroot: a Forkthorn has fed" (mapv #(rules/mana (state-at game %)) [[4 -59 34] [0 -59 30] [-4 -59 34] [0 -59 38]]))
    (check! (every? #(pos? (rules/mana (state-at game %))) [[4 -59 34] [0 -59 30] [-4 -59 34] [0 -59 38]]) "it should feed all four")
    (commands! game ["gamemode creative @a" "tp @a 1.6 -59 36.0"])
    (.waitTicks context 5)
    (use-on! context game "gloamroot:dowsing_twig" fork)
    (check! (:turned (state-at game fork)) "the twig should turn a Forkthorn")
    (photo context "24-forkthorn-turned")
    (commands! game ["tp @a 7.4 -59 32.4"])
    (.waitTicks context 5)
    (use-on! context game "shears" broom)
    (check! (:snipped (state-at game broom)) "shears should cut a Broomsedge back")
    (use-on! context game "bone_meal" broom)
    (check! (not (:snipped (state-at game broom))) "bone meal should let it grow out")
    (use-on! context game "gloamroot:dowsing_twig" broom)
    (check! (nil? (:mode (state-at game broom))) "the twig alone should not change how it reads frames")
    (let [sneak (reify Function (apply [_ options] (.-keyShift ^Options options)))]
      (.holdKey (.getInput context) ^Function sneak)
      (use-on! context game "gloamroot:dowsing_twig" broom)
      (.releaseKey (.getInput context) ^Function sneak))
    (check! (= :except (:mode (state-at game broom))) "the twig should change how it reads frames")
    ;; With the HUD, for Jade.
    (commands! game ["item replace entity @a weapon.mainhand with gloamroot:dowsing_twig" "tp @a -2.6 -59 40.6"])
    (toggle-hud)
    (doseq [[title [x y z] from] [["25-bar-strandcaster" fork-caster "-2.6 -59 40.6"] ["26-bar-forkthorn" fork "2.2 -59 36.6"]
                                  ["27-bar-pool" [4 -59 34] "5.4 -59 36.6"] ["28-bar-broomsedge" broom "7.4 -59 31.6"]]]
      (commands! game [(str "tp @a " from)])
      (.waitTicks context 4)
      (.lookAt (.getInput context) (BlockPos. (int x) (int y) (int z)))
      (.waitTicks context 25)
      (.takeScreenshot context ^String title))
    (let [shown (.computeOnClient context
                                  (reify FailableFunction
                                    (apply [_ _]
                                      ;; The packaged game has no JEI, and must do without.
                                      (when (.isModLoaded (FabricLoader/getInstance) "jei")
                                        ((requiring-resolve 'gloamroot.client.jei/open!)))
                                      (count @@(requiring-resolve 'gloamroot.client.recipes/infusions)))))]
      (.waitTicks context 10)
      (.takeScreenshot context "29-jei")
      (println "gloamroot: the client knows" shown "infusions")
      (check! (= shown (.computeOnServer (.getServer game)
                                         (reify FailableFunction
                                           (apply [_ server]
                                             (let [found (.getRecipes (.getRecipeManager ^MinecraftServer server))
                                                   ;; Fabric adds a second getRecipes, which gives a map of them.
                                                   found (if (instance? RecipeMap found) (.values ^RecipeMap found) found)]
                                               (count (filter #(instance? Infusion (.value ^RecipeHolder %)) found)))))))
              "the client should be told of every infusion"))
    (.setScreen context (reify java.util.function.Supplier (get [_] nil)))
    (.waitTicks context 5)
    (toggle-hud)))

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
                          (for [i (range 4)] (str "setblock " (- (* 2 (long i)) 11) " -59 18 gloamroot:copper_strandcaster[green=" i "]"))
                          (for [i (range 4)] (str "setblock " (- (* 2 (long i)) 2) " -59 18 gloamroot:copper_basin[green=" i "]"))
                          ["setblock -3 -59 18 gloamroot:strandcaster" "setblock 6 -59 18 gloamroot:stillpool"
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

(def relay "A caster that is fed by another, and sends it on round a corner." [0 -59 52])

(defn- pass-it-on!
  "One caster feeds another, which turns the burst to a pool. A photo takes a tick of its own, so there is one for every third tick, from close by."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [feeder [-4 -59 53]
        target [2 -59 48]
        aim!   (fn [from to] (.runOnServer (.getServer game)
                                           (reify FailableConsumer
                                             (accept [_ server] (world/aim-at! (.overworld ^MinecraftServer server) from (world/middle to))))))
        ;; Waits for the next burst to come in, so that the photos always start at the same moment.
        await! (fn [] (let [before (get-in (state-at game relay) [:hit :born])]
                        (loop [left 60]
                          (when (= before (get-in (state-at game relay) [:hit :born]))
                            (check! (pos? (long left)) "the second caster should show what the first one sends")
                            (.waitTicks context 1)
                            (recur (dec (long left)))))))]
    (commands! game ["gamemode spectator @a" "fill -8 -60 44 8 -60 58 grass_block" "fill -8 -59 44 8 -55 58 air"
                     "setblock -4 -59 53 gloamroot:strandcaster" "setblock 0 -59 52 gloamroot:strandcaster" "setblock 2 -59 48 gloamroot:stillpool"
                     "time set noon" "tp @a 1.15 -60.1 53.35 140 20"])
    (aim! feeder relay)
    (aim! relay target)
    (.waitTicks context 10)
    (photo context "34-empty-caster")
    (fill! game feeder 1000)
    (await!)
    (dotimes [i 10]
      (photo context (str "35-pass-" i))
      (.waitTicks context 2))
    (fill! game feeder 1000)
    (fill! game relay 840)
    (commands! game ["time set 12900" "tp @a -0.3 -60.1 50.9 -32 20"])
    (await!)
    (dotimes [i 4]
      (photo context (str "36-from-the-front-" i))
      (.waitTicks context 3))
    (check! (pos? (rules/mana (state-at game target))) "what the first caster sends should reach the pool")))

(def pockets ["emberbell" "rainbell" "supperbell" "hearthbell" "broomsedge" "foxglove" "forkthorn" "gnawthorn" "stillpool" "strandcaster" "changestone" "hollow_crate" "dewsteel_ingot" "dewpearl" "dowsing_twig"
              "duskwort" "cinderwort" "rillstar" "mawroot" "ashlily" "greyroot" "copper_strandcaster" "copper_basin"
              "copper_strandcaster[block_state={green:\"3\"}]" "copper_basin[block_state={green:\"3\"}]"])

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

(defn- shoot-casters!
  "GLOAMROOT_ONLY=casters: nothing but the casters, in a fraction of the time, for whoever is at work on their looks."
  [^ClientGameTestContext context]
  (with-open [game (.create (.worldBuilder context))]
    (commands! game garden)
    (.runOnClient context (reify FailableConsumer (accept [_ client] (.toggle (.-hud (.-gui ^Minecraft client))))))
    (.waitForChunksRender (.getConnection game))
    (show-the-new! context game)
    (pass-it-on! context game)
    (turn-out-pockets! context game)))

(defn- watch-a-fork!
  "A Forkthorn from close by, a tick to a photo, from just before a burst goes in until the four have left. By day, then by night."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [feeder [-4 -59 53]
        fork   [0 -59 52]
        meals  #(vals (:fed (state-at game fork)))]
    (commands! game ["gamemode spectator @a" "fill -8 -60 44 8 -60 60 grass_block" "fill -8 -59 44 8 -55 60 air"
                     "setblock -4 -59 53 gloamroot:strandcaster" "setblock 0 -59 52 gloamroot:forkthorn"
                     "setblock 3 -59 52 gloamroot:rainbell" "setblock -3 -59 52 gloamroot:rainbell" "setblock 0 -59 49 gloamroot:rainbell" "setblock 0 -59 55 gloamroot:stillpool"])
    (.runOnServer (.getServer game) (reify FailableConsumer
                                      (accept [_ server] (world/aim-at! (.overworld ^MinecraftServer server) feeder (world/middle fork)))))
    (doseq [[title time] [["37-fork-by-day-" "noon"] ["38-fork-by-night-" "midnight"]]]
      (commands! game [(str "time set " time) "tp @a 1.02 -59.7 53.17 142 30"])
      (.waitTicks context 20)
      (photo context (str title "asleep"))
      (let [before (meals)]
        (fill! game feeder 160)
        (loop [left 60]
          (when (= before (meals))
            (check! (pos? (long left)) "a burst should reach the Forkthorn")
            (.waitTicks context 1)
            (recur (dec (long left))))))
      (dotimes [i 24] (photo context (str title (format "%02d" i)))))))

(defn- watch-a-broom!
  "A Broomsedge from close by, a tick to a photo, from the moment it takes three things until the bristles have closed. By day, then by night."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [broom [0 -59 66]
        last  #(get-in (state-at game broom) [:swept :born])]
    (commands! game ["gamemode spectator @a" "fill -8 -60 60 8 -60 74 grass_block" "fill -8 -59 60 8 -55 74 air"
                     "setblock 0 -59 66 gloamroot:broomsedge" "setblock 1 -59 66 barrel"])
    (doseq [[title time] [["39-broom-by-day-" "noon"] ["40-broom-by-night-" "midnight"]]]
      (commands! game [(str "time set " time) "tp @a 0.0 -59.0 67.9 188 38"
                       "summon item -1.6 -59 66.9 {Item:{id:\"minecraft:apple\",count:1}}"
                       "summon item -2.4 -59 65.2 {Item:{id:\"minecraft:coal\",count:3}}"
                       "summon item -0.6 -59 64.3 {Item:{id:\"minecraft:oak_sapling\",count:1}}"])
      (.waitTicks context 30)
      (photo context (str title "asleep"))
      (let [before (last)]
        (loop [left 80]
          (when (= before (last))
            (check! (pos? (long left)) "it should take what lies about")
            (.waitTicks context 1)
            (recur (dec (long left))))))
      (check! (= 3 (count (get-in (state-at game broom) [:swept :things]))) "it should show all three")
      (dotimes [i 20] (photo context (str title (format "%02d" i)))))))

(defn- watch-the-pools!
  "A pool on dirt and one on a Changestone, and a new basin beside a green one: from either side, by day, then by night."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (commands! game ["gamemode spectator @a" "fill -8 -60 76 8 -60 88 grass_block" "fill -8 -59 76 8 -55 88 air"
                   "setblock 1 -60 82 gloamroot:changestone" "setblock -1 -59 82 gloamroot:stillpool" "setblock 1 -59 82 gloamroot:stillpool"
                   "setblock -1 -59 79 gloamroot:copper_basin" "setblock 1 -59 79 gloamroot:copper_basin[green=3]"])
  (doseq [[pos mana] [[[-1 -59 82] 600000] [[1 -59 82] 600000] [[-1 -59 79] 1200] [[1 -59 79] 6000]]] (fill! game pos mana))
  (doseq [[title time] [["41-pools-by-day-" "noon"] ["42-pools-by-night-" "midnight"]]
          [view from] [["pair" "0.5 -58.9 84.3 180 42"] ["left" "-0.7 -59.4 83.35 172 50"] ["right" "1.3 -59.4 83.35 172 50"] ["basins" "0.5 -58.9 81.0 180 50"]]]
    (commands! game [(str "time set " time) (str "tp @a " from)])
    (.waitTicks context 12)
    (photo context (str title view))))

(defn- watch-the-trees!
  "A Foxglove and a caster with its Gnawthorn from close by, a bite as it happens, and then the whole tree farm at work."
  [^ClientGameTestContext context ^TestSingleplayerContext game]
  (let [biter  [-3 -59 100]
        target [5 -59 100]
        on-server! (fn [f] (.runOnServer (.getServer game) (reify FailableConsumer (accept [_ server] (f (.overworld ^MinecraftServer server))))))]
    (commands! game ["gamemode spectator @a" "fill -10 -60 92 14 -60 106 grass_block" "fill -10 -59 92 14 -50 106 air"
                     "setblock -3 -59 100 gloamroot:strandcaster" "setblock 5 -59 100 gloamroot:stillpool"
                     "setblock -3 -59 103 gloamroot:strandcaster" "setblock -4 -59 103 gloamroot:copper_strandcaster"
                     "setblock -6 -59 97 gloamroot:foxglove" "setblock -5 -59 97 gloamroot:broomsedge" "setblock -7 -59 97 gloamroot:emberbell"])
    (on-server! (fn [level]
                  (world/aim-at! level biter (world/middle target))
                  (world/fit! level biter :gnawthorn)
                  (doseq [from [[-3 -59 103] [-4 -59 103]]] (world/aim-at! level from (update (world/middle from) 2 + 5.0)))
                  (world/fit! level [-4 -59 103] :gnawthorn)))
    (doseq [[title time] [["43-trees-by-day-" "noon"] ["44-trees-by-night-" "midnight"]]]
      (commands! game [(str "time set " time) "fill -1 -59 100 1 -59 100 oak_log" "tp @a -5.5 -59.5 99.1 180 24"])
      (.waitTicks context 12)
      (photo context (str title "foxglove"))
      (commands! game ["tp @a -3.4 -59.6 105.3 180 24"])
      (.waitTicks context 8)
      (photo context (str title "worn"))
      (commands! game ["tp @a -1.35 -59.9 101.75 128 18"])
      (.waitTicks context 8)
      (photo context (str title "asleep"))
      (commands! game ["tp @a -1.2 -59.3 102.6 158 20"])
      (.waitTicks context 8)
      (fill! game biter 160)
      (dotimes [i 20]
        (photo context (str title (format "%02d" i)))
        (.waitTicks context 1)))
    (commands! game ["fill -10 -60 110 20 -60 140 grass_block" "time set noon" "tp @a 2.2 -53.2 137.5 176 21"])
    (.waitTicks context 20)
    (on-server! (fn [level] (tree-farm/build! level [0 -60 122])))
    (.waitTicks context 300)
    (doseq [i (range 40)]
      (photo context (str "45-farm-" (format "%02d" i)))
      (.waitTicks context 8))
    (commands! game ["tp @a 3.5 -58.0 133.2 180 16"])
    (.waitTicks context 20)
    (photo context "46-farm-front")))

(defn- shoot-one!
  "GLOAMROOT_ONLY=fork, broom, pools or trees: the same for one thing."
  [watch! ^ClientGameTestContext context]
  (with-open [game (.create (.worldBuilder context))]
    (commands! game garden)
    (.runOnClient context (reify FailableConsumer (accept [_ client] (.toggle (.-hud (.-gui ^Minecraft client))))))
    (.waitForChunksRender (.getConnection game))
    (watch! context game)))

(defn- shoot-all! [^ClientGameTestContext context]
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
    (run-the-old-farm! context game)
    (show-reach! context game)
    (fan-out! context game)
    (meet-by-hand! context game)
    (show-the-new! context game)
    (pass-it-on! context game)
    (watch-a-fork! context game)
    (watch-a-broom! context game)
    (watch-the-pools! context game)
    (watch-the-trees! context game)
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

(defn shoot [context]
  (case (System/getenv "GLOAMROOT_ONLY")
    "casters" (shoot-casters! context)
    "fork"    (shoot-one! watch-a-fork! context)
    "broom"   (shoot-one! watch-a-broom! context)
    "pools"   (shoot-one! watch-the-pools! context)
    "trees"   (shoot-one! (fn [context game] (watch-the-trees! context game) (turn-out-pockets! context game)) context)
    (shoot-all! context)))
