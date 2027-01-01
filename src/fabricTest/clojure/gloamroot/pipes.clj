(ns gloamroot.pipes
  "What another mod's pipe does, for the tests. This is Fabric's; NeoForge has its own, with the same functions."
  (:import (net.fabricmc.fabric.api.transfer.v1.item ItemStorage ItemVariant)
           (net.fabricmc.fabric.api.transfer.v1.storage Storage)
           (net.fabricmc.fabric.api.transfer.v1.transaction Transaction)
           (net.minecraft.core BlockPos Direction)
           (net.minecraft.world.item Item)
           (net.minecraft.world.level Level)))

(set! *warn-on-reflection* true)

(defn- move! [^Level level ^BlockPos pos side f]
  (when-let [^Storage slots (.find ItemStorage/SIDED level pos side)]
    (with-open [try (Transaction/openOuter)]
      (let [moved (f slots try)]
        (.commit try)
        moved))))

(defn push! "Puts up to n of an item into a block from one side. Returns how many went in, or nil if it has no slots."
  [level pos ^Direction side ^Item item n]
  (move! level pos side (fn [^Storage slots try] (.insert slots (ItemVariant/of item) (long n) ^Transaction try))))

(defn pull! "Takes up to n of an item out of a block from one side. Returns how many came out, or nil if it has no slots."
  [level pos ^Direction side ^Item item n]
  (move! level pos side (fn [^Storage slots try] (.extract slots (ItemVariant/of item) (long n) ^Transaction try))))

(defn hold-in-place! "Marks a dropped item so that nothing should carry it off. Returns whether this loader has such a mark." [_item] false)
