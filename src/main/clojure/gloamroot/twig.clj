(ns gloamroot.twig
  "What hands do to the garden's blocks. The Dowsing Twig: touch a Strandcaster, then touch what it should aim at. Touch a
  Forkthorn to turn it, or sneak and touch a Broomsedge to change how it reads item frames, or a Foxglove to change how
  closely it looks at the ground. Shears and bone meal set how big a Broomsedge is. A Strandcaster can be given something to wear."
  (:require [gloamroot.loader :as loader]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.world :as world])
  (:import (net.minecraft.network.chat Component)
           (net.minecraft.server.level ServerLevel ServerPlayer)
           (net.minecraft.util Prediction)
           (net.minecraft.world InteractionHand)
           (net.minecraft.world.entity.player Player)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.phys BlockHitResult Vec3)))

(set! *warn-on-reflection* true)

(defonce ^{:doc "player UUID -> the caster they touched last, as [dimension pos]"} chosen (atom {}))

(defn- point
  "Where to aim to hit what was touched: into a pool, at the middle of anything else that takes mana, or at the very spot."
  [level pos ^BlockHitResult hit]
  (let [[x y z] pos]
    (case (world/role-at level pos)
      :pool     [(+ x 0.5) (+ y 0.3) (+ z 0.5)]
      (:spreader :splitter :consumer :gatherer :planter) (world/middle pos)
      (let [^Vec3 v (.getLocation hit)] [(.x v) (.y v) (.z v)]))))

(defn- caster? [level pos] (= :spreader (world/role-at level pos)))

(defn- tell! [player key]
  (when (instance? ServerPlayer player) (.sendOverlayMessage ^ServerPlayer player (Component/translatable key))))

(defn touch!
  "Server side. Returns :chosen, :released, :aimed, :missed, :turned, :read, :minded, or nil if there was nothing to do or it is
  somebody else's."
  [^ServerLevel level ^Player player ^BlockHitResult hit]
  (let [id             (.getUUID player)
        here           (.dimension level)
        pos            (world/pos-> (.getBlockPos hit))
        [there caster] (@chosen id)
        caster         (when (and (= here there) (caster? level caster)) caster)]
    (cond
      (and caster (= caster pos)) (do (swap! chosen dissoc id) :released)
      caster                      (do (swap! chosen dissoc id)
                                      (when (world/may-change? level caster player)
                                        (world/answer-for! level caster player)
                                        (if (world/aim-at! level caster (point level pos hit)) :aimed :missed)))
      (caster? level pos)         (do (swap! chosen assoc id [here pos])
                                      (world/greet level pos [(.getX player) (+ (.getY player) 1.0) (.getZ player)])
                                      :chosen)
      (not (#{:splitter :gatherer :planter} (world/role-at level pos))) nil
      (not (world/may-change? level pos player)) nil
      (= :splitter (world/role-at level pos)) (do (world/swing! level pos) :turned)
      (.isSecondaryUseActive player)
      (case (world/role-at level pos)
        :gatherer (do (tell! player (str "message.gloamroot.frames." (name (or (world/next-mode! level pos) :only)))) :read)
        :planter  (do (tell! player (if (world/exact! level pos) "message.gloamroot.ground.exact" "message.gloamroot.ground.kind")) :minded)
        nil))))

(defn- prune
  "Shears and bone meal on a Broomsedge. Returns true if that was all the click did."
  [^Player player level ^InteractionHand hand pos]
  (let [stack    (.getItemInHand player hand)
        snipped? (cond (.is stack Items/SHEARS) true, (.is stack Items/BONE_MEAL) false)]
    (when (and (some? snipped?) (= :gatherer (world/role-at level pos)))
      (when (and (instance? ServerLevel level) (world/may-change? level pos player) (world/prune! level pos snipped?))
        (if snipped? (.hurtAndBreak stack 1 player hand) (.consume stack 1 player)))
      true)))

(defn- fitting-of "What a caster could wear of this, by name, or nil." [^ItemStack stack]
  (some (fn [fitted] (when (.is stack ^Item (@registry/items (name fitted))) fitted)) (keys rules/fittings)))

(defn- hand-back! [^Player player ^ItemStack stack]
  (let [pack (.getInventory player)]
    (when-not (or (.isEmpty stack) (and (.hasInfiniteMaterials player) (.contains pack stack)))
      (.placeItemBackInInventory pack stack Prediction/SERVER_ONLY))))

(defn- fit
  "A caster takes what it can wear from a hand, and gives it back to an empty one. Returns true if that was all the click did."
  [^Player player level ^InteractionHand hand pos twig]
  (when (caster? level pos)
    (let [stack (.getItemInHand player hand)
          [worn :as change] (rules/refit (.data (world/living-at level pos)) (fitting-of stack)
                                           ;; With the twig in the other hand, the click is for that.
                                           (and (.isEmpty (.getMainHandItem player)) (not (.isHolding player ^Item twig))))]
      (when change
        (when (and (instance? ServerLevel level) (world/may-change? level pos player))
          (when worn (.consume stack 1 player))
          (world/answer-for! level pos player)
          (hand-back! player (world/fit! level pos worn)))
        true))))

(defn click!
  "What a click on a block does to a garden. Returns true if that was all it did."
  [twig ^Player player level hand hit]
  (cond
    ;; Who may not build, such as in adventure mode, may not change a garden either. Spectators are among them.
    (not (.mayBuild player)) nil
    (.is (.getItemInHand player hand) ^Item twig) (do (when (instance? ServerLevel level) (touch! level player hit)) true)
    :else (let [pos (world/pos-> (.getBlockPos ^BlockHitResult hit))]
            (or (prune player level hand pos) (fit player level hand pos twig)))))

(defn register! [twig] (loader/on-use-block! (partial click! twig)))
