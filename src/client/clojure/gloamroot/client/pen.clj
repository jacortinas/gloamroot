(ns gloamroot.client.pen
  "What everything drawn by hand is drawn with. Render thread only."
  (:require [gloamroot.registry :as registry])
  (:import (com.mojang.blaze3d.vertex PoseStack PoseStack$Pose VertexConsumer)
           (net.minecraft.client.renderer SubmitNodeCollector SubmitNodeCollector$CustomGeometryRenderer)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (net.minecraft.client.renderer.texture OverlayTexture)
           (org.joml Vector3f)))

(set! *warn-on-reflection* true)

(def full-bright (int 0xF000F0))

(defmacro submit!
  "Draws geometry with the pose as it is now."
  [queue poses type [pose out] & body]
  `(.submitCustomGeometry ~(with-meta queue {:tag `SubmitNodeCollector}) ~poses ~type
                          (reify SubmitNodeCollector$CustomGeometryRenderer
                            (render [_# ~pose ~out] ~@body))))

(defn- vertex [^VertexConsumer out ^PoseStack$Pose pose [x y z] [u v] [nx ny nz] color light]
  (-> out
      (.addVertex pose (float x) (float y) (float z))
      (.setColor (unchecked-int color))
      (.setUv (float u) (float v))
      (.setOverlay OverlayTexture/NO_OVERLAY)
      (.setLight (int light))
      (.setNormal pose (float nx) (float ny) (float nz))))

(defn face
  "Four corners, anticlockwise as seen from the front, each with its own place in the picture. `light` may be four as well."
  [out pose corners places normal color light]
  (run! (fn [[at uv light]] (vertex out pose at uv normal color light))
        (map vector corners places (if (vector? light) light (repeat light)))))

(defn quad
  "Corners run anticlockwise from the bottom left, seen from the front."
  [out pose corners [u0 v0 u1 v1] normal color light]
  (face out pose corners [[u0 v1] [u1 v1] [u1 v0] [u0 v0]] normal color light))

(defn dim [color amount]
  (bit-or (bit-shift-left (long (* 255 (double amount))) 24) (long color)))

(defn ease "From 0 to 1, slowly at both ends." ^double [t]
  (let [t (min 1.0 (max 0.0 (double t)))] (* t t (- 3.0 (* 2.0 t)))))

(defn turning "An arrow as the camera holds it." [^CameraRenderState camera x y z]
  (let [v (.transform (.-orientation camera) (Vector3f. (float x) (float y) (float z)))]
    [(double (.x v)) (double (.y v)) (double (.z v))]))

(def ^:private burst-texture (delay (registry/id "textures/effect/burst.png")))

(defn mote
  "A disc of light that always faces the camera. `eyes` glows and, unlike the additive energySwirl,
  does not write depth, which would cut squares out of the motes behind it."
  [^PoseStack poses queue ^CameraRenderState camera [x y z] size color]
  (let [s (double size)]
    (.pushPose poses)
    (.translate poses (double x) (double y) (double z))
    (.rotate poses (.-orientation camera))
    (submit! queue poses (RenderTypes/eyes @burst-texture) [pose out]
             (quad out pose [[(- s) (- s) 0] [s (- s) 0] [s s 0] [(- s) s 0]] [0.0 0.0 1.0 1.0] [0 1 0] color full-bright))
    (.popPose poses)))

;; --- arrows, as [x y z] ---------------------------------------------------

(defn plus "Arrows end to end." [& vs] (apply mapv + vs))
(defn times [v n] (mapv #(* (double n) (double %)) v))
(defn dot ^double [a b] (reduce + (map * a b)))
(defn cross [[a b c] [x y z]] [(- (* b z) (* c y)) (- (* c x) (* a z)) (- (* a y) (* b x))])

(defn long-as "The same direction, that long." [v size]
  (let [now (Math/sqrt (dot v v))]
    (if (< now 1.0e-6) [0.0 0.0 0.0] (times v (/ (double size) now)))))

(defn turned "An arrow turned about an axis one block long, by so many radians." [v axis angle]
  (let [angle (double angle)]
    (plus (times v (Math/cos angle))
          (times (cross axis v) (Math/sin angle))
          (times axis (* (dot axis v) (- 1.0 (Math/cos angle)))))))

(defn both-sides
  "A face and its back, which lies in the shade, each as [corners uv normal colour]."
  ([corners uv normal color] (both-sides corners uv normal color 0xFF737373))
  ([[a b c d :as corners] [u0 v0 u1 v1 :as uv] normal color shade]
   [[corners uv normal color]
    [[b a d c] [u1 v0 u0 v1] (times normal -1.0) shade]]))
