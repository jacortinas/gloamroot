(ns wildbloom.twig
  "The Dowsing Twig. Touch a Sporecaster, then touch what it should aim at."
  (:require [wildbloom.world :as world])
  (:import (net.fabricmc.fabric.api.event.player UseBlockCallback)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.world InteractionResult)
           (net.minecraft.world.entity.player Player)
           (net.minecraft.world.item Item)
           (net.minecraft.world.phys BlockHitResult Vec3)))

(set! *warn-on-reflection* true)

(defonce ^{:doc "player UUID -> the caster they touched last, as [dimension pos]"} chosen (atom {}))

(defn- point
  "Where to aim to hit what was touched: into a pool, at the middle of another caster, or at the very spot."
  [level pos ^BlockHitResult hit]
  (let [[x y z] pos]
    (case (some-> (world/living-at level pos) .kind)
      :stillpool   [(+ x 0.5) (+ y 0.3) (+ z 0.5)]
      :sporecaster (world/middle pos)
      (let [^Vec3 v (.getLocation hit)] [(.x v) (.y v) (.z v)]))))

(defn- caster? [level pos] (= :sporecaster (some-> (world/living-at level pos) .kind)))

(defn touch!
  "Server side. Returns :chosen, :released, :aimed, :missed or nil if there was nothing to do."
  [^ServerLevel level ^Player player ^BlockHitResult hit]
  (let [id             (.getUUID player)
        here           (.dimension level)
        pos            (world/pos-> (.getBlockPos hit))
        [there caster] (@chosen id)
        caster         (when (and (= here there) (caster? level caster)) caster)]
    (cond
      (and caster (= caster pos)) (do (swap! chosen dissoc id) :released)
      caster                      (do (swap! chosen dissoc id)
                                      (if (world/aim-at! level caster (point level pos hit)) :aimed :missed))
      (caster? level pos)         (do (swap! chosen assoc id [here pos])
                                      (world/greet level pos [(.getX player) (+ (.getY player) 1.0) (.getZ player)])
                                      :chosen))))

(defn register! [^Item twig]
  (.register UseBlockCallback/EVENT
             (reify UseBlockCallback
               (interact [_ player level hand hit]
                 (if (or (.isSpectator player) (not (.is (.getItemInHand player hand) twig)))
                   InteractionResult/PASS
                   (do (when (instance? ServerLevel level) (touch! level player hit))
                       InteractionResult/SUCCESS))))))
