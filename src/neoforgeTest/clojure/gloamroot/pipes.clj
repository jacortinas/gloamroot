(ns gloamroot.pipes
  "What another mod's pipe does, for the tests. This is NeoForge's; Fabric has its own, with the same functions."
  (:import (net.minecraft.core BlockPos Direction)
           (net.minecraft.world.item Item)
           (net.minecraft.world.level Level)
           (net.neoforged.neoforge.capabilities Capabilities$Item)
           (net.neoforged.neoforge.transfer ResourceHandler)
           (net.neoforged.neoforge.transfer.item ItemResource)
           (net.neoforged.neoforge.transfer.transaction Transaction)))

(set! *warn-on-reflection* true)

(defn- move! [^Level level ^BlockPos pos side f]
  (when-let [^ResourceHandler slots (.getCapability level Capabilities$Item/BLOCK pos side)]
    (with-open [try (Transaction/openRoot)]
      (let [moved (f slots try)]
        (.commit try)
        moved))))

(defn push! "Puts up to n of an item into a block from one side. Returns how many went in, or nil if it has no slots."
  [level pos ^Direction side ^Item item n]
  (move! level pos side (fn [^ResourceHandler slots try] (.insert slots (ItemResource/of item) (int n) ^Transaction try))))

(defn pull! "Takes up to n of an item out of a block from one side. Returns how many came out, or nil if it has no slots."
  [level pos ^Direction side ^Item item n]
  (move! level pos side (fn [^ResourceHandler slots try] (.extract slots (ItemResource/of item) (int n) ^Transaction try))))

(defn hold-in-place! "Marks a dropped item so that nothing should carry it off. Returns whether this loader has such a mark."
  [^net.minecraft.world.entity.item.ItemEntity item]
  (.putBoolean (.getPersistentData item) "PreventRemoteMovement" true)
  true)
