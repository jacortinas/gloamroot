(ns gloamroot.client.render
  "Draws what a block model cannot: things that move with a block's memory. Render thread only."
  (:require [gloamroot.client.broomsedge :as broomsedge]
            [gloamroot.client.forkthorn :as forkthorn]
            [gloamroot.client.pen :refer [cross dim face full-bright long-as mote quad submit!]]
            [gloamroot.client.pool :as pool]
            [gloamroot.client.strandcaster :as strandcaster]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules])
  (:import (com.mojang.blaze3d.vertex PoseStack)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (net.minecraft.world.item Item)
           (net.minecraft.world.phys BlockHitResult HitResult$Type)
           (gloamroot.shell LivingBlockEntity)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ray-texture (delay (registry/id "textures/effect/ray.png")))

;; --- bursts --------------------------------------------------------------

(def ^:private ray-length "In blocks." 2.6)

(defn- ribbon
  "One flat strip from the tail of a ray to its head, turned about its own line to face the eye."
  [out pose tail head dir eye half-tail half-head color]
  (let [side (fn [at half] (long-as (cross (mapv - eye at) dir) half))
        [a b] [(side tail half-tail) (side head half-head)]]
    ;; In two, along its line. Where one end is narrower, a single quad would pull the picture to one side.
    (face out pose [(mapv - tail a) (mapv - head b) head tail] [[0.0 1.0] [1.0 1.0] [1.0 0.5] [0.0 0.5]] [0 1 0] color full-bright)
    (face out pose [head (mapv + head b) (mapv + tail a) tail] [[1.0 0.5] [1.0 0.0] [0.0 0.0] [0.0 0.5]] [0 1 0] color full-bright)))

(defn- draw-ray
  "A burst: a streak of light with a bright head. `sunk` is how much of the streak has already gone into what it hit."
  [^LivingRenderState state poses queue ^CameraRenderState camera {:keys [dir] :as shot} age sunk]
  (let [;; Against a gold caster's, so that you can see how little copper carries, and what a bite costs.
        left  (/ (rules/carried (.kind state) shot (long age)) (double (rules/burst-load :strandcaster)))
        girth (+ 0.4 (* 0.6 left))
        ;; It begins at the very point of a caster or a thorn, though it cannot hit anything that near.
        lead  (- (double (:muzzle rules/flight)) (double strandcaster/point))
        far   (+ lead (* (double (:speed rules/flight)) (double age)))
        reach (- (min far (* ray-length (+ 0.55 (* 0.45 left)))) (double sunk))
        color (rules/tint shot)
        core  (if (:fitted shot) 0xFFF4DC 0xE6FBF8)
        ;; What is left of it narrows as it runs in. A caster is smaller than its block, so there you see it go.
        into  (min 0.355 (double sunk))
        slim  (- 1.0 (* 2.8 into))
        head  (mapv #(+ (double %1) (* into (double %2))) (rules/burst-offset dir age) dir)]
    (when (pos? reach)
      (let [tail (mapv #(- (double %1) (* reach (double %2))) head dir)
            at   (.-blockPos state)
            eye  (.-pos camera)
            eye  [(- (.-x eye) (.getX at)) (- (.-y eye) (.getY at)) (- (.-z eye) (.getZ at))]]
        (submit! queue poses (RenderTypes/eyes @ray-texture) [pose out]
                 (ribbon out pose tail head dir eye (* 0.24 girth) (* 0.24 girth slim) (dim color 0.85))
                 (ribbon out pose tail head dir eye (* 0.09 girth) (* 0.09 girth slim) (dim core 1.0)))
        (when (zero? (double sunk))
          (mote poses queue camera head (* 0.34 girth) (dim color 1.0))
          (mote poses queue camera head (* 0.16 girth) 0xFFFFFFFF))))))

(defonce ^{:private true :doc "Block -> {:flying {ray [shot age]}, :sinking {ray [shot age time]}}, for rays that have just hit something."} rays (atom {}))

(defn- sinking
  "Which rays still have a tail to draw though their burst is gone, as [shot, age when it hit, blocks of it that have gone in].
  The server only says that a burst is over, so this remembers how far each had come."
  [^LivingRenderState state flying]
  (let [at   (.-blockPos state)
        time (double (.time state))
        gone (fn [[_ _ then]] (* (double (:speed rules/flight)) (- time (double then))))
        was  (@rays at)
        sunk (into {} (filter #(<= 0.0 (double (gone (val %))) (double ray-length)))
                   (merge (:sinking was)
                          (into {} (for [[ray hit] (:flying was) :when (not (contains? flying ray))] [ray (conj hit time)]))))]
    (if (or (seq flying) (seq sunk))
      (swap! rays assoc at {:flying flying :sinking sunk})
      (when was (swap! rays dissoc at)))
    (map (fn [[shot age _ :as hit]] [shot age (gone hit)]) (vals sunk))))

(defn- draw-bursts [^LivingRenderState state poses queue camera]
  (let [end    (double (rules/burst-lifetime (.kind state)))
        flying (into {} (for [shot (rules/shots (.data state))
                              :let [age (- (.time state) (double (:born shot)))]
                              :when (<= 0.0 age end)]
                          ;; A bite changes what a burst carries, but not which one it is.
                          [(dissoc shot :bitten) [shot age]]))]
    (doseq [[shot age] (vals flying)] (draw-ray state poses queue camera shot age 0.0))
    (doseq [[shot age gone] (sinking state flying)] (draw-ray state poses queue camera shot age gone))))

;; --- what the twig shows --------------------------------------------------

(defn- draw-bar
  "How much mana a block holds, on a bar that hangs before it and always looks the same size. What fires has a notch
  for every burst it could."
  [^LivingRenderState state ^PoseStack poses queue ^CameraRenderState camera]
  (when-let [cap (get-in rules/kinds [(.kind state) :cap])]
    (let [at     (.-blockPos state)
          eye    (.-pos camera)
          gap    [(- (.-x eye) (.getX at) 0.5) (- (.-y eye) (.getY at) 0.5) (- (.-z eye) (.getZ at) 0.5)]
          far    (max 0.01 (Math/sqrt (reduce + (map * gap gap))))
          ;; Nearer than the block, so that nothing beside or above it hides the bar.
          nearer (min 0.9 (* 0.5 far))
          [x y z] (map #(+ 0.5 (* nearer (/ (double %) far))) gap)
          size   (* 0.32 (- far nearer))
          full   (rules/fullness (.kind state) (.data state))
          load   (when (rules/fires? (.kind state)) (rules/burst-load (.kind state)))
          ;; The game draws these in order of how far their middles are, so each layer comes well forward, and shrinks to match.
          pane   (fn [out pose x0 y0 x1 y1 layer color]
                   (let [z (* 0.05 (long layer))
                         [x0 y0 x1 y1] (map #(* (double %) (- 1.0 (* 0.32 z))) [x0 y0 x1 y1])]
                     (quad out pose [[x0 y0 z] [x1 y0 z] [x1 y1 z] [x0 y1 z]] [0 0 1 1] [0 1 0] color full-bright)))]
      (.pushPose poses)
      (.translate poses (double x) (double y) (double z))
      (.rotate poses (.-orientation camera))
      (.scale poses (float size) (float size) (float size))
      (submit! queue poses (RenderTypes/debugFilledBox) [pose out]
               (pane out pose -0.52 0.38 0.52 0.48 0 0xD0101418)
               (pane out pose -0.5 0.4 0.5 0.46 1 0xFF26343A)
               (when (pos? full)
                 (pane out pose -0.5 0.4 (- full 0.5) 0.46 2 0xFF5CE0D8)
                 (pane out pose -0.5 0.44 (- full 0.5) 0.46 3 0xFFBDF0E8))
               (when load
                 (doseq [mana (range load cap load)
                         :let [x (- (/ (double mana) (double cap)) 0.5)]]
                   (pane out pose (- x 0.007) 0.4 (+ x 0.007) 0.46 4 0xFF101418))))
      (.popPose poses))))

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
  "A box of coloured glass as big as what the flower works on, and a tile on the ground for each block, to count by, so far up."
  [^LivingRenderState state poses queue [reach rise] low]
  (let [color (get-in rules/kinds [(.kind state) :color])
        [x0 x1 y0 y1] (map double [(- (long reach)) (inc (long reach)) (- (long rise)) (inc (long rise))])
        gap 0.06]
    (submit! queue poses (RenderTypes/debugFilledBox) [pose out]
             (let [pane (fn [corners alpha] (quad out pose corners [0 0 1 1] [0 1 0] (dim color alpha) full-bright))]
               (doseq [corners [[[x0 y0 x0] [x1 y0 x0] [x1 y1 x0] [x0 y1 x0]] [[x0 y0 x1] [x1 y0 x1] [x1 y1 x1] [x0 y1 x1]]
                                [[x0 y0 x0] [x0 y0 x1] [x0 y1 x1] [x0 y1 x0]] [[x1 y0 x0] [x1 y0 x1] [x1 y1 x1] [x1 y1 x0]]
                                [[x0 y0 x0] [x1 y0 x0] [x1 y0 x1] [x0 y0 x1]] [[x0 y1 x0] [x1 y1 x0] [x1 y1 x1] [x0 y1 x1]]]]
                 (pane corners 0.12))
               (doseq [x (range x0 x1) z (range x0 x1)
                       :let [[a b c d] [(+ x gap) (- (inc x) gap) (+ z gap) (- (inc z) gap)]]]
                 (pane [[a low c] [b low c] [b low d] [a low d]] 0.3))))))

(defn swept "The items a block has just swept up, for as long as they are to be seen." [^LivingBlockEntity self time]
  (when (= :gatherer (rules/role (.kind self))) (broomsedge/shown (.data self) time)))

(defn draw [^LivingRenderState state poses queue camera]
  (when-let [area (and (.studied state) (rules/area (.kind state) (.data state)))]
    (draw-area state poses queue area 0.03))
  ;; A Foxglove has two: where it picks up, and where it plants.
  (when-let [area (and (.studied state) (rules/plants (.kind state) (.data state)))]
    (draw-area state poses queue area 0.02))
  (when (.studied state) (draw-bar state poses queue camera))
  (case (rules/role (.kind state))
    :pool     (pool/draw state poses queue camera)
    :spreader (do (strandcaster/draw state poses queue camera)
                  (draw-bursts state poses queue camera))
    :gatherer (broomsedge/draw state poses queue camera)
    :splitter (do (forkthorn/draw state poses queue camera)
                  (draw-bursts state poses queue camera))
    nil))
