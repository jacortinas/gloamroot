(ns gloamroot.client.speck
  "A pinprick of the Allbough's sky too small to be round, which plants keep out of sight. Render thread only."
  (:require [gloamroot.client.pen :refer [full-bright plus quad submit! times turning]]
            [gloamroot.registry :as registry])
  (:import (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ^:private texture (delay (registry/id "textures/effect/speck.png")))
(def ^:private pixels "How many it is wide." 6)

(defn age-of "Ticks since then, or nil if that is no time at all." [^LivingRenderState state then]
  (when then
    (let [age (- (.time state) (double then))]
      (when (< -1.0 age 60.0) (max 0.0 age)))))

(defn draw
  "It faces the camera, and what stands before it hides what it would. `lights` lie on it as [across, up, colour], in its
  own pixels from the middle. Asleep it is only a shadow, with no light of its own."
  [^LivingRenderState state poses queue ^CameraRenderState camera {:keys [at size awake?]} lights]
  (let [right (turning camera 1 0 0)
        up    (turning camera 0 1 0)
        toward (turning camera 0 0 1)
        pixel (/ (double size) (long pixels))
        half  (/ (double size) 2.0)
        ;; Two pictures of it awake, and under them one asleep.
        [u v] (if awake? [(* 0.5 (mod (quot (long (.time state)) 6) 2)) 0.0] [0.0 0.5])
        part  (/ (double pixels) 16.0)
        white [0.9 0.9 0.95 0.95]
        light (if awake? full-bright (.lightCoords state))
        pane  (fn [out pose x0 y0 x1 y1 near uv color]
                (let [spot (fn [x y] (plus at (times right x) (times up y) (times toward near)))]
                  (quad out pose [(spot x0 y0) (spot x1 y0) (spot x1 y1) (spot x0 y1)] uv [0 1 0] color light)))]
    (submit! queue poses (RenderTypes/entityCutoutCull @texture) [pose out]
             (pane out pose (- half) (- half) half half 0.0 [u v (+ (double u) part) (+ (double v) part)] 0xFFFFFFFF)
             (doseq [[i [x y color]] (map-indexed vector lights)
                     :let [snap (fn [n] (* pixel (double (max -2 (min 1 (Math/floor (double n)))))))
                           [x y] [(snap x) (snap y)]]]
               (pane out pose x y (+ (double x) pixel) (+ (double y) pixel) (+ 0.002 (* 0.0002 (long i))) white color)))))
