(ns gloamroot.claims
  "What another mod that guards land does, for the tests. This is Fabric's; NeoForge has its own, with the same functions."
  (:import (net.fabricmc.fabric.api.event.player PlayerBlockBreakEvents PlayerBlockBreakEvents$Before)
           (net.minecraft.world.entity.player Player)))

(set! *warn-on-reflection* true)

(defonce ^:private owners (atom {}))

(defonce ^:private guard
  (.register PlayerBlockBreakEvents/BEFORE
             (reify PlayerBlockBreakEvents$Before
               (beforeBlockBreak [_ _ player pos _ _]
                 (let [id (.getUUID ^Player player)] (= id (get @owners pos id)))))))

(defn claim! "From now on only the player with that id may change a block." [pos id] (swap! owners assoc pos id))
