(ns gloamroot.client.pool
  "Draws what is in a pool: its mana, what waits to be changed, and a few faint stars further down than the pool is deep.

  Only what holds enough for Dewsteel has the stars, so a Copper Basin gets them once it is green all over. They are gold
  over a Changestone."
  (:require [gloamroot.client.pen :refer [full-bright quad submit!]]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules])
  (:import (com.mojang.blaze3d.vertex PoseStack)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.renderer SubmitNodeCollector)
           (net.minecraft.client.renderer.item ItemStackRenderState)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (net.minecraft.client.renderer.texture OverlayTexture)
           (net.minecraft.world.level.block Block)
           (org.joml Quaternionf)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ^:private mana-texture (delay (registry/id "textures/block/mana.png")))
(def ^:private deep-texture "The same, darker towards the middle." (delay (registry/id "textures/block/mana_deep.png")))
(def ^:private speck-texture "Its last corner is plain white." (delay (registry/id "textures/effect/speck.png")))

(def ^:private rim 0.125)
(def ^:private floor 0.135)
(def ^:private brim 0.44)

(defn- level-of
  "How high the mana stands, breathing very slightly. Even a drop in a big pool lies clear of the floor."
  [fullness time]
  (+ floor (max 0.02 (* (- brim floor) (double fullness))) (* 0.006 (Math/sin (* 0.08 time)))))

(defn- mana-surface
  "A flat sheet that rises with the mana."
  [out pose fullness time]
  (let [lo    rim
        hi    (- 1.0 rim)
        y     (level-of fullness time)
        drift (* 0.04 (Math/sin (* 0.02 time)))
        a     (+ 0.05 drift)
        b     (+ 0.95 drift)]
    (quad out pose [[lo y hi] [hi y hi] [hi y lo] [lo y lo]] [a a b b] [0 1 0] 0xF0FFFFFF full-bright)))

(defn- floating
  "What a hopper put in the pool, turning as it drifts round the middle."
  [^LivingRenderState state ^PoseStack poses queue ^ItemStackRenderState item y]
  (when-not (.isEmpty item)
    (let [angle (* 0.012 (.time state))]
      (.pushPose poses)
      (.translate poses (+ 0.5 (* 0.17 (Math/cos angle))) (double y) (+ 0.5 (* 0.17 (Math/sin angle))))
      (.rotate poses (.rotationY (Quaternionf.) (float (rem (* 0.03 (.time state)) (* 2.0 Math/PI)))))
      (.scale poses (float 0.8) (float 0.8) (float 0.8))
      (.submit item poses ^SubmitNodeCollector queue (.lightCoords state) OverlayTexture/NO_OVERLAY 0)
      (.popPose poses))))

;; --- the stars ------------------------------------------------------------

(def ^:private cells "How many of the mana's own pixels lie side by side." 14)
(def ^:private depth "How far down the stars seem to be, in pixels." 3.2)

(def ^:private stars
  "More than fit in the pool, as [x z when it twinkles], for they slide about as you walk round it."
  ;; One in every square of four by four, never far from its middle and never dark for long, so that wherever you stand there
  ;; are four at least: a single one would look back at you.
  (let [dice (java.util.Random. 11)]
    (vec (for [x (range -6 20 4) z (range -6 20 4)]
           [(+ (long x) (* 2.0 (.nextDouble dice))) (+ (long z) (* 2.0 (.nextDouble dice))) (* 6.28 (.nextDouble dice))]))))

(defn- blend "From one colour to another." [from to amount]
  (reduce (fn [acc shift]
            (let [part (fn [c] (double (bit-and 0xFF (bit-shift-right (long c) (long shift)))))]
              (bit-or (long acc) (bit-shift-left (long (+ (part from) (* (double amount) (- (part to) (part from))))) (long shift)))))
          0xFF000000 [16 8 0]))

(defn- changes?
  "Whether a Changestone lies under this pool."
  [^LivingRenderState state]
  (when-let [level (.-level (Minecraft/getInstance))]
    (.is (.getBlockState level (.below (.-blockPos state))) ^Block (@registry/plain "changestone"))))

(defn- draw-stars [^LivingRenderState state poses queue ^CameraRenderState camera y]
  (let [at    (.-blockPos state)
        eye   (.-pos camera)
        time  (double (.time state))
        drop  (max 0.5 (Math/abs (- (.-y eye) (.getY at) (double y))))
        ;; What lies deeper seems to follow you.
        slide (fn [way] (max -5.0 (min 5.0 (* (double depth) (/ (double way) drop)))))
        dx    (double (slide (- (.-x eye) (.getX at) 0.5)))
        dz    (double (slide (- (.-z eye) (.getZ at) 0.5)))
        size  (/ (- 1.0 (* 2.0 (double rim))) (long cells))
        y     (+ (double y) 0.002)
        hue   (if (changes? state) 0xFFCF73 0xD3F6F6)]
    (submit! queue poses (RenderTypes/entityCutoutCull @speck-texture) [pose out]
             (doseq [[x z beat] stars
                     :let [x    (+ (double x) dx)
                           z    (+ (double z) dz)
                           edge (min x z (- (dec (long cells)) x) (- (dec (long cells)) z))
                           glow (* (min 1.0 (max 0.0 (/ (- edge 0.6) 1.4))) (+ 0.72 (* 0.16 (Math/sin (+ (* 0.065 time) (double beat))))))]
                     :when (< 0.08 glow)
                     :let [x0 (+ (double rim) (* x size))
                           z0 (+ (double rim) (* z size))
                           x1 (+ x0 size)
                           z1 (+ z0 size)]]
               (quad out pose [[x0 y z1] [x1 y z1] [x1 y z0] [x0 y z0]] [0.9 0.9 0.95 0.95] [0 1 0] (blend 0x24587A hue glow) full-bright)))))

(defn draw [^LivingRenderState state poses queue camera]
  (let [fullness (rules/fullness (.kind state) (.data state))
        time     (.time state)
        y        (level-of fullness time)
        deep?    (rules/deep? (.kind state))]
    (floating state poses queue (.in state) y)
    (when (pos? fullness)
      (submit! queue poses (RenderTypes/entityTranslucent (if deep? @deep-texture @mana-texture)) [pose out]
               (mana-surface out pose fullness time))
      (when deep? (draw-stars state poses queue camera y)))))
