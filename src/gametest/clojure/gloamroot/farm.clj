(ns gloamroot.farm
  "The best-known Endoflame farm from Botania's old guides, block by block, for the tests and the photos."
  (:require [gloamroot.registry :as registry])
  (:import (net.minecraft.world.level.block Block Blocks)
           (net.minecraft.world.level.block.state BlockState)))

(set! *warn-on-reflection* true)

(def plate  [3 1 3])
(def crate  [3 2 3])
(def hopper [3 3 3])
(def chest  [3 4 3])
(def caster [5 1 3])
(def pool   [7 1 3])
(def flowers [[2 1 2] [3 1 2] [4 1 2] [2 1 4] [3 1 4] [4 1 4]])

(def blocks
  "In the order to place them. Redstone climbs three steps from the plate to the hopper: the glass lets it pass."
  (concat [[[1 1 3] :stone] [[2 2 3] :glass] [crate :hollow_crate] [hopper :hopper] [chest :chest]
           [[2 1 3] :dust] [[1 2 3] :dust] [[2 3 3] :dust] [plate :plate]
           [pool :stillpool] [caster :strandcaster]]
          (map vector flowers (repeat :emberbell))))

(def ^:private vanilla
  {:stone  Blocks/STONE
   :glass  Blocks/GLASS
   :hopper Blocks/HOPPER
   :chest  Blocks/CHEST
   :dust   Blocks/REDSTONE_WIRE
   :plate  Blocks/OAK_PRESSURE_PLATE})

(defn state ^BlockState [block]
  (let [^Block found (or (vanilla block) (@registry/blocks block) (@registry/plain (name block)))]
    (.defaultBlockState found)))
