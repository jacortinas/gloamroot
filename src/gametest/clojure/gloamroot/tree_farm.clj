(ns gloamroot.tree-farm
  "An automatic tree farm from Botania's old guides, block by block, for the tests and the photos: one from 2014 that needs
  no redstone. Trees grow in the middle row. The casters in two towers pass the same mana to and fro through them, and round again."
  (:require [gloamroot.registry :as registry]
            [gloamroot.world :as world])
  (:import (net.minecraft.core BlockPos Direction)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.world.entity.decoration ItemFrame)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.level.block Block Blocks)))

(set! *warn-on-reflection* true)

(def row (range 7))
(def levels (range 1 8))
(def pool   [3 1 6])
(def feeder [2 1 6])
(def broom  [3 1 7])
(def logs   [2 1 7])
(def apples [4 1 7])
(def foxgloves (for [z [0 4] x [1 5]] [x 1 z]))
(def rainbells (for [z [0 4] x [0 2 3 4 6]] [x 1 z]))
(def trees (for [x row] [x 1 2]))

(defn- left [y] [-3 y 2])
(defn- right [y] [9 y 2])

(def lap
  "The casters in the order the mana goes: across, up, and back across. The last one sends it down to the first again."
  (vec (mapcat (fn [y] (if (odd? y) [(left y) (right y)] [(right y) (left y)])) levels)))

(def biters "Those that shoot across." (take-nth 2 lap))

(def blocks
  "In the order to place them."
  (concat (for [x (range -6 13) z (range -2 10)] [[x 0 z] :sandstone])
          (for [z [0 2 4] x row] [[x 0 z] :dirt])
          ;; A Foxglove plants on what lies under its soil.
          (for [[x _ z] foxgloves] [[x -1 z] :dirt])
          (for [x [-4 10] y levels] [[x y 2] :sandstone])
          (for [x (range -4 11)] [[x 8 2] :glowstone])
          [[pool :stillpool] [(update broom 1 dec) :dirt] [broom :broomsedge] [logs :chest] [apples :chest]]
          (map vector (cons feeder lap) (repeat :strandcaster))
          (map vector foxgloves (repeat :foxglove))
          (map vector rainbells (repeat :rainbell))))

(def thrown-in "How many saplings it starts with." 20)

(def ^:private vanilla {:sandstone Blocks/SANDSTONE, :dirt Blocks/DIRT, :glowstone Blocks/GLOWSTONE, :chest Blocks/CHEST})

(defn- block ^Block [kind] (or (vanilla kind) (@registry/blocks kind)))

(defn- frame! [^ServerLevel level [x y z] ^Item shows]
  (let [frame (ItemFrame. level (BlockPos. (int x) (int y) (int (inc (long z)))) Direction/SOUTH)]
    (.setItem frame (ItemStack. shows))
    (.addFreshEntity level frame)))

(defn build!
  "Puts all of it at a place, with the pool full of mana and some saplings thrown in."
  [^ServerLevel level origin]
  (let [there #(mapv + origin %)]
    (doseq [[pos kind] blocks] (.setBlockAndUpdate level (world/->pos (there pos)) (.defaultBlockState (block kind))))
    (doseq [[from to] (cons [feeder (first lap)] (map vector lap (concat (rest lap) lap)))]
      (world/aim-at! level (there from) (world/middle (there to))))
    (doseq [pos biters] (world/fit! level (there pos) :gnawthorn))
    (let [self (world/living-at level (there pool))] (.remember self (assoc (.data self) :mana 1000000) true))
    (frame! level (there logs) Items/OAK_LOG)
    (frame! level (there apples) Items/APPLE)
    (dotimes [i thrown-in]
      (let [[x y z] (world/middle (there [(mod (* 3 i) 7) 1 3]))]
        (.addFreshEntity level (ItemEntity. level x y z (ItemStack. Items/OAK_SAPLING) 0.0 0.0 0.0))))))
