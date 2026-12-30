(ns gloamroot.garden-test
  "The garden in a real Minecraft server."
  (:require [gloamroot.infusions :as infusions]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.world :as world])
  (:import (java.util List)
           (net.minecraft.core BlockPos)
           (net.minecraft.core.registries BuiltInRegistries)
           (net.minecraft.gametest.framework GameTestHelper)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.item.crafting CraftingInput Recipe RecipeHolder RecipeType)
           (net.minecraft.resources Identifier)
           (net.minecraft.world.level.block AbstractFurnaceBlock Block Blocks CropBlock)
           (net.minecraft.world.level.block.entity AbstractFurnaceBlockEntity BlockEntity)
           (net.minecraft.world.phys AABB)
           (gloamroot.shell LivingBlockEntity)))

(set! *warn-on-reflection* true)

(defn- at ^BlockPos [x y z] (BlockPos. (int x) (int y) (int z)))

(defn- put! [^GameTestHelper h ^BlockPos pos kind]
  (.setBlock h pos ^Block (@registry/blocks kind)))

(defn- living ^LivingBlockEntity [^GameTestHelper h ^BlockPos pos]
  (.getBlockEntity h pos LivingBlockEntity))

(defn- mana [h pos] (rules/mana (.data (living h pos))))

(defn- ground! [^GameTestHelper h]
  (doseq [x (range 8) z (range 8)] (.setBlock h (at x 0 z) Blocks/STONE)))

(defn- real [^GameTestHelper h ^BlockPos pos] (world/pos-> (.absolutePos h pos)))

(defn- drop! [^GameTestHelper h ^BlockPos pos ^Item item n]
  (let [[x y z] (world/middle (real h pos))
        entity  (ItemEntity. (.getLevel h) (double x) (double y) (double z) (ItemStack. item (int n)) 0.0 0.0 0.0)]
    (.addFreshEntity (.getLevel h) entity)))

(defn- lying-around
  "How many items lie within reach of a block."
  [^GameTestHelper h ^BlockPos pos]
  (reduce + (map #(.getCount (.getItem ^ItemEntity %))
                 (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h pos)) 4.0)))))

(defn- caster!
  "A full Sporecaster at one spot, aimed at another."
  [^GameTestHelper h ^BlockPos pos ^BlockPos target mana]
  (put! h pos :sporecaster)
  (.setData (living h pos) {:mana mana} true)
  (let [[x y z] (real h target)]
    (world/aim-at! (.getLevel h) (real h pos) [(+ x 0.5) (+ y 0.3) (+ z 0.5)])))

(defn- until [^GameTestHelper h message pred]
  (.succeedWhen h (fn [] (.assertTrue h (boolean (pred)) ^String message))))

(defn fuel-becomes-mana [^GameTestHelper h]
  (let [bell (at 1 1 1) caster (at 2 1 3) pool (at 6 1 6)]
    (ground! h)
    (put! h pool :stillpool)
    (caster! h caster pool 0)
    (put! h bell :emberbell)
    (drop! h (at 1 1 2) Items/OAK_PLANKS 1)
    ;; Planks burn 300 ticks in a furnace, so 150 here: 225 mana, one burst of 160 and 65 left over.
    (until h "a plank should end as one burst in the pool and the change in the caster"
           #(and (= 160 (mana h pool)) (= 65 (mana h caster)) (zero? (mana h bell)) (zero? (long (lying-around h bell)))))))

(defn lava-keeps-its-bucket [^GameTestHelper h]
  (let [bell (at 1 1 1)]
    (ground! h)
    (put! h bell :emberbell)
    (drop! h (at 1 1 2) Items/LAVA_BUCKET 1)
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= 1 (lying-around h bell)) "the bucket should be left alone")
                           (.assertTrue h (zero? (long (:burn (.data (living h bell)) 0))) "and nothing should burn")
                           (.succeed h)))))

(defn a-wall-holds-fire
  "A blocked caster keeps its mana, and fires once the way is clear."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) wall (at 3 1 1) pool (at 6 1 1)]
    (ground! h)
    (put! h pool :stillpool)
    (.setBlock h wall Blocks/STONE)
    (.assertTrue h (not (caster! h caster pool 160)) "the way should be blocked")
    (.runAfterDelay h 40 (fn []
                           (.assertTrue h (= 160 (mana h caster)) "a blocked caster should not waste a burst")
                           (.setBlock h wall Blocks/OAK_LEAVES)
                           (until h "leaves should let the burst through" #(= 160 (mana h pool)))))))

(defn a-late-wall-stops-the-burst [^GameTestHelper h]
  (let [caster (at 1 1 1) pool (at 7 1 1)]
    (ground! h)
    (put! h pool :stillpool)
    (caster! h caster pool 160)
    (.succeedWhen h (fn []
                      (when (and (:shot (.data (living h caster))) (not= Blocks/STONE (.getBlock (.getBlockState h (at 5 1 1)))))
                        (.setBlock h (at 5 1 1) Blocks/STONE))
                      (.assertTrue h (and (zero? (mana h caster)) (nil? (:shot (.data (living h caster)))))
                                   "the burst should be spent")
                      (.assertTrue h (zero? (mana h pool)) "on the wall, not in the pool")))))

(defn distance-costs-mana [^GameTestHelper h]
  ;; Beside the test's own 8x8x8 box, which has invisible walls.
  (let [caster (at 12 2 0) near (at 12 2 9) other (at 14 2 0) far (at 14 2 15)]
    (.assertTrue h (boolean (do (put! h near :stillpool) (caster! h caster near 160))) "9 blocks is in range")
    (.assertTrue h (boolean (do (put! h far :stillpool) (caster! h other far 160))) "15 blocks is in range, just")
    (put! h (at 16 2 24) :stillpool)
    (.assertTrue h (not (caster! h (at 16 2 0) (at 16 2 24) 160)) "24 blocks is not")
    (until h "the near pool should get it all and the far one less"
           #(and (= 160 (mana h near)) (< 0 (mana h far) 160)))))

(defn casters-pass-it-on
  "Round a corner: one caster into another into a pool."
  [^GameTestHelper h]
  (let [one (at 1 1 1) two (at 6 1 1) pool (at 6 1 6)]
    (ground! h)
    (put! h pool :stillpool)
    (caster! h two pool 0)
    (caster! h one two 480)
    (until h "all three bursts should arrive" #(= 480 (mana h pool)))))

(defn a-full-pool-is-left-alone [^GameTestHelper h]
  (let [caster (at 1 1 1) pool (at 5 1 1)]
    (ground! h)
    (put! h pool :stillpool)
    (.setData (living h pool) {:mana 10000} true)
    (caster! h caster pool 500)
    (.runAfterDelay h 40 (fn [] (.assertTrue h (= 500 (mana h caster)) "nothing should be fired at a full pool") (.succeed h)))))

(defn- draw-time
  "How long a caster takes to work out where it would land, in microseconds."
  [^GameTestHelper h pos dir]
  (let [level (.getLevel h) n 300]
    (dotimes [_ n] (world/landing level pos dir))
    (let [start (System/nanoTime)]
      (dotimes [_ n] (world/landing level pos dir))
      (quot (- (System/nanoTime) start) (* 1000 n)))))

(defn aiming-is-cheap [^GameTestHelper h]
  (let [micros (draw-time h (real h (at 0 4 0)) [0.0 0.0 1.0])]
    (println "gloamroot: following a burst to the end of its range takes" micros "microseconds")
    (.assertTrue h (< (long micros) 2000) (str "too slow: " micros " microseconds"))
    (.succeed h)))

(defn- wheat! [^GameTestHelper h pos]
  (let [^BlockPos pos pos]
    (.setBlock h (.below pos) Blocks/FARMLAND)
    (.setBlock h pos Blocks/WHEAT)))

(defn- age [^GameTestHelper h pos]
  (let [state (.getBlockState h pos)
        block (.getBlock state)]
    (if (instance? CropBlock block) (.getAge ^CropBlock block state) -1)))

(defn mana-becomes-growth [^GameTestHelper h]
  (let [flower (at 2 1 2) crop (at 4 1 2) pool (at 5 1 5)]
    (ground! h)
    (put! h pool :stillpool)
    (.setData (living h pool) {:mana 1000} true)
    (put! h flower :rainbell)
    (wheat! h crop)
    (until h "the wheat should ripen and the pool should have paid for it"
           #(and (= 7 (age h crop)) (<= (mana h pool) (- 1000 40))))))

(defn dry-pool-grows-nothing [^GameTestHelper h]
  (let [flower (at 2 1 2) pool (at 5 1 5)]
    (ground! h)
    (put! h pool :stillpool)
    (put! h flower :rainbell)
    (.runAfterDelay h 60
                    (fn []
                      (let [found (:link (.data (living h flower)))
                            real  (world/pos-> (.absolutePos h pool))]
                        (.assertTrue h (= real found) (str "the flower should link to " real " but has " found
                                                           " (relativePos says " (when found (.relativePos h (world/->pos found))) ")")))
                      (.assertTrue h (zero? (mana h pool)) "a dry pool should stay at zero")
                      (.assertTrue h (zero? (mana h flower)) "a flower should not make its own mana")
                      (.succeed h)))))

;; --- mana crafting --------------------------------------------------------

(defn- named ^Item [path]
  (let [ident (Identifier/parse path)]
    (when (.containsKey BuiltInRegistries/ITEM ident) (.getValue BuiltInRegistries/ITEM ident))))

(defn- lying
  "Item name -> how many, within a block of a position."
  [^GameTestHelper h ^BlockPos pos]
  (reduce (fn [found ^ItemEntity e]
            (let [stack (.getItem e)]
              (update found (str (.getKey BuiltInRegistries/ITEM (.getItem stack))) (fnil + 0) (.getCount stack))))
          {}
          (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h pos)) 0.6))))

(defn- pool! [^GameTestHelper h pos mana]
  (put! h pos :stillpool)
  (.setData (living h pos) {:mana mana} true))

(defn iron-becomes-dewsteel [^GameTestHelper h]
  (let [pool (at 3 1 3)]
    (ground! h)
    (pool! h pool 10000)
    (drop! h (at 3 3 3) Items/IRON_INGOT 5)
    (until h "10000 mana should turn three of five ingots, down inside the basin"
           #(and (= {"gloamroot:dewsteel_ingot" 3 "minecraft:iron_ingot" 2} (lying h pool))
                 (= 1000 (mana h pool))
                 (every? (fn [^ItemEntity e] (< (- (.getY e) (.getY (.absolutePos h pool))) 0.3))
                         (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h pool)) 0.6)))))))

(defn a-poor-pool-changes-nothing [^GameTestHelper h]
  (let [pool (at 3 1 3)]
    (ground! h)
    (pool! h pool 2999)
    (drop! h (at 3 2 3) Items/IRON_INGOT 1)
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= {"minecraft:iron_ingot" 1} (lying h pool)) (str "iron should stay iron, found " (lying h pool)))
                           (.assertTrue h (= 2999 (mana h pool)) "and cost nothing")
                           (.succeed h)))))

(defn changestone-changes-more [^GameTestHelper h]
  (let [with (at 1 1 1) without (at 6 1 6)]
    (ground! h)
    (.setBlock h (.below with) ^Block (.getValue BuiltInRegistries/BLOCK (registry/id "changestone")))
    (doseq [p [with without]] (pool! h p 10000) (drop! h (.above ^BlockPos p) Items/COBBLESTONE 64))
    (until h "a stack of cobblestone should become sand over a Changestone, and only there"
           #(and (= {"minecraft:sand" 64} (lying h with))
                 (= (- 10000 (* 64 50)) (mana h with))
                 (= {"minecraft:cobblestone" 64} (lying h without))
                 (= 10000 (mana h without))))))

(defn infusions-name-real-items [^GameTestHelper h]
  (doseq [[from {:keys [makes]}] (concat infusions/plain infusions/over-changestone), item [from makes]]
    (.assertTrue h (some? (named item)) (str item " is not an item")))
  (.succeed h))

;; --- supper and hearth ----------------------------------------------------

(defn supper-becomes-mana [^GameTestHelper h]
  (let [bell (at 3 1 3)]
    (ground! h)
    (put! h bell :supperbell)
    (drop! h (at 4 1 3) Items/BREAD 3)
    (until h "a stack of bread should be one meal of 1750 mana"
           #(and (= 1750 (mana h bell)) (zero? (long (lying-around h bell)))))))

(defn supper-is-choosy
  "Three dishes in turn: the third is worth 1.3 times as much. And it leaves alone what is not food."
  [^GameTestHelper h]
  (let [bell (at 3 1 3)]
    (ground! h)
    (put! h bell :supperbell)
    (drop! h (at 4 1 3) Items/STICK 1)
    (drop! h (at 4 1 3) Items/BREAD 1)
    (.runAfterDelay h 90 (fn [] (drop! h (at 4 1 3) Items/BAKED_POTATO 1)))
    (.runAfterDelay h 180 (fn [] (drop! h (at 4 1 3) Items/COOKED_RABBIT 1)))
    (until h "bread, potato and rabbit should make 1750 + 1750 + 2275"
           #(and (= 5775 (mana h bell)) (= {"minecraft:stick" 1} (lying h (at 4 1 3)))))))

(defn- furnace! ^AbstractFurnaceBlockEntity [^GameTestHelper h ^BlockPos pos block item n]
  (.setBlock h pos ^Block block)
  (let [^AbstractFurnaceBlockEntity furnace (.getBlockEntity h pos AbstractFurnaceBlockEntity)]
    (when item (.setItem furnace 0 (ItemStack. ^Item item (int n))))
    furnace))

(defn- cooked [^AbstractFurnaceBlockEntity furnace]
  (let [stack (.getItem furnace 2)]
    (when-not (.isEmpty stack) [(str (.getKey BuiltInRegistries/ITEM (.getItem stack))) (.getCount stack)])))

(defn- burning? [^GameTestHelper h ^BlockPos pos] (.getValue (.getBlockState h pos) AbstractFurnaceBlock/LIT))

(defn the-hearth-cooks-without-fuel [^GameTestHelper h]
  (let [bell (at 3 1 3) pool (at 6 1 6) oven (at 1 1 1) smoker (at 5 2 2) idle (at 1 1 5)
        start (.getGameTime (.getLevel h))]
    (ground! h)
    (pool! h pool 5000)
    (put! h bell :hearthbell)
    (let [potatoes (furnace! h oven Blocks/FURNACE Items/POTATO 2)
          pork     (furnace! h smoker Blocks/SMOKER Items/PORKCHOP 2)]
      (.runAfterDelay h 175 (fn [] (.assertTrue h (= ["minecraft:cooked_porkchop" 2] (cooked pork))
                                                "a smoker should still be twice as fast as a furnace")))
      (furnace! h idle Blocks/FURNACE Items/COBBLESTONE_WALL 1)
      (.succeedWhen h (fn []
                        (.assertTrue h (= ["minecraft:baked_potato" 2] (cooked potatoes)) "the furnace should bake")
                        (.assertTrue h (= ["minecraft:cooked_porkchop" 2] (cooked pork)) "the smoker should smoke")
                        (.assertTrue h (false? (burning? h idle)) "a furnace with nothing to cook should stay cold")
                        (let [ticks (- (.getGameTime (.getLevel h)) start)
                              spent (- 5000 (long (mana h pool)) (long (mana h bell)))]
                          (.assertTrue h (< ticks 330) (str "two potatoes should not take the usual 400 ticks, took " ticks))
                          (.assertTrue h (boolean (< 500 spent 1200)) (str "four items cost " spent " mana"))
                          (println "gloamroot: two potatoes and two porkchops took" ticks "ticks and" spent "mana")))))))

(defn a-cold-hearth-costs-nothing [^GameTestHelper h]
  (let [bell (at 3 1 3) pool (at 6 1 6) near (at 1 1 1) dry (at 3 1 20) far (at 5 1 20)]
    (ground! h)
    (pool! h pool 5000)
    (put! h bell :hearthbell)
    (furnace! h near Blocks/FURNACE nil 0)
    ;; Out of reach of the pool: a bell with no mana and a furnace that could cook.
    (put! h dry :hearthbell)
    (let [waiting (furnace! h far Blocks/FURNACE Items/POTATO 1)]
      (.runAfterDelay h 60 (fn []
                             (.assertTrue h (= 5000 (+ (long (mana h pool)) (long (mana h bell)))) "an empty furnace should cost nothing")
                             (.assertTrue h (= [false false] [(burning? h near) (burning? h far)]) "and neither should burn")
                             (.assertTrue h (nil? (cooked waiting)) "nor cook")
                             (.succeed h))))))

;; --- survival basics ------------------------------------------------------

(def grids
  "What goes in the crafting table, row by row, for each thing we make."
  {"stillpool"    [3 2 '[mossy_cobblestone _ mossy_cobblestone mossy_cobblestone mossy_cobblestone mossy_cobblestone]]
   "emberbell"    [3 1 '[allium charcoal glowstone_dust]]
   "rainbell"     [3 1 '[cornflower water_bucket glowstone_dust]]
   "supperbell"   [3 1 '[dandelion bowl gloamroot:dewsteel_ingot]]
   "hearthbell"   [3 1 '[poppy furnace gloamroot:dewsteel_ingot]]
   "sporecaster"  [3 3 '[oak_log oak_log oak_log gold_ingot glowstone_dust _ birch_log oak_log oak_log]]
   "dowsing_twig" [2 2 '[_ glowstone_dust stick _]]
   "changestone"  [3 3 '[mossy_cobblestone gloamroot:dewsteel_ingot mossy_cobblestone gold_ingot gloamroot:dewpearl gold_ingot
                         mossy_cobblestone gloamroot:dewsteel_ingot mossy_cobblestone]]})

(defn recipes-craft [^GameTestHelper h]
  (let [level (.getLevel h)]
    (doseq [[makes [width height cells]] grids]
      (let [stacks ^List (mapv #(if (= '_ %) ItemStack/EMPTY (ItemStack. (named (str %)))) cells)
            input  (CraftingInput/of (int width) (int height) stacks)
            found  (.orElse (.getRecipeFor (.recipeAccess level) RecipeType/CRAFTING input level) nil)
            result (when found (.assemble ^Recipe (.value ^RecipeHolder found) input))]
        (.assertTrue h (boolean (and result (.is ^ItemStack result (named (str "gloamroot:" makes)))))
                     (str makes " should be craftable, got " result))))
    (.succeed h)))

(defn blocks-drop-themselves [^GameTestHelper h]
  (ground! h)
  (let [paths ["stillpool" "emberbell" "rainbell" "sporecaster" "changestone" "supperbell" "hearthbell"]
        spots (map #(at (* 3 (mod % 3)) 1 (* 3 (quot % 3))) (range))]
    (doseq [[path ^BlockPos pos] (map vector paths spots)]
      (.setBlock h pos ^Block (.getValue BuiltInRegistries/BLOCK (registry/id path)))
      (.destroyBlock (.getLevel h) (.absolutePos h pos) true))
    (doseq [[path pos] (map vector paths spots)]
      (.assertTrue h (= {(str "gloamroot:" path) 1} (lying h pos)) (str path " should drop itself, found " (lying h pos))))
    (.succeed h)))

(defn memory-survives-saving [^GameTestHelper h]
  (let [pos (at 1 1 1) state {:mana 4321 :aim [0.6 0.0 0.8] :shot {:dir [0.6 0.0 0.8] :born 12}}]
    (ground! h)
    (put! h pos :stillpool)
    (let [pool     (living h pos)
          registry (.registryAccess (.getLevel h))]
      (.setData pool state true)
      (let [copy (BlockEntity/loadStatic (.getBlockPos pool) (.getBlockState pool)
                                         (.saveWithFullMetadata pool registry) registry)]
        (.assertTrue h (= state (.data ^LivingBlockEntity copy)) "a reloaded pool should remember its mana")
        (.succeed h)))))

(defn a-caster-nobody-aimed
  "One set by a command or a structure has no planter to face like, so it faces north."
  [^GameTestHelper h]
  (let [caster (at 1 1 6) pool (at 1 1 1)]
    (ground! h)
    (put! h pool :stillpool)
    (put! h caster :sporecaster)
    (.setData (living h caster) {:mana 160} true)
    (until h "it should still fire, and hit the pool to its north" #(= 160 (mana h pool)))))

(def spoiled
  "Saved text that should do no harm: a kind, and what its save says."
  [[:sporecaster "{:mana 500, :aim [1.0]}"]
   [:sporecaster "{:mana 0, :shot {:dir nil, :born 1}}"]
   [:sporecaster "{:mana 0, :shot {:dir [0.0 0.0 1.0], :born 9000000000000000000}}"]
   [:stillpool   "{:mana \"lots\"}"]
   [:stillpool   "[1 2 3]"]
   [:stillpool   "{:mana"]
   [:rainbell    "{:link [1 2]}"]
   [:supperbell  "{:chew 9}"]
   [:supperbell  "{:chew 9, :foods [\"gone:pie\"]}"]])

(defn a-spoiled-save-does-no-harm [^GameTestHelper h]
  (ground! h)
  (let [level (.getLevel h)
        spots (map #(at (* 3 (mod % 3)) 1 (* 3 (quot % 3))) (range))]
    (doseq [[[kind text] pos] (map vector spoiled spots)]
      (put! h pos kind)
      (let [self (living h pos)
            tag  (doto (.saveWithFullMetadata self (.registryAccess level)) (.putString "data" text))
            copy (BlockEntity/loadStatic (.getBlockPos self) (.getBlockState self) tag (.registryAccess level))]
        (.assertTrue h (some? copy) (str text " should still load"))
        (.setBlockEntity level copy)))
    (.runAfterDelay h 40 (fn []
                           (doseq [[[kind text] pos] (map vector spoiled spots)]
                             (.assertTrue h (= kind (.kind (living h pos))) (str text " should leave the block standing")))
                           (.succeed h)))))

(defn rules-reload-live
  "What the REPL does: replace a function while the server runs, and the very next step uses it."
  [^GameTestHelper h]
  (let [old rules/fullness]
    (try
      (binding [*ns* (the-ns 'gloamroot.rules)]
        (eval '(defn fullness ^double [_ _] 0.25)))
      (.assertTrue h (= 0.25 (rules/fullness :stillpool {})) "a redefined rule should be live")
      (.assertTrue h (identical? net.minecraft.world.level.Level (eval 'net.minecraft.world.level.Level))
                   "eval should see the same Minecraft classes the game runs on")
      (finally (alter-var-root #'rules/fullness (constantly old))))
    (.succeed h)))
