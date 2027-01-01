(ns gloamroot.registry
  "Puts the blocks, their items and the wisp into Minecraft's registries."
  (:require [gloamroot.loader :as loader]
            [gloamroot.rules :as rules]
            [gloamroot.wild :as wild])
  (:import (java.util Set)
           (java.util.function ToIntFunction)
           (net.minecraft.core Registry)
           (net.minecraft.core.component DataComponents)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.resources Identifier ResourceKey)
           (net.minecraft.world.item BlockItem Item Item$Properties)
           (net.minecraft.world.item.component BlockItemStateProperties)
           (net.minecraft.world.level.block Block)
           (net.minecraft.world.level.block.entity BlockEntityType BlockEntityType$BlockEntitySupplier)
           (net.minecraft.world.level.block.sounds BlockSoundSets)
           (net.minecraft.world.level.block.state BlockBehaviour$OffsetType BlockBehaviour$Properties BlockState)
           (net.minecraft.world.level.material PushReaction)
           (net.minecraft.world.phys.shapes Shapes VoxelShape)
           (gloamroot.shell CopperBlock Greyroot HollowCrate HollowCrateBlockEntity Infusion LivingBlock LivingBlockEntity WildFlower Wisp)))

(set! *warn-on-reflection* true)

(defn id ^Identifier [path] (Identifier/fromNamespaceAndPath "gloamroot" path))

(defn- glowing ^BlockBehaviour$Properties [^BlockBehaviour$Properties props level]
  (.lightLevel props (reify ToIntFunction (applyAsInt [_ _] (int level)))))

(defn- plant [props]
  {:rooted true
   :shape  (Block/box 4.0 0.0 4.0 12.0 13.0 12.0)
   :props  (-> ^BlockBehaviour$Properties props
               .noCollision
               .instabreak
               (.sound BlockSoundSets/GRASS)
               (.pushReaction PushReaction/POPPED)
               (glowing 4))})

(defn- basin [props]
  {:rooted false
   ;; Hollow, so that things can be dropped into it.
   :shape  (Shapes/or (Block/box 0.0 0.0 0.0 16.0 2.0 16.0)
                      ^"[Lnet.minecraft.world.phys.shapes.VoxelShape;"
                      (into-array VoxelShape [(Block/box 0.0 0.0 0.0 16.0 8.0 2.0) (Block/box 0.0 0.0 14.0 16.0 8.0 16.0)
                                              (Block/box 0.0 0.0 0.0 2.0 8.0 16.0) (Block/box 14.0 0.0 0.0 16.0 8.0 16.0)]))
   :props  (-> ^BlockBehaviour$Properties props
               .noOcclusion
               (.strength 1.5 6.0)
               (.sound BlockSoundSets/MOSS)
               (glowing 7))})

(defn- strands [props]
  {:rooted false
   ;; It hangs in the middle of its block and may point any way.
   :shape  (Block/box 3.0 3.0 3.0 13.0 13.0 13.0)
   :props  (-> ^BlockBehaviour$Properties props
               .noOcclusion
               (.strength 1.0 2.0)
               (.sound BlockSoundSets/WOOD)
               (glowing 5))})

(def ^:private body {:pool basin :spreader strands :generator plant :consumer plant :gatherer plant :planter plant :splitter plant})

(defn- as-new
  "Says on the item that it is bright, as a hive says it has no honey, so that one picked up again stacks with a new one."
  ^Item$Properties [^Item$Properties props]
  (.component props DataComponents/BLOCK_STATE
              (BlockItemStateProperties. {"green" "0" "waxed" "false"})))

(defn- register-block! ^Block [kind]
  (let [path  (name kind)
        bkey  (ResourceKey/create Registries/BLOCK (id path))
        ikey  (ResourceKey/create Registries/ITEM (id path))
        ages  (get-in rules/kinds [kind :ages])
        pool? (= :pool (rules/role kind))
        {:keys [rooted shape ^BlockBehaviour$Properties props]} ((body (rules/role kind))
                                                                 (.setId (BlockBehaviour$Properties/of) bkey))
        block (if ages
                (CopperBlock. (-> props .randomTicks (.sound BlockSoundSets/COPPER)) ages ^VoxelShape shape pool?)
                (LivingBlock. props kind ^VoxelShape shape (boolean rooted) pool?))]
    (Registry/register BuiltInRegistries/BLOCK bkey block)
    (Registry/register BuiltInRegistries/ITEM ikey
                       (BlockItem. block (cond-> (-> (Item$Properties.) .useBlockDescriptionPrefix (.setId ikey))
                                           ages as-new)))
    block))

(defonce blocks (atom {}))
(defonce ^{:doc "path -> item, for everything that is not one of the living blocks"} items (atom {}))

(defn- register-item! [path ^Item$Properties props make]
  (let [ikey (ResourceKey/create Registries/ITEM (id path))]
    (swap! items assoc path (Registry/register BuiltInRegistries/ITEM ikey (make (.setId props ikey))))))

(defonce ^{:doc "path -> block, for blocks that only sit there"} plain (atom {}))

(defn- register-plain!
  ([path props] (register-plain! path props #(Block. ^BlockBehaviour$Properties %)))
  ([path props make]
   (let [bkey   (ResourceKey/create Registries/BLOCK (id path))
         ^Block block (make (props (.setId (BlockBehaviour$Properties/of) bkey)))]
     (swap! plain assoc path (Registry/register BuiltInRegistries/BLOCK bkey block))
     (register-item! path (.useBlockDescriptionPrefix (Item$Properties.)) #(BlockItem. block ^Item$Properties %)))))

(defn- register-flower! [path {:keys [stew seconds] :as flower}]
  (register-plain! path
                   #(-> ^BlockBehaviour$Properties %
                        .noCollision
                        .instabreak
                        .randomTicks
                        (.sound BlockSoundSets/GRASS)
                        (.offsetType BlockBehaviour$OffsetType/XZ)
                        (.pushReaction PushReaction/POPPED))
                   #(WildFlower. stew (float seconds) (wild/soil flower) %)))

(defn- register-greyroot!
  "The block and the item share a name but do not know each other: the item cannot be planted."
  []
  (let [bkey (ResourceKey/create Registries/BLOCK (id "greyroot"))]
    (Registry/register BuiltInRegistries/BLOCK bkey
                       (Greyroot. (-> (BlockBehaviour$Properties/of) (.setId bkey) .noCollision .randomTicks (.strength 0.4)
                                      (.sound BlockSoundSets/ROOTS) (.pushReaction PushReaction/POPPED))))
    (register-item! "greyroot" (Item$Properties.) #(Item. ^Item$Properties %))))

(defn- greenleaf ^BlockBehaviour$Properties [^BlockBehaviour$Properties props]
  (-> props (.strength 0.6) (.sound BlockSoundSets/MOSS)))

(defn- register-things! []
  (doseq [[path flower] wild/flowers] (register-flower! path flower))
  (register-greyroot!)
  (register-item! "dowsing_twig" (.stacksTo (Item$Properties.) 1) #(Item. ^Item$Properties %))
  (register-item! "dewsteel_ingot" (Item$Properties.) #(Item. ^Item$Properties %))
  (register-item! "gnawthorn" (Item$Properties.) #(Item. ^Item$Properties %))
  (register-item! "dewpearl" (.stacksTo (Item$Properties.) 16) #(Item. ^Item$Properties %))
  (register-plain! "changestone" #(-> ^BlockBehaviour$Properties % (.strength 1.5 6.0) (.sound BlockSoundSets/STONE) (glowing 6)))
  ;; Its bottom is a hole, so what lies under it is still seen.
  (register-plain! "hollow_crate" #(-> ^BlockBehaviour$Properties % .noOcclusion (.strength 2.0 3.0) (.sound BlockSoundSets/WOOD))
                   #(HollowCrate. %))
  (register-plain! "greenleaf" greenleaf)
  (register-plain! "pale_greenleaf" greenleaf)
  (register-plain! "greenleaf_vein" #(glowing (greenleaf %) 9)))

(defn register! []
  (doseq [[kind {:keys [age]}] rules/kinds
          ;; Copper that has greened is the same block.
          :when (or (nil? age) (zero? (long age)))]
    (swap! blocks assoc kind (register-block! kind)))
  (register-things!)
  ;; What they were called until 2026 ended. Worlds from then still say so.
  (doseq [[old new] {"sporecaster" "strandcaster", "copper_sporecaster" "copper_strandcaster"}
          registry  [BuiltInRegistries/BLOCK BuiltInRegistries/ITEM]]
    (loader/also-known-as! registry (id old) (id new)))
  (set! LivingBlockEntity/type
        (BlockEntityType. (reify BlockEntityType$BlockEntitySupplier
                            (create [_ pos state]
                              (.newBlockEntity ^LivingBlock (.getBlock ^BlockState state) pos state)))
                          ;; NeoForge has another constructor like this one.
                          ^Set (set (vals @blocks))))
  (Registry/register BuiltInRegistries/BLOCK_ENTITY_TYPE (id "living") LivingBlockEntity/type)
  (set! HollowCrateBlockEntity/type
        (BlockEntityType. (reify BlockEntityType$BlockEntitySupplier (create [_ pos state] (HollowCrateBlockEntity. pos state)))
                          ^Set (set [(@plain "hollow_crate")])))
  (Registry/register BuiltInRegistries/BLOCK_ENTITY_TYPE (id "hollow_crate") HollowCrateBlockEntity/type)
  (Registry/register BuiltInRegistries/RECIPE_TYPE (id "infusion") Infusion/TYPE)
  (Registry/register BuiltInRegistries/RECIPE_SERIALIZER (id "infusion") Infusion/SERIALIZER)
  (Registry/register BuiltInRegistries/PARTICLE_TYPE (id "wisp") Wisp/TYPE)
  (loader/tell-of-recipes! Infusion/TYPE Infusion/SERIALIZER)
  (loader/open-to-pipes! (cons (@plain "hollow_crate") (for [[kind block] @blocks :when (= :pool (rules/role kind))] block)))
  (loader/add-to-natural-blocks!
   (concat (map @items (concat (keys wild/flowers) ["greyroot"]))
           (vals @blocks)
           (map @items ["gnawthorn" "hollow_crate" "changestone" "dewsteel_ingot" "dewpearl" "dowsing_twig" "greenleaf" "pale_greenleaf" "greenleaf_vein"]))))
