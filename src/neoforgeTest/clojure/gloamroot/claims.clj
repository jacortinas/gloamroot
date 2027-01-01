(ns gloamroot.claims
  "What another mod that guards land does, for the tests. This is NeoForge's; Fabric has its own, with the same functions."
  (:import (java.util.function Consumer)
           (net.minecraft.world.entity Entity)
           (net.neoforged.neoforge.common NeoForge)
           (net.neoforged.neoforge.event.level BlockEvent$EntityPlaceEvent)
           (net.neoforged.neoforge.event.level.block BreakBlockEvent)))

(set! *warn-on-reflection* true)

(defonce ^:private owners (atom {}))

(defn- stranger? [^Entity who pos] (when who (let [id (.getUUID who)] (not= id (get @owners pos id)))))

(defonce ^:private guard
  (do (.addListener NeoForge/EVENT_BUS BreakBlockEvent
                    (reify Consumer (accept [_ e] (let [^BreakBlockEvent e e] (when (stranger? (.getPlayer e) (.getPos e)) (.setCanceled e true))))))
      (.addListener NeoForge/EVENT_BUS BlockEvent$EntityPlaceEvent
                    (reify Consumer (accept [_ e] (let [^BlockEvent$EntityPlaceEvent e e] (when (stranger? (.getEntity e) (.getPos e)) (.setCanceled e true))))))))

(defn claim! "From now on only the player with that id may change a block." [pos id] (swap! owners assoc pos id))
