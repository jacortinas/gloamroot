(ns gloamroot.garden-test
  "The garden in a real Minecraft server."
  (:require [gloamroot.claims :as claims]
            [gloamroot.farm :as farm]
            [gloamroot.infusions :refer [infusion]]
            [gloamroot.pipes :as pipes]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.tree-farm :as tree-farm]
            [gloamroot.twig :as twig]
            [gloamroot.wild :as wild]
            [gloamroot.world :as world])
  (:import (com.mojang.serialization Codec)
           (java.util List)
           (net.minecraft.core BlockPos Direction)
           (net.minecraft.core.component DataComponents)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.gametest.framework GameTestHelper)
           (net.minecraft.nbt NbtOps TagParser)
           (net.minecraft.world.entity.decoration ItemFrame)
           (net.minecraft.world.entity MobCategory)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world Container InteractionHand)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.item.component BlockItemStateProperties)
           (net.minecraft.world.item.crafting CraftingInput Recipe RecipeHolder RecipeType)
           (net.minecraft.resources Identifier ResourceKey)
           (net.minecraft.tags TagKey)
           (net.minecraft.world.level GameType)
           (net.minecraft.world.level.biome Biome BiomeResolver Biomes FixedBiomeSource)
           (net.minecraft.world.level.block AbstractFurnaceBlock Block Blocks ComparatorBlock CropBlock FarmlandBlock RedstoneLampBlock
                                            SaplingBlock)
           (net.minecraft.world.level.block.entity AbstractFurnaceBlockEntity BlockEntity HopperBlockEntity)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.block.state.properties BlockStateProperties)
           (net.minecraft.world.level.levelgen.placement PlacedFeature)
           (net.minecraft.world.phys AABB BlockHitResult Vec3)
           (gloamroot.shell CanopyGenerator CopperBlock Greyroot LivingBlockEntity PoolBlockEntity)))

(set! *warn-on-reflection* true)

(defn- at ^BlockPos [x y z] (BlockPos. (int x) (int y) (int z)))

(defn- put! [^GameTestHelper h ^BlockPos pos kind]
  (.setBlock h pos ^Block (@registry/blocks kind)))

(defn- plain ^Block [path] (@registry/plain path))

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

(defn- block-at [^GameTestHelper h ^BlockPos pos] (.getBlock (.getBlockState h pos)))

(defn- lying-around
  "How many items lie within reach of a block."
  [^GameTestHelper h ^BlockPos pos]
  (reduce + (map #(.getCount (.getItem ^ItemEntity %))
                 (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h pos)) 4.0)))))

(defn- caster!
  "A full Strandcaster at one spot, aimed at another."
  [^GameTestHelper h ^BlockPos pos ^BlockPos target mana]
  (put! h pos :strandcaster)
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
    (.remember (living h pool) {:mana 1000000} true)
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

(defn- field!
  "Something planted wherever there is nothing yet, on watered farmland. Returns where. One of the loaders tests in the
  dark, where nothing grows, so there are lamps."
  [^GameTestHelper h ^BlockState plant]
  (doseq [^BlockPos lamp [(at 6 1 1) (at 1 1 6) (at 7 1 7)]] (.setBlock h lamp Blocks/GLOWSTONE))
  (let [^BlockState plant plant
        spots (vec (for [x (range 8) z (range 8) :let [spot (at x 1 z)] :when (.isAir (.getBlockState h spot))] spot))]
    (doseq [^BlockPos spot spots]
      (.setBlock h (.below spot) ^BlockState (.setValue (.defaultBlockState Blocks/FARMLAND) FarmlandBlock/MOISTURE (int 7)))
      (.setBlock h spot plant))
    spots))

(defn- age [^GameTestHelper h pos]
  (let [state (.getBlockState h pos)
        block (.getBlock state)]
    (if (instance? CropBlock block) (.getAge ^CropBlock block state) -1)))

;; --- mana goes anywhere ----------------------------------------------------

(defn- fill! [^GameTestHelper h pos amount]
  (let [self (living h pos)] (.remember self (assoc (.data self) :mana amount) true)))

(defn a-caster-drinks-from-a-pool
  "From the pool it touches into another, and never from one it is not sending on."
  [^GameTestHelper h]
  (let [from (at 1 1 1) caster (at 2 1 1) to (at 6 1 1) idle (at 2 1 6) kept (at 1 1 6)]
    (ground! h)
    (doseq [pos [from to kept]] (put! h pos :stillpool))
    (fill! h from 480)
    (fill! h kept 480)
    (caster! h caster to 0)
    (caster! h idle (at 2 1 7) 0)
    (until h "all of the first pool should end in the second, and a caster aimed at nothing should drink nothing"
           #(= [0 480 480 0] [(mana h from) (mana h to) (mana h kept) (mana h idle)]))))

(defn a-burst-waters-a-flower
  "A Rainbell with no pool in reach, fed by shots alone."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) bell (at 5 1 5)]
    (ground! h)
    (put! h bell :rainbell)
    (caster! h caster bell 480)
    (let [crops (field! h (.defaultBlockState Blocks/WHEAT))]
      (until h "the wheat should grow on what was fired at the bell"
             #(and (zero? (mana h caster)) (<= 4 (reduce + (map (partial age h) crops))))))))

(defn a-forkthorn-feeds-four [^GameTestHelper h]
  (let [fork (at 4 1 4) pools [(at 1 1 4) (at 7 1 4) (at 4 1 1) (at 4 1 7)] caster (at 1 1 1)]
    (ground! h)
    (put! h fork :forkthorn)
    (doseq [pool pools] (put! h pool :stillpool))
    (caster! h caster fork 320)
    (until h "two bursts should be shared out evenly by a Forkthorn hit from the corner"
           #(= [80 80 80 80 0] (conj (mapv (partial mana h) pools) (mana h fork))))))

(defn a-forkthorn-turns [^GameTestHelper h]
  (let [fork (at 4 1 4) pools [(at 2 1 2) (at 6 1 6) (at 2 1 6) (at 6 1 2)] straight (at 1 1 4)]
    (ground! h)
    (put! h fork :forkthorn)
    (doseq [pool (conj pools straight)] (put! h pool :stillpool))
    (world/swing! (.getLevel h) (real h fork))
    (fill! h fork 160)
    (until h "turned, it should fire into the corners and not straight on"
           #(= [40 40 40 40 0] (mapv (partial mana h) (conj pools straight))))))

(defn forkthorns-do-not-bicker
  "What one sends another must not come back."
  [^GameTestHelper h]
  (let [one (at 1 1 3) two (at 6 1 3)]
    (ground! h)
    (doseq [pos [one two]] (put! h pos :forkthorn))
    (fill! h one 160)
    (.runAfterDelay h 300 (fn []
                            (.assertTrue h (= [0 160] [(mana h one) (mana h two)])
                                         (str "all should be with the second, found " (mana h one) " and " (mana h two)))
                            (.succeed h)))))

;; --- growth ---------------------------------------------------------------

(defn mana-becomes-growth [^GameTestHelper h]
  (let [flower (at 3 1 3) pool (at 5 1 5)]
    (ground! h)
    (put! h pool :stillpool)
    (.remember (living h pool) {:mana 5000} true)
    (put! h flower :rainbell)
    (let [crops (field! h (.defaultBlockState Blocks/WHEAT))]
      (until h "the wheat should grow and the pool should have paid for it"
             #(let [grown (long (reduce + (map (partial age h) crops)))]
                (and (<= 8 grown) (<= (+ (mana h pool) (mana h flower)) (- 5000 (* 5 grown)))))))))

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

(defn- item-key [^Item item] (str (.getKey BuiltInRegistries/ITEM item)))

(defn- our-infusions
  "Everything a pool changes, as [item, what it makes, mana, whether it needs a Changestone]."
  [^GameTestHelper h]
  (let [stone (.defaultBlockState (plain "changestone"))]
    (for [^Item item (iterator-seq (.iterator BuiltInRegistries/ITEM))
          :let [stack (ItemStack. item)]
          :when (not (.isEmpty stack))
          :let [anywhere (infusion (.getLevel h) stack nil)
                found    (or anywhere (infusion (.getLevel h) stack stone))]
          :when found]
      [(item-key item) (item-key (.getItem ^ItemStack (:makes found))) (:price found) (nil? anywhere)])))

(defn infusions-make-sense [^GameTestHelper h]
  (let [all   (our-infusions h)
        froms (map first all)
        cap   #(long (get-in rules/kinds [% :cap]))]
    (.assertTrue h (boolean (= 11 (count all) (count (set froms)))) (str "eleven things should change, each in one way, found " (vec all)))
    (.assertTrue h (= #{["minecraft:iron_ingot" "gloamroot:dewsteel_ingot" 3000] ["minecraft:ender_pearl" "gloamroot:dewpearl" 6000]}
                      (set (keep (fn [[from makes price under?]] (when-not under? [from makes price])) all)))
                 "two of them in any pool")
    (.assertTrue h (boolean (empty? (filter (set froms) (map second all)))) "nothing made here should change again")
    (doseq [[from _ price under?] all]
      (.assertTrue h (<= (long price) (cap :stillpool)) (str "a full pool should be able to pay for " from))
      (when-not under?
        (.assertTrue h (boolean (< (long (cap (rules/aged :copper_basin 2))) (long price) (long (cap (rules/aged :copper_basin 3)))))
                     (str "and of copper basins only the greenest for " from))))
    (.succeed h)))

;; --- hoppers and pipes ----------------------------------------------------

(defn- hopper! "A hopper that points down, holding n of something." [^GameTestHelper h ^BlockPos pos item n]
  (.setBlock h pos Blocks/HOPPER)
  (when item (.setItem ^HopperBlockEntity (.getBlockEntity h pos HopperBlockEntity) 0 (ItemStack. ^Item item (int n)))))

(defn- held "Item name -> how many, in a block's slots." [^GameTestHelper h ^BlockPos pos]
  (let [^Container slots (.getBlockEntity (.getLevel h) (.absolutePos h pos))]
    (reduce (fn [found ^ItemStack stack] (if (.isEmpty stack) found (update found (item-key (.getItem stack)) (fnil + 0) (.getCount stack))))
            {} (map #(.getItem slots (int %)) (range (.getContainerSize slots))))))

(defn- slots-of ^PoolBlockEntity [h pos] (living h pos))

(defn hoppers-feed-a-pool [^GameTestHelper h]
  (let [top (at 3 3 3) pool (at 3 2 3) bottom (at 3 1 3)]
    (ground! h)
    (.setBlock h bottom Blocks/STONE)
    (pool! h pool 10000)
    (hopper! h top Items/IRON_INGOT 5)
    (until h "iron goes in at the top, three Dewsteel are thrown out into the world, and the rest waits for mana"
           #(and (= {"gloamroot:dewsteel_ingot" 3} (lying h pool))
                 (= {"minecraft:iron_ingot" 2} (merge-with + (held h pool) (held h top)))
                 (= 1000 (mana h pool))))))

(defn a-pool-refuses-what-it-cannot-change [^GameTestHelper h]
  (let [spots {(at 1 1 1) [:stillpool Items/DIRT "minecraft:dirt"]
               (at 4 1 1) [:stillpool Items/COBBLESTONE "minecraft:cobblestone"]
               (at 1 1 4) [:copper_basin Items/IRON_INGOT "minecraft:iron_ingot"]}]
    (ground! h)
    (doseq [[^BlockPos pos [kind item]] spots]
      (put! h pos kind)
      (.remember (living h pos) {:mana 2000} true)
      (hopper! h (.above pos) item 3))
    (.runAfterDelay h 60 (fn []
                           (doseq [[^BlockPos pos [kind _ path]] spots]
                             (.assertTrue h (= [{} {path 3}] [(held h pos) (held h (.above pos))]) (str kind " should leave " path " in the hopper")))
                           (.succeed h)))))

(defn a-heap-holds-the-pool-up
  "With nobody to pick anything up, a pool on a hopper stops at one full stack, which does not rot."
  [^GameTestHelper h]
  (let [pool (at 3 1 3)]
    (ground! h)
    (pool! h pool 10000)
    (drop! h pool (named "gloamroot:dewsteel_ingot") 63)
    (.setItem (slots-of h pool) PoolBlockEntity/IN (ItemStack. Items/IRON_INGOT 5))
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= [{"gloamroot:dewsteel_ingot" 64} {"minecraft:iron_ingot" 4}] [(lying h pool) (held h pool)])
                                        (str "there was room for one more, but found " (lying h pool) " and " (held h pool)))
                           (.assertTrue h (= 7000 (mana h pool)) "and only that one should be paid for")
                           (let [heaps (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h pool)) 0.6))]
                             (.assertTrue h (= [-32768] (map #(.getAge ^ItemEntity %) heaps)) "it should lie in one heap that lasts"))
                           (.succeed h)))))

(defn a-pack-can-add-infusions
  "The tests bring one of their own: any log, over any wool, becomes 24 sticks for 100 mana."
  [^GameTestHelper h]
  (let [thrown (at 1 2 1) fed (at 6 2 6)]
    (ground! h)
    (doseq [[^BlockPos pos wool] {thrown "white_wool" fed "red_wool"}]
      (.setBlock h (.below pos) ^Block (.getValue BuiltInRegistries/BLOCK (Identifier/parse wool)))
      (pool! h pos 1000))
    (drop! h (.above ^BlockPos thrown) Items/OAK_LOG 3)
    (hopper! h (.above ^BlockPos fed) Items/BIRCH_LOG 4)
    (until h "three logs thrown in should be 72 sticks, and a hopper's pool should stop at two logs' worth, as more would not stack"
           #(and (= {"minecraft:stick" 72} (lying h thrown)) (= 700 (mana h thrown))
                 (= {"minecraft:stick" 48} (lying h fed)) (= 800 (mana h fed))
                 (= {"minecraft:birch_log" 2} (merge-with + (held h fed) (held h (.above ^BlockPos fed))))))))

(defn a-pool-keeps-what-it-holds
  "Through a save and to the client, and nothing is lost when it is broken."
  [^GameTestHelper h]
  (let [pos (at 3 1 3) level (.getLevel h) registry (.registryAccess level)]
    (ground! h)
    (put! h pos :stillpool)
    (let [pool (slots-of h pos)
          tag  (.saveWithFullMetadata pool registry)]
      (.setItem pool PoolBlockEntity/IN (ItemStack. Items/IRON_INGOT 5))
      (doseq [[way saved] {"a save" (.saveWithFullMetadata pool registry)
                           "the client" (.merge tag (.getUpdateTag pool registry))}]
        (let [copy (BlockEntity/loadStatic (.getBlockPos pool) (.getBlockState pool) saved registry)]
          (.assertTrue h (= 5 (.getCount (.getItem ^PoolBlockEntity copy PoolBlockEntity/IN))) (str way " should know what is in it"))))
      (.destroyBlock level (.absolutePos h pos) false)
      (.assertTrue h (= 5 (get (lying h pos) "minecraft:iron_ingot")) (str "broken, it should drop all of it, found " (lying h pos)))
      (.succeed h))))

(defn pipes-feed-a-pool
  "Through the mod loader's own way of moving items, which other mods use."
  [^GameTestHelper h]
  (let [pool (at 3 1 3) flower (at 6 1 6) level (.getLevel h)
        there   (.absolutePos h pool)
        dewsteel (named "gloamroot:dewsteel_ingot")
        push!   (fn [item n] (pipes/push! level there Direction/NORTH item n))
        pull!   (fn [item n] (pipes/pull! level there Direction/DOWN item n))]
    (ground! h)
    (put! h pool :stillpool)
    (put! h flower :broomsedge)
    (.assertTrue h (nil? (pipes/push! level (.absolutePos h flower) Direction/NORTH Items/IRON_INGOT 1)) "a flower has no slots")
    (.assertTrue h (zero? (long (push! Items/DIRT 1))) "dirt should be refused")
    (.assertTrue h (= 3 (long (push! Items/IRON_INGOT 3))) "iron should go in")
    (.assertTrue h (zero? (long (pull! Items/IRON_INGOT 3))) "and not come out again as iron")
    (.remember (living h pool) {:mana 10000} true)
    (.succeedWhen h (fn []
                      (.assertTrue h (= {"gloamroot:dewsteel_ingot" 3} (lying h pool)) "it should change, and be thrown out")
                      (.assertTrue h (zero? (long (pull! dewsteel 64))) "as no pipe can have it")
                      (.assertTrue h (= {} (held h pool)) "leaving nothing")))))

(defn a-pool-spits-out-what-it-no-longer-changes [^GameTestHelper h]
  (let [pool (at 3 2 3) stone (at 3 1 3)]
    (ground! h)
    (.setBlock h stone (plain "changestone"))
    (put! h pool :stillpool)
    (.setItem (slots-of h pool) PoolBlockEntity/IN (ItemStack. Items/COBBLESTONE 4))
    (.runAfterDelay h 30 (fn []
                           (.assertTrue h (= [{} {"minecraft:cobblestone" 4}] [(lying h pool) (held h pool)]) "cobblestone should wait in a dry pool")
                           (.setBlock h stone Blocks/STONE)
                           (until h "but without the Changestone it should come out"
                                  #(and (= {"minecraft:cobblestone" 4} (lying h pool)) (= {} (held h pool))))))))

;; --- the crate and the first old guide ------------------------------------

(defn- crate! [^GameTestHelper h ^BlockPos pos] (.setBlock h pos (plain "hollow_crate")))

(defn- drops-at "Where things lie in a block, measured from its corner." [^GameTestHelper h ^BlockPos pos]
  (let [[x _ z] (real h pos)]
    (set (map (fn [^ItemEntity e] [(- (.getX e) (double x)) (- (.getZ e) (double z))])
              (.getEntitiesOfClass (.getLevel h) ItemEntity (AABB. (.absolutePos h pos)))))))

(defn a-crate-drops-straight-down [^GameTestHelper h]
  (let [crate (at 3 4 3) floor (at 3 1 3)]
    (ground! h)
    (crate! h crate)
    (hopper! h (.above crate) Items/STICK 5)
    (until h "all five should lie in the very middle of the block below"
           #(and (= [{} {}] [(held h crate) (held h (.above crate))]) (= {"minecraft:stick" 5} (lying h floor)) (= #{[0.5 0.5]} (drops-at h floor))))))

(defn a-blocked-crate-waits
  "With a block in the way it holds what it has. A hopper leaves room enough, and takes what falls in."
  [^GameTestHelper h]
  (let [shut (at 2 2 2) open (at 5 2 5)]
    (ground! h)
    (doseq [^BlockPos pos [shut open]] (crate! h pos) (hopper! h (.above pos) Items/STICK 3))
    (.setBlock h (.below ^BlockPos shut) Blocks/STONE)
    (hopper! h (.below ^BlockPos open) nil 0)
    (.runAfterDelay h 50 (fn []
                           (.assertTrue h (= {"minecraft:stick" 3} (held h shut)) "nothing should leave a blocked crate")
                           (.assertTrue h (= {"minecraft:stick" 3} (held h (.below ^BlockPos open))) "the hopper below should have them all")
                           (.setBlock h (.below ^BlockPos shut) Blocks/AIR)
                           (until h "once there is room they should fall" #(= {"minecraft:stick" 3} (lying h (.below ^BlockPos shut))))))))

(defn redstone-spares-what-a-crate-drops
  "It drops all the same, but every plant leaves it alone for ten seconds longer, the Emberbell too."
  [^GameTestHelper h]
  (let [crate (at 3 3 3) bell (at 2 1 3) flower (at 5 1 3) barrel (at 6 1 3) floor (at 3 1 3)]
    (ground! h)
    (crate! h crate)
    (.setBlock h (at 4 3 3) Blocks/REDSTONE_BLOCK)
    (put! h bell :emberbell)
    (put! h flower :broomsedge)
    (.setBlock h barrel Blocks/BARREL)
    (hopper! h (.above crate) Items/COAL 1)
    (.runAfterDelay h 15 (fn [] (.assertTrue h (= {"minecraft:coal" 1} (lying h floor)) "redstone should not hold it back")))
    (.runAfterDelay h 250 (fn [] (.assertTrue h (= {"minecraft:coal" 1} (lying h floor)) "after twelve seconds it should still lie there")))
    (.runAfterDelay h 285 (fn []
                            (.assertTrue h (= [{} {}] [(lying h floor) (held h barrel)]) "after thirteen it should be gone, but not to the barrel")
                            (.assertTrue h (pos? (long (:burn (.data (living h bell)) 0))) "as the Emberbell comes first")
                            (.succeed h)))))

(defn a-crate-keeps-what-it-holds [^GameTestHelper h]
  (let [pos (at 3 1 3) level (.getLevel h) registry (.registryAccess level) there (.absolutePos h pos)]
    (ground! h)
    (crate! h pos)
    (.assertTrue h (= 7 (long (pipes/push! level there Direction/NORTH Items/STICK 7))) "a pipe should be able to fill it")
    (.assertTrue h (zero? (long (pipes/pull! level there Direction/DOWN Items/STICK 7))) "but not to empty it")
    (let [crate (.getBlockEntity level there)
          copy  (BlockEntity/loadStatic there (.getBlockState crate) (.saveWithFullMetadata crate registry) registry)]
      (.assertTrue h (= 7 (.getCount (.getItem ^Container copy 0))) "it should remember that through a save"))
    (.destroyBlock level there false)
    (.assertTrue h (= {"minecraft:stick" 7} (lying h pos)) (str "broken, it should drop all of it, found " (lying h pos)))
    (.succeed h)))

(defn the-old-farm-runs
  "The best-known Endoflame farm, from the days of Minecraft 1.7: a hopper feeds a crate over a wooden pressure plate, and
  the plate locks the hopper. No timers. Only the names of the blocks are ours."
  [^GameTestHelper h]
  (let [most     (volatile! 0)
        burning  (fn [] (count (filter #(pos? (long (:burn (.data (living h (apply at %))) 0))) farm/flowers)))
        coal     (fn [pos] (get (held h (apply at pos)) "minecraft:charcoal" 0))]
    (ground! h)
    (doseq [[pos block] farm/blocks] (.setBlock h ^BlockPos (apply at pos) ^BlockState (farm/state block)))
    (world/aim-at! (.getLevel h) (real h (apply at farm/caster)) (world/middle (real h (apply at farm/pool))))
    (.setItem ^Container (.getBlockEntity (.getLevel h) (.absolutePos h (apply at farm/chest))) 0 (ItemStack. Items/CHARCOAL 32))
    (.onEachTick h (fn [] (vswap! most max (get (lying h (apply at farm/plate)) "minecraft:charcoal" 0))))
    (.runAfterDelay h 780
                    (fn []
                      (let [plate (get (lying h (apply at farm/plate)) "minecraft:charcoal" 0)
                            eaten (- 32 (long (reduce + plate (map coal [farm/chest farm/hopper farm/crate]))))
                            left  (reduce + (map #(long (:burn (.data (living h (apply at %))) 0)) farm/flowers))
                            made  (long (reduce + (map #(mana h (apply at %)) (conj farm/flowers farm/caster farm/pool))))
                            due   (- (* 1200 eaten) (quot (* 3 (long left)) 2))]
                        (println "gloamroot: the old farm has burned" eaten "charcoal, with" (burning) "flowers lit," plate "waiting and"
                                 (mana h (apply at farm/pool)) "mana in the pool. Never more than" @most "lay on the plate.")
                        (.assertTrue h (boolean (= 6 eaten (burning))) (str "each flower should have taken one piece, found " eaten " eaten and " (burning) " lit"))
                        (.assertTrue h (boolean (= 1 plate @most)) (str "only one should ever lie on the plate, found " @most))
                        (.assertTrue h (boolean (<= 0 (- due made) 170)) (str "no mana should be lost: " due " due and " made " found"))
                        (.succeed h))))))

;; --- trees ----------------------------------------------------------------

(defn the-old-tree-farm-runs
  "A tree farm from 2014 with no redstone in it, on its own saplings. It is done when it has planted three more than it was given.
  Leaves drop them by chance, so some farms go hungry for a while. Of fifty, the unluckiest planted six of its own in ten minutes."
  [^GameTestHelper h]
  (let [level   (.getLevel h)
        [x _ z :as origin] (real h (at 16 1 0))
        there   #(mapv + origin %)
        saplings #(into #{} (filter (fn [pos] (.is (.getBlockState level (world/->pos (there pos))) Blocks/OAK_SAPLING))) tree-farm/trees)
        before  (volatile! #{})
        planted (volatile! 0)]
    ;; It is wider than the test's own box, and nothing falls or ages outside that by itself.
    (doseq [cx (range (dec (quot x 16)) (+ 2 (quot x 16))) cz (range (dec (quot z 16)) (+ 2 (quot z 16)))]
      (.setChunkForced level (int cx) (int cz) true))
    (tree-farm/build! level origin)
    (.onEachTick h (fn []
                     (let [now (saplings)]
                       (vswap! planted + (count (remove @before now)))
                       (vreset! before now))))
    (.succeedWhen h (fn []
                      (let [^Container chest (.getBlockEntity level (world/->pos (there tree-farm/logs)))
                            logs (reduce + (map #(.getCount (.getItem chest (int %))) (range (.getContainerSize chest))))]
                        (.assertTrue h (boolean (<= (+ 3 (long tree-farm/thrown-in)) (long @planted)))
                                     (str "it should live on its own saplings, planted " @planted))
                        (.assertTrue h (boolean (<= 60 (long logs))) (str "and bring in the wood, found " logs)))))))

(defn- biter!
  "A Strandcaster with so much mana that bites, aimed along a row of blocks at a pool."
  [^GameTestHelper h ^BlockPos pos pool mana]
  (put! h pool :stillpool)
  (caster! h pos pool mana)
  (world/fit! (.getLevel h) (real h pos) :gnawthorn))

(defn a-bite-cuts-and-flies-on
  "It costs 24 mana a block, and what the block drops lies where it was."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) pool (at 7 1 1)]
    (ground! h)
    (doseq [x [3 4 5]] (.setBlock h (at x 1 1) Blocks/OAK_LOG))
    (biter! h caster pool 160)
    (until h "three logs should fall, and the pool get the rest"
           #(and (= [88 0] [(mana h pool) (mana h caster)])
                 (= 3 (long (lying-around h (at 4 1 1))))
                 (every? (fn [x] (= Blocks/AIR (block-at h (at x 1 1)))) [3 4 5])))))

(defn a-bite-runs-dry
  "160 mana pays for six. The seventh stops it."
  [^GameTestHelper h]
  ;; Beside the test's own box, which is too short.
  (let [caster (at 12 2 0)]
    (doseq [z (range 2 9)] (.setBlock h (at 12 2 z) Blocks/OAK_LOG))
    (biter! h caster (at 12 2 10) 160)
    (.succeedWhen h (fn []
                      (.assertTrue h (and (zero? (mana h caster)) (nil? (:shot (.data (living h caster))))) "the burst should be spent")
                      (.assertTrue h (= [8] (filterv #(= Blocks/OAK_LOG (block-at h (at 12 2 %))) (range 2 9))) "on the first six logs")
                      (.assertTrue h (zero? (mana h (at 12 2 10))) "and none of it reach the pool")))))

(defn some-things-are-too-hard-to-bite [^GameTestHelper h]
  (let [rows [[1 Blocks/BEDROCK false] [3 Blocks/OBSIDIAN true] [5 (@registry/blocks :copper_basin) false]]]
    (ground! h)
    (doseq [[z ^Block wall _] rows]
      (.setBlock h (at 4 1 z) wall)
      (biter! h (at 1 1 z) (at 7 1 z) 160))
    (.runAfterDelay h 80 (fn []
                           (doseq [[z ^Block wall through?] rows]
                             (.assertTrue h (= through? (not= wall (block-at h (at 4 1 z)))) (str wall " should " (if through? "give way" "hold"))))
                           (.assertTrue h (= 160 (mana h (at 1 1 1))) "and nobody fires at bedrock")
                           (.succeed h)))))

(defn a-caster-wears-what-it-is-given
  "By hand: on with one click, off with an empty one, and it falls out when the caster is broken."
  [^GameTestHelper h]
  (let [caster (at 3 1 3)
        thorn  ^Item (@registry/items "gnawthorn")
        player (.makeMockPlayer h GameType/SURVIVAL)
        worn   #(:fitted (.data (living h caster)))
        click! (fn [^ItemStack stack]
                 (.setItemInHand player InteractionHand/MAIN_HAND stack)
                 ;; The helper's own click passes by what listens for clicks, and that is all there is to this.
                 (#'twig/fit player (.getLevel h) InteractionHand/MAIN_HAND (real h caster) (@registry/items "dowsing_twig")))]
    (ground! h)
    (put! h caster :strandcaster)
    (click! (ItemStack. thorn 3))
    (.assertTrue h (= [:gnawthorn 2] [(worn) (.getCount (.getMainHandItem player))]) "it should take one of three")
    (click! ItemStack/EMPTY)
    (.assertTrue h (and (nil? (worn)) (.contains (.getInventory player) (ItemStack. thorn))) "and give it back to an empty hand")
    (click! (ItemStack. thorn))
    (.destroyBlock (.getLevel h) (.absolutePos h caster) true)
    (.assertTrue h (= {"gloamroot:strandcaster" 1 "gloamroot:gnawthorn" 1} (lying h caster)) (str "broken, it should drop both, found " (lying h caster)))
    (.succeed h)))

(defn visitors-change-nothing
  "In adventure mode a garden is to look at."
  [^GameTestHelper h]
  (let [caster (at 3 1 3)
        twig   (@registry/items "dowsing_twig")
        level  (.getLevel h)
        hit    (BlockHitResult. (Vec3/atCenterOf (.absolutePos h caster)) Direction/UP (.absolutePos h caster) false)
        state  #(.data (living h caster))
        click! (fn [^GameType mode item]
                 (let [player (.makeMockPlayer h mode)]
                   (.updatePlayerAbilities mode (.getAbilities player))
                   (.setItemInHand player InteractionHand/MAIN_HAND (ItemStack. ^Item item))
                   (twig/click! twig player level InteractionHand/MAIN_HAND hit)))]
    (ground! h)
    (put! h caster :strandcaster)
    (doseq [mode [GameType/ADVENTURE GameType/SPECTATOR] item [twig (@registry/items "gnawthorn")]]
      (let [before (state)]
        (.assertTrue h (and (nil? (click! mode item)) (= before (state))) (str mode " should change nothing"))))
    (.assertTrue h (boolean (and (click! GameType/SURVIVAL (@registry/items "gnawthorn")) (= :gnawthorn (:fitted (state))))) "anyone else may")
    (.succeed h)))

(defn- frame! "An item frame on the north side of a block." [^GameTestHelper h ^BlockPos pos ^Item shows]
  (let [frame (ItemFrame. (.getLevel h) (.absolutePos h (.north pos)) Direction/NORTH)]
    (.setItem frame (ItemStack. shows))
    (.addFreshEntity (.getLevel h) frame)))

(defn- plot!
  "A Foxglove on a hill of dirt, two high, with stone all about and dirt in those places."
  [^GameTestHelper h dirt]
  (ground! h)
  (doseq [pos (concat [(at 3 0 3) (at 3 1 3)] dirt)] (.setBlock h ^BlockPos pos Blocks/DIRT))
  (put! h (at 3 2 3) :foxglove))

(defn a-foxglove-plants-on-its-own-kind-of-ground [^GameTestHelper h]
  (let [near (at 1 0 1) far (at 7 0 7)]
    (plot! h [near far])
    (drop! h (at 5 1 3) Items/OAK_SAPLING 3)
    ;; This cannot be planted, and that will not stand on dirt. Neither should hold it up.
    (drop! h (at 5 1 4) Items/STICK 1)
    (drop! h (at 5 1 2) Items/WHEAT_SEEDS 1)
    (.runAfterDelay h 110 (fn []
                            (.assertTrue h (= [Blocks/OAK_SAPLING Blocks/OAK_SAPLING] (map #(block-at h (.above ^BlockPos %)) [near far]))
                                         "one on each of the two patches, up to four blocks away")
                            (.assertTrue h (= {"minecraft:oak_sapling" 1 "minecraft:stick" 1 "minecraft:wheat_seeds" 1} (lying h (at 5 1 3)))
                                         (str "and nothing on stone, so the third should lie there, found " (lying h (at 5 1 3))))
                            (.succeed h)))))

(defn a-foxglove-minds-frames-and-redstone [^GameTestHelper h]
  (let [patch (at 1 0 1) above (.above patch)]
    (plot! h [patch])
    ;; On the lower block of its hill, which is level with the ground, so the ground beside that has to go.
    (.setBlock h (at 3 0 2) Blocks/AIR)
    (frame! h (at 3 0 3) Items/BIRCH_SAPLING)
    (.setBlock h (at 2 2 3) Blocks/REDSTONE_BLOCK)
    (drop! h (at 4 1 4) Items/OAK_SAPLING 1)
    (drop! h (at 4 1 4) Items/BIRCH_SAPLING 1)
    (.runAfterDelay h 90 (fn []
                           (.assertTrue h (= Blocks/AIR (block-at h above)) "redstone should stop it")
                           (.setBlock h (at 2 2 3) Blocks/AIR)
                           (until h "then it should plant what the frame shows" #(= Blocks/BIRCH_SAPLING (block-at h above)))))))

(defn a-foxglove-can-look-closely
  "By kind, snowy podzol is as good as any. When told to look closely, it is not."
  [^GameTestHelper h]
  (let [snowy (at 1 0 1) flower (at 3 2 3)
        white (.setValue (.defaultBlockState Blocks/PODZOL) BlockStateProperties/SNOWY true)
        drop1 #(drop! h (at 4 1 4) Items/OAK_SAPLING %)]
    (plot! h [])
    (.setBlock h snowy ^BlockState white)
    (.setBlock h (at 3 0 3) Blocks/PODZOL)
    (.assertTrue h (boolean (world/exact! (.getLevel h) (real h flower))) "the twig should turn it on")
    (drop1 1)
    (.runAfterDelay h 90 (fn []
                           (.assertTrue h (= Blocks/AIR (block-at h (.above snowy))) "it should find no ground just like its own")
                           (.assertTrue h (not (world/exact! (.getLevel h) (real h flower))) "and off again")
                           (until h "then any podzol will do" #(= Blocks/OAK_SAPLING (block-at h (.above snowy))))))))

(defn- plant-by-hand! "Sets a block as a player would, so that the player answers for it." [^GameTestHelper h ^BlockPos pos kind player]
  (put! h pos kind)
  (world/placed (.getLevel h) (.absolutePos h pos) player))

(defn a-bite-minds-whose-land-it-is
  "Nobody else's caster cuts a log on claimed land. Once the land's owner aims it, it does."
  [^GameTestHelper h]
  (let [caster   (at 1 1 1) pool (at 7 1 1) log (at 4 1 1)
        owner    (.makeMockPlayer h GameType/SURVIVAL)
        stranger (.makeMockPlayer h GameType/SURVIVAL)
        level    (.getLevel h)
        hit      (fn [^BlockPos pos] (BlockHitResult. (Vec3/atCenterOf (.absolutePos h pos)) Direction/UP (.absolutePos h pos) false))
        aim!     (fn [player] (twig/touch! level player (hit caster)) (twig/touch! level player (hit pool)))]
    (ground! h)
    (.setBlock h log Blocks/OAK_LOG)
    (claims/claim! (.absolutePos h log) (.getUUID owner))
    (put! h pool :stillpool)
    (plant-by-hand! h caster :strandcaster owner)
    (.assertTrue h (= (.getUUID owner) (:owner (.data (living h caster)))) "whoever places a caster should answer for it")
    (world/fit! level (real h caster) :gnawthorn)
    (.assertTrue h (= :aimed (aim! stranger)) "it should see past the log")
    (fill! h caster 160)
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= Blocks/OAK_LOG (block-at h log)) "aimed by a stranger, it should leave the log alone")
                           (.assertTrue h (zero? (mana h caster)) "though it did fire")
                           (aim! owner)
                           (fill! h caster 160)
                           (until h "aimed by the land's owner, it should bite" #(and (= Blocks/AIR (block-at h log)) (= 136 (mana h pool))))))))

(defn a-shot-is-its-first-owners
  "A stranger's shot does not become the land's owner's when they take over the caster while it flies."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) pool (at 7 1 1) log (at 5 1 1)
        owner    (.makeMockPlayer h GameType/SURVIVAL)
        stranger (.makeMockPlayer h GameType/SURVIVAL)
        level    (.getLevel h)
        flying   (volatile! false)]
    (ground! h)
    (.setBlock h log Blocks/OAK_LOG)
    (claims/claim! (.absolutePos h log) (.getUUID owner))
    (biter! h caster pool 160)
    (world/answer-for! level (real h caster) stranger)
    (.onEachTick h (fn [] (when (and (not @flying) (:shot (.data (living h caster))))
                            (vreset! flying true)
                            (world/answer-for! level (real h caster) owner))))
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (boolean (and @flying (zero? (mana h caster)))) "it should have fired")
                           (.assertTrue h (= Blocks/OAK_LOG (block-at h log)) "and left the log alone")
                           (.succeed h)))))

(defn a-claimed-garden-is-only-its-owners
  "Nobody else may aim, fit, turn or prune what stands on claimed land."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) fork (at 3 1 3) broom (at 5 1 5) spots [caster fork broom]
        level  (.getLevel h)
        owner    (.makeMockPlayer h GameType/SURVIVAL)
        stranger (.makeMockPlayer h GameType/SURVIVAL)
        [twig thorn] (map @registry/items ["dowsing_twig" "gnawthorn"])
        click! (fn [^net.minecraft.world.entity.player.Player player item ^BlockPos pos]
                 (.setItemInHand player InteractionHand/MAIN_HAND (ItemStack. ^Item item))
                 (twig/click! twig player level InteractionHand/MAIN_HAND
                              (BlockHitResult. (Vec3/atCenterOf (.absolutePos h pos)) Direction/UP (.absolutePos h pos) false)))
        try-all! (fn [player]
                   (let [before (mapv #(.data (living h %)) spots)]
                     (click! player thorn caster)
                     (click! player twig caster)
                     (click! player twig fork) ; aims the caster at the Forkthorn
                     (click! player twig fork) ; turns the Forkthorn
                     (click! player Items/SHEARS broom)
                     (mapv #(not= %1 (.data (living h %2))) before spots)))]
    (ground! h)
    (doseq [[pos kind] [[caster :strandcaster] [fork :forkthorn] [broom :broomsedge]]]
      (put! h pos kind)
      (claims/claim! (.absolutePos h pos) (.getUUID owner)))
    (.assertTrue h (= [false false false] (try-all! stranger)) "a stranger should change nothing")
    (.assertTrue h (= [true true true] (try-all! owner)) "and the owner all of it")
    (.assertTrue h (= [:gnawthorn true true] [(:fitted (.data (living h caster))) (:turned (.data (living h fork))) (:snipped (.data (living h broom)))])
                 "as they meant to")
    (.succeed h)))

(defn a-foxglove-minds-whose-land-it-is
  "Of two patches it plants only the one that nobody else has claimed, and keeps the other sapling for later."
  [^GameTestHelper h]
  (let [free (at 1 0 1) claimed (at 1 0 5)
        owner    (.makeMockPlayer h GameType/SURVIVAL)
        stranger (.makeMockPlayer h GameType/SURVIVAL)]
    (claims/claim! (.absolutePos h (.above claimed)) (.getUUID owner))
    (plot! h [free claimed])
    (plant-by-hand! h (at 3 2 3) :foxglove stranger)
    (drop! h (at 5 1 3) Items/OAK_SAPLING 2)
    (.runAfterDelay h 150 (fn []
                            (.assertTrue h (= [Blocks/OAK_SAPLING Blocks/AIR] (map #(block-at h (.above ^BlockPos %)) [free claimed]))
                                         "a stranger's should plant only on free land")
                            (.assertTrue h (= {"minecraft:oak_sapling" 1} (lying h (at 5 1 3))) "and lose no sapling over it")
                            (plant-by-hand! h (at 3 2 3) :foxglove owner)
                            (until h "the owner's should plant there too" #(= Blocks/OAK_SAPLING (block-at h (.above claimed))))))))

;; --- sweeping up ----------------------------------------------------------

(defn- fill-up! "Every slot of a container, with 64 of something." [^GameTestHelper h ^BlockPos pos ^Item item]
  (let [^Container slots (.getBlockEntity (.getLevel h) (.absolutePos h pos))]
    (dotimes [i (.getContainerSize slots)] (.setItem slots i (ItemStack. item 64)))))

(declare block-at)

(defn a-broomsedge-sweeps-up
  "Everything within six blocks at once, after three seconds."
  [^GameTestHelper h]
  (let [flower (at 0 1 0) chest (at 0 1 1) near [(at 6 1 6) (at 3 1 3) (at 6 1 0)] far (at 7 1 3)]
    (ground! h)
    (put! h flower :broomsedge)
    (.setBlock h chest Blocks/CHEST)
    (doseq [pos (conj near far)] (drop! h pos Items/COBBLESTONE 40))
    (.runAfterDelay h 55 (fn [] (.assertTrue h (= {} (held h chest)) "it should leave things a while")))
    (.runAfterDelay h 70 (fn []
                           (.assertTrue h (= [{"minecraft:cobblestone" 120} {"minecraft:cobblestone" 40}] [(held h chest) (lying h far)])
                                        (str "what lies near should all be in the chest, and what lies far should stay, found " (held h chest)))
                           (.assertTrue h (= (repeat 3 "minecraft:cobblestone") (map first (get-in (.data (living h flower)) [:swept :things]))) "and it should remember them, for show")
                           (.succeed h)))))

(defn a-broomsedge-fills-one-chest-after-another
  "In a fixed order, whatever they hold already."
  [^GameTestHelper h]
  (let [flower (at 3 1 3) first-chest (at 2 1 3) second-chest (at 4 1 3)]
    (ground! h)
    (put! h flower :broomsedge)
    (doseq [pos [first-chest second-chest]] (.setBlock h ^BlockPos pos Blocks/BARREL))
    (fill-up! h first-chest Items/COBBLESTONE)
    (.setItem ^Container (.getBlockEntity (.getLevel h) (.absolutePos h first-chest)) 5 (ItemStack. Items/DIRT 60))
    (drop! h (at 3 1 5) Items/DIRT 12)
    (until h "four should top up the first barrel and the rest go in the second"
           #(= [64 {"minecraft:dirt" 8}] [(get (held h first-chest) "minecraft:dirt") (held h second-chest)]))))

(defn a-broomsedge-loses-nothing
  "It leaves what does not fit, or has nowhere to go, and never puts two where one goes."
  [^GameTestHelper h]
  ;; All within the test's own box: further out, dropped items may not age.
  (let [full (at 1 1 1) alone (at 1 1 6) shelf (at 5 1 5) barrel (.east full) books (.east shelf)]
    (ground! h)
    (doseq [pos [full alone shelf]] (put! h pos :broomsedge))
    (.setBlock h barrel Blocks/BARREL)
    (fill-up! h barrel Items/COBBLESTONE)
    (.setBlock h books Blocks/CHISELED_BOOKSHELF)
    (drop! h (at 1 1 3) Items/DIRT 5)
    (drop! h (at 5 1 3) Items/BOOK 8)
    (.runAfterDelay h 80 (fn []
                           (.assertTrue h (= {"minecraft:dirt" 5} (lying h (at 1 1 3))) "dirt that fits nowhere should be left")
                           (.assertTrue h (= [{"minecraft:book" 6} {"minecraft:book" 2}] [(held h books) (lying h (at 5 1 3))])
                                        (str "six books should fit on the shelf, found " (held h books) " and " (lying h (at 5 1 3))))
                           (.succeed h)))))

(defn a-broomsedge-empties-a-pool
  "The whole line: hopper, pool, flower, barrel."
  [^GameTestHelper h]
  (let [pool (at 3 1 3) flower (at 4 1 3) barrel (at 5 1 3)]
    (ground! h)
    (pool! h pool 9000)
    (hopper! h (.above pool) Items/IRON_INGOT 3)
    (put! h flower :broomsedge)
    (.setBlock h barrel Blocks/BARREL)
    (until h "three iron should end as three Dewsteel in the barrel"
           #(and (= {"gloamroot:dewsteel_ingot" 3} (held h barrel)) (= {} (lying h pool) (held h pool)) (zero? (mana h pool))))))

(defn a-broomsedge-robs-no-pool
  "What a pool is about to change is the pool's, even if it must wait for mana. Rubbish in it is not."
  [^GameTestHelper h]
  (let [pool (at 3 1 3) flower (at 4 1 3) barrel (at 5 1 3)]
    (ground! h)
    (pool! h pool 100)
    (put! h flower :broomsedge)
    (.setBlock h barrel Blocks/BARREL)
    (drop! h (.above pool) Items/IRON_INGOT 2)
    (drop! h (.above pool) Items/DIRT 2)
    (.runAfterDelay h 80 (fn []
                           (.assertTrue h (= [{"minecraft:iron_ingot" 2} {"minecraft:dirt" 2}] [(lying h pool) (held h barrel)])
                                        (str "only the dirt should go, found " (lying h pool) " and " (held h barrel)))
                           (.succeed h)))))

(defn everyone-may-take-what-lies-there
  "Nothing is a Broomsedge's until it takes it: a hopper below comes first, and so does a player who stands there."
  [^GameTestHelper h]
  (let [flower (at 3 1 3) barrel (at 4 1 3) grate (at 1 1 1)
        player (.makeMockPlayer h GameType/SURVIVAL)]
    (ground! h)
    (put! h flower :broomsedge)
    (.setBlock h barrel Blocks/BARREL)
    (.setBlock h grate Blocks/HOPPER)
    (drop! h (.above grate) Items/DIRT 3)
    (drop! h (at 5 1 5) Items/STICK 5)
    (.runAfterDelay h 40
                    (fn []
                      (doseq [item (.getEntitiesOfClass (.getLevel h) ItemEntity (AABB. (.absolutePos h (at 5 1 5))))]
                        (.playerTouch ^ItemEntity item player))
                      (.assertTrue h (= [{"minecraft:dirt" 3} {} {}] [(held h grate) (held h barrel) (lying h (at 5 1 5))]) "they should get all of it")
                      (.succeed h)))))

(defn fire-comes-before-the-broom
  "An Emberbell takes fuel one tick before a Broomsedge would, and only one piece. Guides count on it."
  [^GameTestHelper h]
  (let [bell (at 3 1 3) flower (at 5 1 3) barrel (at 6 1 3)]
    (ground! h)
    (put! h flower :broomsedge)
    (.setBlock h barrel Blocks/BARREL)
    (put! h bell :emberbell)
    (drop! h (at 4 1 5) Items/COAL 1)
    (.runAfterDelay h 55 (fn [] (.assertTrue h (= {"minecraft:coal" 1} (lying h (at 4 1 5))) "for three seconds nobody should touch it")))
    (.runAfterDelay h 70 (fn []
                           (.assertTrue h (pos? (long (:burn (.data (living h bell)) 0))) "then it should burn")
                           (.assertTrue h (= {} (held h barrel)) "and not be swept up")
                           (drop! h (at 4 1 5) Items/COAL 2)))
    (.runAfterDelay h 145 (fn []
                            (.assertTrue h (= {"minecraft:coal" 2} (held h barrel)) "what it is too busy to burn should go in the barrel")
                            (.succeed h)))))

(defn a-shot-flies-past-flowers
  "A flower between a caster and its pool takes nothing, but one with nothing beyond it is fed."
  [^GameTestHelper h]
  (let [caster (at 1 1 1) bells [(at 3 1 1) (at 4 1 1)] pool (at 6 1 1)
        other (at 1 1 5) last-bell (at 5 1 5)]
    (ground! h)
    (doseq [pos bells] (put! h pos :hearthbell))
    ;; Dry flowers near a pool would drink from it, so these stay full.
    (doseq [pos bells] (fill! h pos 100))
    (put! h pool :stillpool)
    (put! h last-bell :broomsedge)
    (caster! h caster pool 160)
    (caster! h other last-bell 160)
    (.assertTrue h (= (real h pool) (world/landing (.getLevel h) (real h caster) (:aim (.data (living h caster))))) "it should be aimed at the pool")
    (until h "both shots should land where they were meant to"
           #(and (= 160 (mana h last-bell)) (= 360 (+ (long (mana h pool)) (long (mana h (bells 0))) (long (mana h (bells 1)))))
                 (zero? (mana h caster))))))

(defn a-pool-tells-a-comparator [^GameTestHelper h]
  (let [pool (at 3 1 3) level (.getLevel h)
        reads (fn [] (.getAnalogOutputSignal (.getBlockState h pool) level (.absolutePos h pool) Direction/NORTH))]
    (ground! h)
    (put! h pool :stillpool)
    (.setBlock h (at 4 1 3) ^BlockState (.setValue (.defaultBlockState Blocks/COMPARATOR) ComparatorBlock/FACING Direction/WEST))
    (.setBlock h (at 5 1 3) Blocks/REDSTONE_LAMP)
    (.assertTrue h (= 0 (reads)) "an empty pool should be silent")
    (.runAfterDelay h 5 (fn []
                          (fill! h pool 500000)
                          (.assertTrue h (= 7 (reads)) "half full, it should say 7")
                          (until h "and the comparator should light a lamp"
                                 #(.getValue (.getBlockState h (at 5 1 3)) RedstoneLampBlock/LIT))))))

(defn a-hopper-drains-a-pool
  "From below, what the pool has made, or what it cannot change. What it still has to change stays. A locked one takes nothing."
  [^GameTestHelper h]
  (let [pool (at 2 2 2) hopper (at 2 1 2) shut (at 6 2 6) locked (at 6 1 6)]
    (ground! h)
    (doseq [[p b] [[pool hopper] [shut locked]]] (hopper! h b nil 0) (pool! h p 3000))
    (.setBlock h (at 5 1 6) Blocks/REDSTONE_BLOCK)
    (drop! h (.above pool) Items/IRON_INGOT 2)
    (drop! h (.above pool) Items/DIRT 2)
    (drop! h (.above shut) Items/DIRT 2)
    (.runAfterDelay h 90 (fn []
                           (.assertTrue h (= [{"gloamroot:dewsteel_ingot" 1 "minecraft:dirt" 2} {"minecraft:iron_ingot" 1}] [(held h hopper) (lying h pool)])
                                        (str "found " (held h hopper) " below and " (lying h pool) " in the pool"))
                           (.assertTrue h (= [{} {"minecraft:dirt" 2}] [(held h locked) (lying h shut)]) "redstone should lock a hopper")
                           (.succeed h)))))

(defn saplings-become-trees [^GameTestHelper h]
  (let [flower (at 3 1 3) pool (at 1 1 5)]
    (ground! h)
    (pool! h pool 20000)
    (put! h flower :rainbell)
    (let [saplings (field! h (.setValue (.defaultBlockState Blocks/OAK_SAPLING) SaplingBlock/STAGE (int 1)))]
      (until h "one of the saplings should be a tree" #(some (fn [spot] (= Blocks/OAK_LOG (block-at h spot))) saplings)))))

(defn redstone-stops-a-rainbell [^GameTestHelper h]
  (let [flower (at 2 1 2) crop (at 4 1 2) pool (at 5 1 5)]
    (ground! h)
    (pool! h pool 1000)
    (put! h flower :rainbell)
    (.setBlock h (at 1 1 2) Blocks/REDSTONE_BLOCK)
    (wheat! h crop)
    (.runAfterDelay h 100 (fn []
                            (.assertTrue h (= [800 200] [(mana h pool) (mana h flower)]) "it should drink, but spend nothing")
                            (.succeed h)))))

(defn a-broomsedge-reads-frames [^GameTestHelper h]
  (let [flower (at 3 1 3) ^BlockPos dirt (at 2 1 3) other (at 4 1 3) level (.getLevel h)]
    (ground! h)
    (put! h flower :broomsedge)
    (doseq [pos [dirt other]] (.setBlock h ^BlockPos pos Blocks/BARREL))
    (let [frame (ItemFrame. level (.absolutePos h (.north dirt)) Direction/NORTH)]
      (.setItem frame (ItemStack. Items/DIRT))
      (.addFreshEntity level frame))
    (drop! h (at 3 1 5) Items/STICK 3)
    (drop! h (at 5 1 5) Items/DIRT 12)
    (.runAfterDelay h 70
                    (fn []
                      (.assertTrue h (= [{"minecraft:dirt" 12} {"minecraft:stick" 3}] [(held h dirt) (held h other)])
                                   (str "the frame should sort them, found " (held h dirt) " and " (held h other)))
                      (.assertTrue h (= :except (world/next-mode! level (real h flower))) "the twig should turn that round")
                      (drop! h (at 3 1 5) Items/STICK 2)
                      (.setBlock h other Blocks/AIR)
                      ;; With the three that spill out of the barrel that went.
                      (until h "then everything but dirt should go there"
                             #(= {"minecraft:dirt" 12 "minecraft:stick" 5} (held h dirt)))))))

(defn a-broomsedge-reaches-further-on-mana [^GameTestHelper h]
  (let [flower (at 0 1 0) chest (at 0 1 1) far (at 7 1 7)]
    (ground! h)
    (put! h flower :broomsedge)
    (.setBlock h chest Blocks/BARREL)
    (drop! h far Items/DIRT 20)
    (fill! h flower 100)
    (until h "it should reach seven blocks, for one mana each time it sweeps"
           #(= [{"minecraft:dirt" 20} 99] [(held h chest) (mana h flower)]))))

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
   "broomsedge"   [3 1 '[gloamroot:duskwort hopper gloamroot:dewsteel_ingot]]
   "foxglove"     [3 1 '[gloamroot:cinderwort dropper gloamroot:dewsteel_ingot]]
   "gnawthorn"    [3 3 '[_ gloamroot:dewsteel_ingot _ gloamroot:dewsteel_ingot piston gloamroot:dewsteel_ingot _ redstone _]]
   "forkthorn"    [3 3 '[_ gloamroot:duskwort _ gloamroot:duskwort gloamroot:dewsteel_ingot gloamroot:duskwort _ gloamroot:duskwort _]]
   "strandcaster"  [3 3 '[oak_log oak_log oak_log gold_ingot gloamroot:duskwort _ birch_log oak_log oak_log]]
   "copper_strandcaster" [3 3 '[oak_log oak_log oak_log copper_ingot gloamroot:duskwort _ birch_log oak_log oak_log]]
   "copper_basin" [3 2 '[copper_ingot _ copper_ingot copper_ingot copper_ingot copper_ingot]]
   "hollow_crate" [3 3 '[oak_planks birch_planks oak_planks oak_planks gloamroot:duskwort oak_planks oak_planks _ oak_planks]]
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
  (let [paths ["stillpool" "emberbell" "rainbell" "strandcaster" "changestone" "supperbell" "hearthbell" "broomsedge" "copper_strandcaster" "copper_basin" "forkthorn"
               "hollow_crate" "foxglove"]
        spots (map #(at (* 3 (mod % 3)) 1 (* 3 (quot % 3))) (range))]
    (doseq [[path ^BlockPos pos] (map vector paths spots)]
      (.setBlock h pos ^Block (.getValue BuiltInRegistries/BLOCK (registry/id path)))
      (.destroyBlock (.getLevel h) (.absolutePos h pos) true))
    (doseq [[path pos] (map vector paths spots)]
      (.assertTrue h (= {(str "gloamroot:" path) 1} (lying h pos)) (str path " should drop itself, found " (lying h pos))))
    (.succeed h)))

;; --- the wild -------------------------------------------------------------

(defn- greyroot ^Block [] (.getValue BuiltInRegistries/BLOCK (registry/id "greyroot")))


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
    ;; Waxed, or now and then it greens halfway through, and a greener caster fires bigger bursts.
    (.setBlock h basin (copper-state :copper_basin 0 true))
    (.setBlock h caster (copper-state :copper_strandcaster 0 true))
    (let [[x y z] (real h basin)] (world/aim-at! (.getLevel h) (real h caster) [(+ x 0.5) (+ y 0.3) (+ z 0.5)]))
    (put! h bell :emberbell)
    (drop! h (at 1 1 2) Items/OAK_PLANKS 1)
    (until h "a plank's 225 mana should end as five bursts of 40 and 25 left over"
           #(and (= 200 (mana h basin)) (= 25 (mana h caster)) (zero? (mana h bell))))))

(defn copper-cannot-make-dewsteel [^GameTestHelper h]
  (let [basin (at 3 1 3)]
    (ground! h)
    (.setBlock h basin (copper-state :copper_basin 2 false))
    (.remember (living h basin) {:mana 2800} true)
    (drop! h (at 3 2 3) Items/IRON_INGOT 1)
    (.runAfterDelay h 60 (fn []
                           (.assertTrue h (= {"minecraft:iron_ingot" 1} (lying h basin)) "a full basin that is not green all over should fall short")
                           (.assertTrue h (= 2800 (mana h basin)) "and lose nothing")
                           (.setBlock h basin (copper-state :copper_basin 3 false))
                           (.remember (living h basin) {:mana 10000} true)
                           (until h "but the greenest can" #(= {"gloamroot:dewsteel_ingot" 1} (lying h basin)))))))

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
    (.remember (living h pos) {:mana 9000} true)
    (use-item! h pos axe)
    (.assertTrue h (= [[2 false] 2800] [(look) (mana h pos)]) "scraped, it holds less")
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
    (put! h caster :strandcaster)
    (.remember (living h caster) {:mana 160} true)
    (until h "it should still fire, and hit the pool to its north" #(= 160 (mana h pool)))))

(defn old-names-still-work
  "A Strandcaster was a Sporecaster until 2026 ended, and worlds from then must keep theirs."
  [^GameTestHelper h]
  (doseq [[old kind] {"sporecaster" :strandcaster, "copper_sporecaster" :copper_strandcaster}]
    (let [^Block block (@registry/blocks kind)]
      (.assertTrue h (identical? block (.getValue BuiltInRegistries/BLOCK (registry/id old))) (str old " should still be a block"))
      (.assertTrue h (identical? (.asItem block) (.getValue BuiltInRegistries/ITEM (registry/id old))) (str old " should still be an item"))
      ;; And as a saved world has them.
      (let [ops   (.createSerializationContext (.registryAccess (.getLevel h)) NbtOps/INSTANCE)
            read  (fn [^Codec codec text] (.getOrThrow (.parse codec ops (TagParser/parseCompoundFully text))))
            state (read BlockState/CODEC (str "{id:\"gloamroot:" old "\"}"))
            stack (read ItemStack/CODEC (str "{id:\"gloamroot:" old "\",count:3}"))]
        (.assertTrue h (identical? block (.getBlock ^BlockState state)) (str "a saved " old " should load as a block"))
        (.assertTrue h (.is ^ItemStack stack (.asItem block)) (str "a saved " old " should load as an item")))))
  (.succeed h))

(defn a-caster-tells-which-way-a-burst-came
  [^GameTestHelper h]
  (let [from (at 1 1 1) to (at 5 1 1)]
    (ground! h)
    (put! h to :strandcaster)
    (caster! h from to 160)
    (until h "it should show what came in from the west"
           #(let [{:keys [dir lit]} (:hit (.data (living h to)))]
              (and dir (< 0.9 (double (first dir))) (= 0 lit) (= 160 (mana h to)))))))

(def spoiled
  "Saved text that should do no harm: a kind, and what its save says."
  [[:strandcaster "{:mana 500, :aim [1.0]}"]
   [:strandcaster "{:mana 0, :shot {:dir nil, :born 1}}"]
   [:strandcaster "{:mana 0, :shot {:dir [0.0 0.0 1.0], :born 9000000000000000000}}"]
   [:strandcaster "{:fitted :nothing}"]
   [:strandcaster "{:mana 0, :fitted :gnawthorn, :shot {:dir [0.0 0.0 1.0], :born 1, :fitted :gnawthorn, :bitten -5}}"]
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

;; --- beside other mods ----------------------------------------------------

(defn what-another-mod-holds-stays-put
  "A Broomsedge and a Foxglove leave alone what bears another mod's mark, and take what does not."
  [^GameTestHelper h]
  (let [flower (at 0 1 0) chest (at 0 1 1) patch (at 7 0 7)
        held?  (atom nil)]
    (plot! h [patch])
    (drop! h (at 5 1 3) Items/OAK_SAPLING 1)
    (put! h flower :broomsedge)
    (.setBlock h chest Blocks/CHEST)
    (drop! h (at 0 1 3) Items/COBBLESTONE 1)
    (doseq [item (.getEntitiesOfClass (.getLevel h) ItemEntity (.inflate (AABB. (.absolutePos h (at 3 1 3))) 5.0))]
      (reset! held? (pipes/hold-in-place! item)))
    (drop! h (at 0 1 4) Items/DIRT 1)
    (.runAfterDelay h 110 (fn []
                            (.assertTrue h (some? @held?) "the test should have found what it dropped")
                            (.assertTrue h (boolean (contains? (held h chest) "minecraft:dirt")) "what nobody holds should be swept up")
                            (.assertTrue h (boolean (= (not @held?) (contains? (held h chest) "minecraft:cobblestone"))) "and what is held should not")
                            (.assertTrue h (boolean (or (not @held?) (= Blocks/AIR (block-at h (.above patch))))) "nor planted")
                            (.succeed h)))))

(defn nothing-but-the-canopy-grows-in-the-allbough
  "Plains are full of grass, flowers, ore and sheep, and other mods can add as much to any biome. The Allbough's generator
  brings none of it, even told that it is plains."
  [^GameTestHelper h]
  (let [level  (.getLevel h)
        plains (.getOrThrow (.lookupOrThrow (.registryAccess level) Registries/BIOME) Biomes/PLAINS)
        canopy (CanopyGenerator. (FixedBiomeSource. plains))
        ;; Far from every other test.
        middle (.offset (.absolutePos h (at 0 0 0)) 3000 0 3000)
        chunk  (.getChunkAt level middle)
        corner (.getPos chunk)
        spots  (vec (for [x (range 16) z (range 16) y (range (.getMinY level) (+ (.getMinY level) 40))]
                      (BlockPos. (+ (.getMinBlockX corner) (int x)) (int y) (+ (.getMinBlockZ corner) (int z)))))
        stone? (fn [pos] (= Blocks/STONE (.getBlock (.getBlockState chunk pos))))]
    (doseq [x [-16 0 16] z [-16 0 16]] (.getChunkAt level (.offset middle (int x) 0 (int z))))
    ;; What is added to a chunk depends on the biomes in it, not only on those the generator knows. Ore needs stone.
    (.fillBiomes chunk (reify BiomeResolver (getBiome [_ _ _ _] plains)))
    (doseq [pos spots] (.setBlockState chunk pos (.defaultBlockState Blocks/STONE) 0))
    (.applyBiomeDecoration canopy level chunk (.structureManager level))
    (.assertTrue h (every? stone? spots) "the stone should still be only stone")
    (doseq [category [MobCategory/CREATURE MobCategory/MONSTER]]
      (.assertTrue h (.isEmpty (.getMobsAt canopy level (.structureManager level) category middle)) "and nothing should spawn"))
    (.succeed h)))

(defn other-mods-know-our-materials
  "By the tags that all mods share."
  [^GameTestHelper h]
  (doseq [[item tags] {"dewsteel_ingot" ["ingots" "ingots/dewsteel"] "dewpearl" ["gems" "gems/dewpearl"]}
          tag tags]
    (.assertTrue h (.is (ItemStack. ^Item (@registry/items item))
                        (TagKey/create Registries/ITEM (Identifier/fromNamespaceAndPath "c" tag)))
                 (str item " should be in c:" tag)))
  (.succeed h))
