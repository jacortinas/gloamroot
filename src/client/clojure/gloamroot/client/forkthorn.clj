(ns gloamroot.client.forkthorn
  "Draws a Forkthorn: four thorns, nearly closed about a pinprick of the Allbough's sky. That is no more than a shadow
  between them until a burst goes in, and for a moment after.

  As with a caster, nothing here remembers anything: who fed it and when, and what it has in the air, say it all."
  (:require [gloamroot.client.pen :refer [both-sides dim dot ease face full-bright long-as mote plus submit! times turning]]
            [gloamroot.client.speck :as speck :refer [age-of]]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules])
  (:import (com.mojang.blaze3d.vertex PoseStack)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (org.joml Quaternionf)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ^:private bark-texture (delay (registry/id "textures/block/forkthorn.png")))

;; --- the thorns -----------------------------------------------------------

(defn- thorn
  "One thorn that leans to +z, as two strips from the stem to its tip. `open` is how far the four have parted, and `kick`
  how far this one is thrown back."
  [open kick]
  (let [spots [[0.0 0.19 0.03] [0.03 0.44 (+ 0.165 (* 0.04 (double open)))] [0.0 (+ 0.6 (* 0.06 (double kick))) (- 0.46 (* 0.1 (double kick)))]]
        halves [0.055 0.085 0.03]
        strip (fn [i x]
                (let [[p q] [(spots i) (spots (inc (long i)))]
                      [a b] (map #(vector % 0.0 0.0) [(halves i) (halves (inc (long i)))])
                      corners [(mapv - p a) (plus p a) (plus q b) (mapv - q b)]]
                  (both-sides corners (mapv #(/ (double %) 16.0) [x 0 (+ 4 (long x)) 14]) [0.0 1.0 0.0] 0xFFFFFFFF 0xFFC8C8C8)))]
    [(strip 0 5) (strip 1 0)]))

(defn- draw-thorn [out pose [low high] light]
  (let [draw (fn [faces light]
               (run! (fn [[corners [u0 v0 u1 v1] _ color]]
                       ;; Lit as if it faced up, as Minecraft's own plants are. They would be dark below.
                       (face out pose corners [[u0 v1] [u1 v1] [u1 v0] [u0 v0]] [0 1 0] color light))
                     faces))]
    (draw low light)
    ;; Dark at the root and bright at the tip.
    (draw high [light light full-bright full-bright])))

;; --- the pinprick ---------------------------------------------------------

(defn- last-meal "Where the last burst came from, as an arrow, and how long ago." [^LivingRenderState state]
  (when-let [[from then] (first (sort-by (comp - long val) (:fed (.data state))))]
    (when-let [age (age-of state then)]
      (let [at (.-blockPos state)]
        {:age age :from (long-as (mapv - from [(.getX at) (.getY at) (.getZ at)]) 1.0)}))))

(defn- wake
  "How far the dark has opened, 0 to 1. A burst that lands wakes it, and so does one that leaves."
  ^double [fed-age shot-age]
  (max (if fed-age (* (ease (/ (double fed-age) 2.0)) (- 1.0 (ease (/ (- (double fed-age) 7.0) 6.0)))) 0.0)
       (if shot-age (- 1.0 (ease (/ (double shot-age) 6.0))) 0.0)))

(defn- specks
  "Light on its way in, as [across, up, colour] in the pinprick's own pixels. It is gone before it gets to the middle, and
  nothing shows on its way out: one light in the dark, or two side by side, would look back at you."
  [{:keys [from age]} seen]
  (when (and age (< (double age) 5.0))
    (for [i (range 3)
          :let [[x y] (times (seen from) (* 3.0 (- 1.0 (ease (/ (- (double age) (* 0.5 (long i))) 4.0)))))]
          :when (< 1.2 (+ (* (double x) (double x)) (* (double y) (double y))))]
      [x y (if (zero? (long i)) 0xFFE6FBF8 0xFF67E3DC)])))

;; --- all of it ------------------------------------------------------------

(def ^:private swing-ticks 8.0)

(defn- swing
  "How far it still has to turn, in radians: it takes a moment to go from a plus to an X."
  [^LivingRenderState state]
  (let [{:keys [turned swung]} (.data state)
        way (if swung (min 1.0 (max 0.0 (/ (- (.time state) (double swung)) swing-ticks))) 1.0)]
    (* (if turned 1.0 -1.0) 0.25 Math/PI (- 1.0 (ease way)))))

(defn draw
  "The thorns part as mana fills it and as a burst goes through, and each jerks back as it fires."
  [^LivingRenderState state ^PoseStack poses queue ^CameraRenderState camera]
  (let [data  (.data state)
        time  (.time state)
        light (.lightCoords state)
        color (get-in rules/kinds [:strandcaster :color])
        meal  (last-meal state)
        shots (for [{:keys [dir born]} (rules/shots data)
                    :let [age (age-of state born)]
                    :when age]
                {:dir dir :age age})
        awake (wake (:age meal) (when (seq shots) (reduce min (map :age shots))))
        open  (+ awake (* 0.4 (rules/fullness (.kind state) data)) (* 0.12 (Math/sin (* 0.06 time))))
        left  (double (swing state))
        arms  (rules/arms data)
        right (turning camera 1 0 0)
        up    (turning camera 0 1 0)
        toward (turning camera 0 0 1)
        ;; It rises to meet what comes in.
        dark  [0.5 (+ 0.38 (* 0.07 awake)) 0.5]]
    (doseq [[dx _ dz :as dir] arms]
      (let [ages (keep #(when (= dir (:dir %)) (:age %)) shots)
            kick (Math/exp (* -0.35 (double (reduce min 1000.0 ages))))
            faces (thorn open kick)]
        (.pushPose poses)
        (.translate poses 0.5 0.0 0.5)
        (.rotate poses (.rotationY (Quaternionf.) (float (+ (Math/atan2 dx dz) left))))
        (submit! queue poses (RenderTypes/entityCutoutCull @bark-texture) [pose out] (draw-thorn out pose faces light))
        (.popPose poses)))
    (speck/draw state poses queue camera {:at dark :size (* 0.16 (+ 1.0 (* 0.2 awake))) :awake? (> awake 0.2)}
                (specks meal (fn [arrow] [(dot arrow right) (dot arrow up)])))
    (when (> awake 0.05) (mote poses queue camera (plus dark (times toward -0.06)) (* 0.26 awake) (dim color (* 0.4 awake))))
    (doseq [{:keys [dir age]} shots
            :when (< (double age) 4.0)]
      (mote poses queue camera (plus [0.5 0.57 0.5] (times dir 0.45)) 0.08 (dim color (- 1.0 (/ (double age) 4.0)))))))
