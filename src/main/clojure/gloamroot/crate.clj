(ns gloamroot.crate
  "The Hollow Crate. It has no bottom, so what is put in falls out below, straight down and without a push."
  (:require [gloamroot.world :as world])
  (:import (net.minecraft.core BlockPos Direction)
           (net.minecraft.core.particles DustParticleOptions)
           (net.minecraft.util ParticleUtils RandomSource)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.item ItemStack)
           (net.minecraft.world.level Level)
           (net.minecraft.world.phys AABB Vec3)
           (gloamroot.shell HollowCrateBlockEntity)))

(set! *warn-on-reflection* true)

(def ^:private size "Of a thing that lies in the world, each way." 0.25)

(defn tick
  "Drops all it holds, unless something below is in the way. Redstone does not set it off, but marks what falls, so that
  plants leave it alone for longer. Called by the shell when it holds something."
  [^Level level ^BlockPos pos ^HollowCrateBlockEntity self]
  (let [x (+ (.getX pos) 0.5) y (- (.getY pos) (double size)) z (+ (.getZ pos) 0.5)
        half (/ (double size) 2.0)]
    (when (.noCollision level (AABB. (- x half) y (- z half) (+ x half) (+ y (double size)) (+ z half)))
      (let [item (ItemEntity. level x y z (.getTheItem self) 0.0 0.0 0.0)]
        (when (.hasNeighborSignal level pos) (.addTag item world/spared))
        (.setTheItem self ItemStack/EMPTY)
        (.setChanged self)
        (.addFreshEntity level item)))))

(defn glint "Red dust on one that marks what it drops. Called by the shell now and then, for a player nearby."
  [^Level level ^BlockPos pos ^RandomSource random]
  (when (and (.hasNeighborSignal level pos) (< (.nextDouble random) 0.2))
    (ParticleUtils/spawnParticleOnFace level pos (Direction/getRandom random) DustParticleOptions/REDSTONE Vec3/ZERO 0.55)))
