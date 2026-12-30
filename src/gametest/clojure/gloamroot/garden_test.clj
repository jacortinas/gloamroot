(ns gloamroot.garden-test
  "The garden in a real Minecraft server."
  (:require [gloamroot.infusions :as infusions]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.wild :as wild]
            [gloamroot.world :as world])
  (:import (java.util List)
           (net.minecraft.core BlockPos)
           (net.minecraft.core.component DataComponents)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.gametest.framework GameTestHelper)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world InteractionHand)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.item.component BlockItemStateProperties)
           (net.minecraft.world.item.crafting CraftingInput Recipe RecipeHolder RecipeType)
           (net.minecraft.resources Identifier ResourceKey)
           (net.minecraft.world.level GameType)
           (net.minecraft.world.level.biome Biome)
           (net.minecraft.world.level.block AbstractFurnaceBlock Block Blocks CropBlock)
           (net.minecraft.world.level.block.entity AbstractFurnaceBlockEntity BlockEntity)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.levelgen.placement PlacedFeature)
           (net.minecraft.world.phys AABB)
           (gloamroot.shell CopperBlock Greyroot LivingBlockEntity)))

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
  (.remember (living h pos) {:mana mana} true)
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
    (.remember (living h pool) {:mana 10000} true)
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
    (.remember (living h pool) {:mana 1000} true)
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
  (.remember (living h pos) {:mana mana} true))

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
   "emberbell"    [2 1 '[gloamroot:cinderwort charcoal]]
   "rainbell"     [2 1 '[gloamroot:rillstar water_bucket]]
   "supperbell"   [3 1 '[gloamroot:mawroot bowl gloamroot:dewsteel_ingot]]
   "hearthbell"   [3 1 '[gloamroot:ashlily furnace gloamroot:dewsteel_ingot]]
   "sporecaster"  [3 3 '[oak_log oak_log oak_log gold_ingot gloamroot:duskwort _ birch_log oak_log oak_log]]
   "copper_sporecaster" [3 3 '[oak_log oak_log oak_log copper_ingot gloamroot:duskwort _ birch_log oak_log oak_log]]
   "copper_basin" [3 2 '[copper_ingot _ copper_ingot copper_ingot copper_ingot copper_ingot]]
   "dowsing_twig" [2 2 '[_ gloamroot:duskwort gloamroot:greyroot _]]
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
  (let [paths ["stillpool" "emberbell" "rainbell" "sporecaster" "changestone" "supperbell" "hearthbell" "copper_sporecaster" "copper_basin"]
        spots (map #(at (* 3 (mod % 3)) 1 (* 3 (quot % 3))) (range))]
    (doseq [[path ^BlockPos pos] (map vector paths spots)]
      (.setBlock h pos ^Block (.getValue BuiltInRegistries/BLOCK (registry/id path)))
      (.destroyBlock (.getLevel h) (.absolutePos h pos) true))
    (doseq [[path pos] (map vector paths spots)]
      (.assertTrue h (= {(str "gloamroot:" path) 1} (lying h pos)) (str path " should drop itself, found " (lying h pos))))
    (.succeed h)))

;; --- the wild -------------------------------------------------------------

(defn- plain ^Block [path] (@registry/plain path))
(defn- greyroot ^Block [] (.getValue BuiltInRegistries/BLOCK (registry/id "greyroot")))

(defn- block-at [^GameTestHelper h ^BlockPos pos] (.getBlock (.getBlockState h pos)))

(defn- lawn! "Grass to stand on, eight by eight." [^GameTestHelper h]
  (doseq [x (range 8) z (range 8)] (.setBlock h (at x 0 z) Blocks/GRASS_BLOCK)))

(defn- how-many [^GameTestHelper h block]
  (count (for [x (range -2 10) y (range 0 4) z (range -2 10) :when (identical? block (block-at h (at x y z)))] 1)))

(defn- use-item!
  "What a player does with something in hand. Returns what is left in it."
  ^ItemStack [^GameTestHelper h ^BlockPos pos ^ItemStack stack]
  (let [player (.makeMockPlayer h GameType/SURVIVAL)]
    (.setItemInHand player InteractionHand/MAIN_HAND stack)
    (.useBlock h pos player)
    (.getItemInHand player InteractionHand/MAIN_HAND)))

(defn flowers-know-their-soil [^GameTestHelper h]
  (doseq [[path {:keys [dry?]}] wild/flowers
          [^Block ground ok?] [[Blocks/GRASS_BLOCK true] [Blocks/SAND (boolean dry?)] [Blocks/TERRACOTTA (boolean dry?)] [Blocks/STONE false]]]
    (.setBlock h (at 3 0 3) ground)
    (.assertTrue h (= ok? (.canSurvive (.defaultBlockState (plain path)) (.getLevel h) (.absolutePos h (at 3 1 3))))
                 (str path " on " ground " should be " ok?)))
  (.succeed h))

(defn bone-meal-now-and-then
  "One in five brings up a flower, and it stops when there are five."
  [^GameTestHelper h]
  (let [flower (plain "duskwort") pos (at 4 1 4)]
    (lawn! h)
    (.setBlock h pos flower)
    (let [left (reduce (fn [stack _] (use-item! h pos stack)) (ItemStack. Items/BONE_MEAL 64) (range 400))
          used (- 64 (.getCount ^ItemStack left))
          grew (how-many h flower)]
      (println "gloamroot: from one flower to" grew "took" used "bone meal")
      (.assertTrue h (boolean (<= 3 used 64)) (str "four new flowers should take about twenty, took " used))
      (.assertTrue h (boolean (<= 2 grew (long wild/crowd))) (str "five make a crowd, found " grew))
      (when (= grew wild/crowd)
        (.assertTrue h (= (.getCount ^ItemStack left) (.getCount (use-item! h pos ^ItemStack left))) "a crowded flower should not use it up"))
      (.succeed h))))

(defn flowers-spread-and-stop [^GameTestHelper h]
  (let [flower (plain "ashlily") pos (at 4 1 4) level (.getLevel h)]
    (doseq [x (range 8) z (range 8)] (.setBlock h (at x 0 z) Blocks/SAND) (.setBlock h (at x -1 z) Blocks/STONE))
    (.setBlock h pos flower)
    (let [^BlockPos there (.absolutePos h pos)
          tick! (fn [] (.randomTick (.getBlockState level there) level there (.getRandom level)))]
      (dotimes [_ 2000] (tick!))
      (.assertTrue h (= wild/crowd (how-many h flower)) (str "left alone it should become five, found " (how-many h flower)))
      (.succeed h))))

(defn greyroot-grows-back [^GameTestHelper h]
  (let [hill (at 3 2 4) pos (at 3 2 3) level (.getLevel h)
        ^BlockPos there (.absolutePos h pos)
        player (.makeMockServerPlayerInLevel h)
        state  (.defaultBlockState (greyroot))
        grown? #(let [s (.getBlockState h pos)] (and (identical? (greyroot) (.getBlock s)) (.getValue s Greyroot/GROWN)))]
    (.setBlock h hill Blocks/STONE)
    (.setBlock h pos state)
    (.setGameMode player GameType/SURVIVAL)
    (.destroyBlock (.-gameMode player) there)
    (.assertTrue h (= {"gloamroot:greyroot" 1} (lying h pos)) (str "snapping it off should give one, found " (lying h pos)))
    (.assertTrue h (boolean (and (identical? (greyroot) (block-at h pos)) (not (grown?)))) "and leave a stump")
    (let [progress #(.getDestroyProgress (.getBlockState level there) player level there)]
      (.assertTrue h (< (double (progress)) 0.01) "which is stubborn"))
    (dotimes [_ 2000] (let [s (.getBlockState level there)] (when (.isRandomlyTicking s) (.randomTick s level there (.getRandom level)))))
    (.assertTrue h (boolean (grown?)) "and grows again")
    (.setBlock h pos ^BlockState (.setValue state Greyroot/GROWN false))
    (.destroyBlock (.-gameMode player) there)
    (.assertTrue h (= Blocks/AIR (block-at h pos)) "a broken stump is gone")
    (.assertTrue h (= {"gloamroot:greyroot" 1} (lying h pos)) "and gives nothing")
    (.setBlock h pos state)
    (.setBlock h hill Blocks/AIR)
    (.assertTrue h (= Blocks/AIR (block-at h pos)) "nor does it hang in the air")
    (.discard player)
    (.succeed h)))

(defn wild-things-are-told-where-to-grow [^GameTestHelper h]
  (let [biomes (.lookupOrThrow (.registryAccess (.getLevel h)) Registries/BIOME)
        placed (.lookupOrThrow (.registryAccess (.getLevel h)) Registries/PLACED_FEATURE)
        grows? (fn [biome path]
                 (.hasFeature (.getGenerationSettings ^Biome (.getValueOrThrow biomes (ResourceKey/create Registries/BIOME (Identifier/parse biome))))
                              ^PlacedFeature (.getValueOrThrow placed (ResourceKey/create Registries/PLACED_FEATURE (registry/id path)))))]
    (doseq [[biome expected] {"plains"        #{"duskwort" "rillstar" "greyroot"}
                              "meadow"        #{"cinderwort" "rillstar" "greyroot"}
                              "desert"        #{"ashlily" "rillstar" "greyroot"}
                              "dark_forest"   #{"duskwort" "mawroot" "rillstar" "greyroot"}
                              "nether_wastes" #{} "the_end" #{} "gloamroot:greenwood" #{}}]
      (.assertTrue h (= expected (set (filter #(grows? biome %) (cons "greyroot" (keys wild/flowers))))) (str "in the " biome)))
    (.succeed h)))

;; --- copper ---------------------------------------------------------------

(defn- copper-state ^BlockState [kind green waxed]
  (let [^BlockState bright (.defaultBlockState ^Block (@registry/blocks kind))
        ^BlockState aged   (.setValue bright CopperBlock/GREEN (int green))]
    (.setValue aged CopperBlock/WAXED waxed)))

(defn copper-makes-a-weak-garden [^GameTestHelper h]
  (let [bell (at 1 1 1) caster (at 2 1 3) basin (at 6 1 6)]
    (ground! h)
    (put! h basin :copper_basin)
    (put! h caster :copper_sporecaster)
    (let [[x y z] (real h basin)] (world/aim-at! (.getLevel h) (real h caster) [(+ x 0.5) (+ y 0.3) (+ z 0.5)]))
    (put! h bell :emberbell)
    (drop! h (at 1 1 2) Items/OAK_PLANKS 1)
    (until h "a plank's 225 mana should end as five bursts of 40 and 25 left over"
           #(and (= 200 (mana h basin)) (= 25 (mana h caster)) (zero? (mana h bell))))))

(defn copper-cannot-make-dewsteel [^GameTestHelper h]
  (let [basin (at 3 1 3)]
    (ground! h)
    (.setBlock h basin (copper-state :copper_basin 3 false))
    (.remember (living h basin) {:mana 2600} true)
    (drop! h (at 3 2 3) Items/IRON_INGOT 1)
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= {"minecraft:iron_ingot" 1} (lying h basin)) "even the oldest full basin should fall short")
                           (.assertTrue h (= 2600 (mana h basin)) "and lose nothing")
                           (.succeed h)))))

(defn copper-greens-and-is-kept [^GameTestHelper h]
  (let [pos (at 3 1 3) level (.getLevel h) ^BlockPos there (.absolutePos h pos)
        look  (fn [] (let [s (.getBlockState h pos)] [(.getValue s CopperBlock/GREEN) (.getValue s CopperBlock/WAXED)]))
        ages! (fn [] (dotimes [_ 3000] (let [s (.getBlockState level there)] (when (.isRandomlyTicking s) (.randomTick s level there (.getRandom level))))))
        axe   (ItemStack. Items/IRON_AXE)]
    (ground! h)
    (put! h pos :copper_basin)
    (.remember (living h pos) {:mana 2000} true)
    (.assertTrue h (= 1 (.getCount (use-item! h pos (ItemStack. Items/HONEYCOMB 2)))) "wax should use one honeycomb")
    (ages!)
    (.assertTrue h (= [0 true] (look)) "waxed copper should stay bright")
    (use-item! h pos axe)
    (.assertTrue h (= [0 false] (look)) "an axe should take the wax off")
    (ages!)
    (.assertTrue h (= [3 false] (look)) "and then it should green")
    (.assertTrue h (= [:copper_basin_3 2000] [(.kind (living h pos)) (mana h pos)]) "keeping its mana")
    (.remember (living h pos) {:mana 2600} true)
    (use-item! h pos axe)
    (.assertTrue h (= [[2 false] 2400] [(look) (mana h pos)]) "scraped, it holds less")
    (.assertTrue h (= 2 (.getDamageValue axe)) "and the axe wears")
    (.succeed h)))

(defn copper-keeps-its-age-in-the-hand [^GameTestHelper h]
  (ground! h)
  (let [level (.getLevel h)
        fresh (ItemStack. (named "gloamroot:copper_basin"))
        falls (fn [^BlockPos pos green waxed]
                (.setBlock h pos (copper-state :copper_basin green waxed))
                (.destroyBlock level (.absolutePos h pos) true)
                (.getItem ^ItemEntity (first (.getEntitiesOfClass level ItemEntity (.inflate (AABB. (.absolutePos h pos)) 0.6)))))]
    (.assertTrue h (ItemStack/isSameItemSameComponents fresh ^ItemStack (falls (at 1 1 1) 0 false)) "a bright one should stack with a new one")
    (let [^ItemStack old (falls (at 5 1 5) 2 true)]
      (.assertTrue h (= (copper-state :copper_basin 2 true)
                        (.apply ^BlockItemStateProperties (.get old DataComponents/BLOCK_STATE) (copper-state :copper_basin 0 false)))
                   "an old one should be planted as it was"))
    (.succeed h)))

(defn memory-survives-saving [^GameTestHelper h]
  (let [pos (at 1 1 1) state {:mana 4321 :aim [0.6 0.0 0.8] :shot {:dir [0.6 0.0 0.8] :born 12}}]
    (ground! h)
    (put! h pos :stillpool)
    (let [pool     (living h pos)
          registry (.registryAccess (.getLevel h))]
      (.remember pool state true)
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
    (.remember (living h caster) {:mana 160} true)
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
