(ns gloamroot.client.render
  "Draws what a block model cannot: things that move with a block's memory. Render thread only."
  (:require [gloamroot.registry :as registry]
            [gloamroot.rules :as rules])
  (:import (com.mojang.blaze3d.vertex PoseStack PoseStack$Pose VertexConsumer)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.renderer SubmitNodeCollector SubmitNodeCollector$CustomGeometryRenderer)
           (net.minecraft.client.renderer.item ItemStackRenderState)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (net.minecraft.client.renderer.texture OverlayTexture)
           (net.minecraft.world.item Item)
           (net.minecraft.world.phys BlockHitResult HitResult$Type)
           (org.joml Quaternionf)
           (gloamroot.shell LivingBlockEntity)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def full-bright (int 0xF000F0))
(def mana-texture (delay (registry/id "textures/block/mana.png")))
(def pod-textures
  "One for each kind of caster, under its own name."
  (delay (into {} (for [[kind {:keys [role]}] rules/kinds :when (= :spreader role)]
                    [kind (registry/id (str "textures/block/" (name kind) ".png"))]))))
(def burst-texture (delay (registry/id "textures/effect/burst.png")))

(defmacro ^:private submit!
  "Draws geometry with the pose as it is now."
  [queue poses type [pose out] & body]
  `(.submitCustomGeometry ~(with-meta queue {:tag `SubmitNodeCollector}) ~poses ~type
                          (reify SubmitNodeCollector$CustomGeometryRenderer
                            (render [_# ~pose ~out] ~@body))))

(def ^:private rim 0.125)
(def ^:private floor 0.135)
(def ^:private brim 0.44)

(defn- vertex [^VertexConsumer out ^PoseStack$Pose pose [x y z] [u v] [nx ny nz] color light]
  (-> out
      (.addVertex pose (float x) (float y) (float z))
      (.setColor (unchecked-int color))
      (.setUv (float u) (float v))
      (.setOverlay OverlayTexture/NO_OVERLAY)
      (.setLight (int light))
      (.setNormal pose (float nx) (float ny) (float nz))))

(defn- quad
  "Corners run anticlockwise from the bottom left, seen from the front."
  [out pose corners [u0 v0 u1 v1] normal color light]
  (run! (fn [[at uv]] (vertex out pose at uv normal color light))
        (map vector corners [[u0 v1] [u1 v1] [u1 v0] [u0 v0]])))

;; --- the pool -------------------------------------------------------------

(defn- level-of
  "How high the mana stands, breathing very slightly."
  [fullness time]
  (+ floor (* (- brim floor) fullness) (* 0.006 (Math/sin (* 0.08 time)))))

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

(defn- draw-pool [^LivingRenderState state poses queue]
  (let [fullness (rules/fullness (.kind state) (.data state))
        time     (.time state)]
    (floating state poses queue (.in state) (level-of fullness time))
    (when (pos? fullness)
      (submit! queue poses (RenderTypes/entityTranslucent @mana-texture) [pose out]
               (mana-surface out pose fullness time)))))

;; --- the caster -----------------------------------------------------------

(def ^:private ribs  [0.0 0.0 0.5 0.5])
(def ^:private mouth [0.5 0.0 1.0 0.5])
(def ^:private lip   [0.5 0.5 1.0 1.0])

(defn- box
  "A box from one corner to the other, in sixteenths. The front faces +z."
  [out pose [x0 y0 z0] [x1 y1 z1] skin front light front-light]
  (let [[x0 y0 z0 x1 y1 z1] (map #(/ (double %) 16.0) [x0 y0 z0 x1 y1 z1])
        side #(quad out pose %1 skin %2 0xFFFFFFFF light)]
    (quad out pose [[x0 y0 z1] [x1 y0 z1] [x1 y1 z1] [x0 y1 z1]] front [0 0 1] 0xFFFFFFFF front-light)
    (side [[x1 y0 z0] [x0 y0 z0] [x0 y1 z0] [x1 y1 z0]] [0 0 -1])
    (side [[x0 y0 z0] [x0 y0 z1] [x0 y1 z1] [x0 y1 z0]] [-1 0 0])
    (side [[x1 y0 z1] [x1 y0 z0] [x1 y1 z0] [x1 y1 z1]] [1 0 0])
    (side [[x0 y1 z1] [x1 y1 z1] [x1 y1 z0] [x0 y1 z0]] [0 1 0])
    (side [[x0 y0 z0] [x1 y0 z0] [x1 y0 z1] [x0 y0 z1]] [0 -1 0])))

(defn- shot-age
  "Ticks since the burst left, with the part of a tick, or nil."
  [^LivingRenderState state]
  (when-let [born (:born (:shot (.data state)))] (- (.time state) (double born))))

(defn- draw-pod
  "Turned to its aim, breathing, swelling as it fills, and kicking back as it fires."
  [^LivingRenderState state ^PoseStack poses queue]
  (let [[dx dy dz] (:aim (.data state) [0.0 0.0 -1.0])
        light   (.lightCoords state)
        full    (rules/fullness (.kind state) (.data state))
        age     (or (shot-age state) 1000.0)
        kick    (* 0.16 (Math/exp (* -0.35 (max 0.0 (double age)))))
        breath  (* 0.012 (Math/sin (* 0.09 (.time state))))
        girth   (+ 0.92 (* 0.12 full) breath (* 0.6 kick))]
    (.pushPose poses)
    (.translate poses 0.5 0.5 0.5)
    (.rotate poses (.rotationYXZ (Quaternionf.) (float (Math/atan2 dx dz)) (float (- (Math/asin dy))) (float 0)))
    (.translate poses 0.0 0.0 (- kick))
    (.scale poses (float girth) (float girth) (float (- 2.0 girth)))
    (submit! queue poses (RenderTypes/entityCutout (@pod-textures (.kind state))) [pose out]
             (box out pose [-5 -5 -6] [5 5 3] ribs ribs light light)
             (box out pose [-3 -3 3] [3 3 5] lip lip light light)
             (box out pose [-4 -4 5] [4 4 7] lip mouth light full-bright))
    (.popPose poses)))

(defn- mote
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

(defn- dim [color amount]
  (bit-or (bit-shift-left (long (* 255 (double amount))) 24) (long color)))

(def tail 14)

(defn- draw-burst
  "A comet: the burst drawn again where it was a moment ago, smaller and dimmer each time."
  [^LivingRenderState state poses queue camera]
  (when-let [age (shot-age state)]
    (when (<= 0.0 (double age) (double (rules/burst-lifetime (.kind state))))
      (let [dir   (:dir (:shot (.data state)))
            ;; Against a gold caster's, so that you can see how little copper carries.
            left  (/ (rules/burst-mana (.kind state) (long age)) (double (rules/burst-load :sporecaster)))
            pulse (+ 1.0 (* 0.08 (Math/sin (* 0.9 (double age)))))
            color (get-in rules/kinds [:sporecaster :color])]
        (dotimes [i tail]
          (let [then (- (double age) (* 0.75 i))
                f    (- 1.0 (/ i (double tail)))]
            (when (pos? then)
              (mote poses queue camera (rules/burst-offset dir then)
                    (* 0.34 (+ 0.35 (* 0.65 left)) f) (dim color (* 0.6 f f))))))
        (mote poses queue camera (rules/burst-offset dir age) (* 0.5 pulse (+ 0.35 (* 0.65 left))) (dim color 1.0))
        (mote poses queue camera (rules/burst-offset dir age) (* 0.2 pulse (+ 0.5 (* 0.5 left))) 0xFFFFFFFF)))))

;; --- how far a flower reaches ---------------------------------------------

(defn studied?
  "Whether the player looks at this block with a Dowsing Twig in hand."
  [^LivingBlockEntity self]
  (let [client (Minecraft/getInstance)
        hit    (.-hitResult client)
        player (.-player client)]
    (boolean (and player
                  (instance? BlockHitResult hit)
                  (= HitResult$Type/BLOCK (.getType hit))
                  (= (.getBlockPos self) (.getBlockPos ^BlockHitResult hit))
                  (.isHolding player ^Item (@registry/items "dowsing_twig"))))))

(defn- draw-area
  "A box of coloured glass as big as what the flower works on, and a tile on the ground for each block, to count by."
  [^LivingRenderState state poses queue [reach rise]]
  (let [color (get-in rules/kinds [(.kind state) :color])
        [x0 x1 y0 y1] (map double [(- (long reach)) (inc (long reach)) (- (long rise)) (inc (long rise))])
        gap 0.06
        low 0.02]
    (submit! queue poses (RenderTypes/debugFilledBox) [pose out]
             (let [pane (fn [corners alpha] (quad out pose corners [0 0 1 1] [0 1 0] (dim color alpha) full-bright))]
               (doseq [corners [[[x0 y0 x0] [x1 y0 x0] [x1 y1 x0] [x0 y1 x0]] [[x0 y0 x1] [x1 y0 x1] [x1 y1 x1] [x0 y1 x1]]
                                [[x0 y0 x0] [x0 y0 x1] [x0 y1 x1] [x0 y1 x0]] [[x1 y0 x0] [x1 y0 x1] [x1 y1 x1] [x1 y1 x0]]
                                [[x0 y0 x0] [x1 y0 x0] [x1 y0 x1] [x0 y0 x1]] [[x0 y1 x0] [x1 y1 x0] [x1 y1 x1] [x0 y1 x1]]]]
                 (pane corners 0.12))
               (doseq [x (range x0 x1) z (range x0 x1)
                       :let [[a b c d] [(+ x gap) (- (inc x) gap) (+ z gap) (- (inc z) gap)]]]
                 (pane [[a low c] [b low c] [b low d] [a low d]] 0.3))))))

(defn draw [^LivingRenderState state poses queue camera]
  (when-let [area (and (.studied state) (get-in rules/kinds [(.kind state) :area]))]
    (draw-area state poses queue area))
  (case (rules/role (.kind state))
    :pool     (draw-pool state poses queue)
    :spreader (do (draw-pod state poses queue)
                  (draw-burst state poses queue camera))
    nil))
