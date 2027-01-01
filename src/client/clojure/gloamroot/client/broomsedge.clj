(ns gloamroot.client.broomsedge
  "Draws what a Broomsedge has just swept up as it flies in, and the pinprick among the bristles that swallows it.

  It is all for show. The things are in their container already."
  (:require [gloamroot.client.pen :refer [dim ease mote plus times turning]]
            [gloamroot.client.speck :as speck]
            [gloamroot.rules :as rules]
            [gloamroot.world :as world])
  (:import (com.mojang.blaze3d.vertex PoseStack)
           (net.minecraft.client.renderer SubmitNodeCollector)
           (net.minecraft.client.renderer.item ItemStackRenderState)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (net.minecraft.client.renderer.texture OverlayTexture)
           (org.joml Quaternionf)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ^:private mouth "Where it opens, between the tips of the bristles." [0.5 0.82 0.5])

(defn- lasts "How many ticks a thing flies. What comes from further off comes faster, but still a little later."
  ^double [from]
  (let [way (mapv - mouth from)]
    (+ 6.0 (* 0.6 (Math/sqrt (reduce + (map * way way)))))))

(defn shown
  "The items to draw, in the order of :things. None, once the last of them is in."
  [data time]
  (let [{:keys [born things]} (:swept data)]
    ;; The client's clock may run a few ticks behind. The things lie where they were until it has caught up.
    (when (and born (<= -10.0 (- (double time) (double born)) 20.0))
      (mapv (fn [[item]] (world/stack-named item)) things))))

(defn- draw-thing
  "One thing on its way: it lifts off, speeds up and dwindles as it nears the dark."
  [^LivingRenderState state ^PoseStack poses queue ^ItemStackRenderState item from age]
  (let [t    (/ (double age) (lasts from))
        in   (* t t)
        at   (plus (times from (- 1.0 in)) (times mouth in) [0.0 (* 0.35 (Math/sin (* Math/PI t))) 0.0])
        size (- 1.0 (* 0.85 (ease (/ (- t 0.35) 0.65))))]
    (when (and (< t 1.0) (not (.isEmpty item)))
      (.pushPose poses)
      (.translate poses (double (at 0)) (double (at 1)) (double (at 2)))
      (.rotate poses (.rotationY (Quaternionf.) (float (* 0.25 (double age)))))
      (.scale poses (float size) (float size) (float size))
      (.submit item poses ^SubmitNodeCollector queue (.lightCoords state) OverlayTexture/NO_OVERLAY 0)
      (.popPose poses))))

(defn- draw-spark "A mote that goes on from the dark to the container a thing went in." [poses queue camera to age]
  (let [t (/ (double age) 5.0)]
    (when (<= 0.0 t 1.0)
      (mote poses queue camera (plus (times mouth (- 1.0 t)) (times (plus [0.5 0.6 0.5] (times to 0.52)) t)) 0.09
            (dim (get-in rules/kinds [:broomsedge :color]) (- 1.0 (* t t)))))))

(defn draw [^LivingRenderState state poses queue ^CameraRenderState camera]
  (let [{:keys [born things]} (:swept (.data state))]
    (when (and born (< -10.0 (- (.time state) (double born)) 30.0))
      (let [age   (max 0.0 (- (.time state) (double born)))
            times-in (map (comp lasts second) things)
            ;; Open from just before the first is there until just after the last.
            opens (- (double (reduce min times-in)) 4.0)
            shuts (+ (double (reduce max times-in)) 3.0)
            open  (min (ease (/ (- age opens) 3.0)) (- 1.0 (ease (/ (- age shuts) 4.0))))]
        (doseq [[item [_ from]] (map vector (.swept state) things)]
          (draw-thing state poses queue item from age))
        (doseq [[_ from to] things]
          (draw-spark poses queue camera to (- age (lasts from))))
        (when (> open 0.05)
          (speck/draw state poses queue camera {:at mouth :size (* 0.24 open) :awake? true} nil)
          (mote poses queue camera (plus mouth (times (turning camera 0 0 1) -0.08)) (* 0.24 open)
                (dim (get-in rules/kinds [:strandcaster :color]) (* 0.3 open))))))))
