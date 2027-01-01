(ns gloamroot.client.strandcaster
  "Draws a Strandcaster: a pinprick of the Allbough's sky, held in six strands that run to a point.

  Mana on its way through is all for show. The server says only how much there is, which way the last burst came in and
  when, and which one is in the air. The rest follows from the clock, so nothing here remembers anything."
  (:require [gloamroot.client.pen :refer [both-sides cross dim dot ease face full-bright long-as mote plus quad submit! times turned turning]]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.world :as world])
  (:import (com.mojang.blaze3d.vertex PoseStack)
           (net.minecraft.client.renderer.rendertype RenderTypes)
           (net.minecraft.client.renderer.state.level CameraRenderState)
           (org.joml Quaternionf)
           (gloamroot.shell.client LivingRenderState)))

(set! *warn-on-reflection* true)

(def ^:private sheets
  "One for each kind, under its own name. paint.clj says what is where."
  (delay (into {} (for [[kind {:keys [role]}] rules/kinds :when (= :spreader role)]
                    [kind (registry/id (str "textures/block/" (name kind) ".png"))]))))
(def ^:private sky-texture (delay (registry/id "textures/effect/pinprick.png")))
(def ^:private hook-texture (delay (registry/id "textures/block/gnawthorn.png")))
(def ^:private hoop-texture (delay (registry/id "textures/effect/hoop.png")))

(def point "How far the metal point reaches from the middle of the block." 0.46)

(defn- between [from to t] (mapv #(+ (double %1) (* (double t) (- (double %2) (double %1)))) from to))

;; --- wood and metal -------------------------------------------------------
;; Everything here points to +z, and is built once.

(defn- patch "Part of a sheet, given in pixels." [x y w h] (mapv #(/ (double %) 32.0) [x y (+ x w) (+ y h)]))

(defn- strand
  "One of six, in two halves. It winds the other way from its neighbours and passes over them, or under."
  [k]
  (let [outer? (odd? k)
        spots  (vec (for [[i r z] [[0 (if outer? 0.19 0.165) -0.27] [1 0.26 -0.05] [2 (if outer? 0.045 0.075) 0.37]]
                          :let [wind  ([-0.55 0.0 1.0] i)
                                angle (* 2.0 Math/PI (/ (+ k (* (if outer? -1.0 1.0) (double wind))) 6.0))]]
                      [(* (double r) (Math/cos angle)) (* (double r) (Math/sin angle)) z]))
        [back girth tip] spots
        toward (fn [from to] (mapv - to from))
        sides  (mapv (fn [[x y _] way width] (long-as (cross (long-as way 1.0) (long-as [x y 0.0] 1.0)) (/ (double width) 2.0)))
                     spots [(toward back girth) (toward back tip) (toward girth tip)] [0.085 0.1 0.055])]
    (mapcat (fn [[a b half]]
              (let [[pa pb sa sb] [(spots a) (spots b) (sides a) (sides b)]
                    corners [(mapv - pa sa) (plus pa sa) (plus pb sb) (mapv - pb sb)]
                    [c0 c1 c2 c3] corners
                    normal  (long-as (cross (toward c0 c1) (toward c0 c2)) 1.0)
                    out?    (pos? (dot normal (assoc (plus pa pb) 2 0.0)))
                    [u0 v0 u1 v1] (patch (* 5 (+ (if outer? 2 0) (long half))) 0 4 14)]
                (if out?
                  (both-sides corners [u0 v0 u1 v1] normal 0xFFFFFFFF)
                  (both-sides [c1 c0 c3 c2] [u1 v0 u0 v1] (times normal -1.0) 0xFFFFFFFF))))
            [[1 2 0] [1 0 1]])))

(def ^:private strands (vec (mapcat strand (range 6))))

(def ^:private tip
  (let [rim (fn [i] (let [a (* 0.5 Math/PI (double i))] [(* 0.125 (Math/cos a)) (* 0.125 (Math/sin a)) 0.27]))
        end [0.0 0.0 point]]
    (vec (mapcat (fn [i]
                   (let [[a b] [(rim i) (rim (inc (long i)))]]
                     (both-sides [a b end end] (patch (* 5 (long i)) 16 5 8) (long-as (cross (mapv - b a) (mapv - end a)) 1.0) 0xFFC4BCB4)))
                 (range 4)))))

(defn- hooks
  "Three hooked thorns that grip the strands where the point would be. `open` is how far they have parted."
  [open]
  (let [open  (double open)
        spots [[0.1 0.22] [(+ 0.215 (* 0.05 open)) 0.37] [(+ 0.075 (* 0.11 open)) (- 0.56 (* 0.05 open))]]
        wide  [0.05 0.062 0.014]]
    (for [k (range 3)
          :let [a   (* 2.0 Math/PI (/ (+ 0.25 (double k)) 3.0))
                out [(Math/cos a) (Math/sin a) 0.0]
                side [(- (Math/sin a)) (Math/cos a) 0.0]
                at  (mapv (fn [[r z]] (assoc (times out r) 2 z)) spots)]
          [i x] [[0 5] [1 0]]
          :let [[p q] [(at i) (at (inc (long i)))]
                [a b] [(times side (wide i)) (times side (wide (inc (long i))))]]
          face (both-sides [(mapv - p a) (plus p a) (plus q b) (mapv - q b)]
                           (mapv #(/ (double %) 16.0) [x 0 (+ 4 (long x)) 14])
                           (long-as (cross side (mapv - q p)) 1.0) 0xFFFFFFFF 0xFFB4B4B4)]
      (if (= 1 i) (conj face :tip) face))))

(defn- draw-hooks [out pose faces light]
  (run! (fn [[corners [u0 v0 u1 v1] normal color tip?]]
          ;; Lit at the tips, whatever the hour. The back of a face begins at its other corner, but at the same end.
          (face out pose corners [[u0 v1] [u1 v1] [u1 v0] [u0 v0]] normal color
                (if tip? [light light full-bright full-bright] light)))
        faces))

(defn- draw-faces [out pose faces light]
  (run! (fn [[corners uv normal color]] (quad out pose corners uv normal color light)) faces))

;; --- a burst on its way through -------------------------------------------

(defn- passing
  "The burst that came in last, while there is something of it to see: {:from, the way back to where it came from, :age,
  :due, in how many ticks the next burst leaves, :leaves? whether one does, :lit, how many lights were there before}."
  [^LivingRenderState state]
  (let [data (.data state)
        kind (.kind state)]
    (when-let [{:keys [dir born lit]} (:hit data)]
      (let [age   (- (.time state) (double born))
            fired (:fired data)
            gone? (boolean (and fired (<= 0 (- (long fired) (long born)) (long rules/swing))))
            due   (if gone?
                    (- (long fired) (long born))
                    (rules/next-beat kind born (world/offset (.-blockPos state))))]
        (when (<= 0.0 age (* 2.0 (long rules/swing)))
          {:from (times dir -1.0)
           :age  age
           :lit  lit
           ;; Never so fast that nobody could follow it.
           :due  (double (max 4 (long due)))
           :leaves? (or gone? (rules/loaded? kind data))})))))

(defn- way-round
  "The path of a burst over the sphere, from where it came in to where the caster points: a function from 0..1 to an arrow."
  [from aim]
  (let [axis  (cross from aim)
        ;; Straight through, so any way round will do.
        axis  (if (< (dot axis axis) 0.0025) (cross (if (< (Math/abs (double (aim 1))) 0.9) [0.0 1.0 0.0] [1.0 0.0 0.0]) aim) axis)
        axis  (long-as axis 1.0)
        angle (Math/acos (max -1.0 (min 1.0 (dot from aim))))]
    (fn [t]
      (let [t (ease t)]
        (long-as (plus (turned from axis (* angle t)) (times axis (* 0.55 (Math/sin (* Math/PI t))))) 1.0)))))

(defn- draw-hoop
  "A ring about the sphere where an arrow leaves it. `open` is how wide, in radians, and `slide` how far it has slipped off."
  [poses queue middle arrow open slide turn color]
  (let [side   (long-as (cross arrow (if (< (Math/abs (double (arrow 1))) 0.9) [0.0 1.0 0.0] [1.0 0.0 0.0])) 1.0)
        up     (cross arrow side)
        across (long-as (plus (times side (Math/cos turn)) (times up (Math/sin turn))) (* 0.305 (Math/sin open)))
        over   (cross arrow across)
        at     (plus middle (times arrow (+ (* 0.29 (Math/cos open)) (double slide))))
        corner (fn [a b] (plus at (times across a) (times over b)))
        [a b c d :as front] [(corner -1 -1) (corner 1 -1) (corner 1 1) (corner -1 1)]]
    (submit! queue poses (RenderTypes/eyes @hoop-texture) [pose out]
             (quad out pose front [0.0 0.0 1.0 1.0] [0 1 0] color full-bright)
             (quad out pose [b a d c] [1.0 0.0 0.0 1.0] [0 1 0] color full-bright))))

;; --- the sphere -----------------------------------------------------------

(def ^:private pixels "How many the sphere is wide." 14)
(def ^:private sky-size "In blocks." 0.42)

(defn- shade "A light as it sinks into the dark of the sky: 1 is all there." [rgb amount]
  (reduce (fn [acc shift]
            (let [part (fn [c] (bit-and 0xFF (bit-shift-right (long c) (long shift))))
                  dark (double (part 0x0F111B))]
              (bit-or (long acc) (bit-shift-left (long (+ dark (* (double amount) (- (double (part rgb)) dark)))) (long shift)))))
          0xFF000000 [16 8 0]))

(defn- circling
  "Where light number i is as it goes round, in the sphere's own pixels from its middle. `back` is further behind."
  [time i back]
  (let [a (- (+ (* 0.105 (double time)) (* 0.5 Math/PI (double i))) (double back))
        x (* 4.7 (Math/cos a))
        y (* 2.9 (Math/sin a))]
    [(- (* 0.86 x) (* 0.5 y)) (- (+ (* 0.5 x) (* 0.86 y)))]))

(defn- lights
  "Every speck of light in the sphere, as [[x y] how many pixels wide, colour], the brightest last."
  [^LivingRenderState state {:keys [age due leaves? lit] :as burst} path seen shot-age]
  (let [time  (.time state)
        ;; What is still gathered at the point just after a burst has left.
        leaving (when (and shot-age (< (double shot-age) 3.0)) (- 1.0 (/ (double shot-age) 3.0)))
        t     (if burst (/ (double age) (double due)) 2.0)
        ;; What has just come in is the comet until it settles.
        held  (if (< t 1.0) lit (rules/lights (.kind state) (.data state)))
        spot  (fn [t] (let [t (min 1.0 (double t))]
                        (times (seen (path t)) (* 6.1 (- 1.0 (* 0.62 (Math/sin (* Math/PI t))))))))
        ;; When nothing left after all, they go back to circling.
        pull  (cond (not leaves?) 0.0 (<= t 1.0) (ease (* 1.5 t)) :else (- 1.0 (ease (/ (- (double age) (double due)) 6.0))))
        still (for [i (range held)
                    k (range 4 -1 -1)
                    :let [home (circling time i (* 0.26 (long k)))]]
                [(if (pos? pull) (between home (spot (- t (* 0.04 (long k)))) pull) home)
                 (if (zero? (long k)) 2 1)
                 (shade (if (zero? (long k)) 0x8FFAF2 0x3FB3B4) (- 1.0 (* 0.17 (long k))))])
        comet (when (and burst (< t 1.0))
                (for [i (range 13 -1 -1)
                      :let [q (- t (* 0.035 (long i)))]
                      :when (<= 0.0 q)
                      :let [at (spot q)]]
                  [(if leaves? at (between at (circling time lit (* 0.07 (long i))) (ease (* 1.6 (- q 0.35)))))
                   (if (< (long i) 4) 2 1)
                   (shade (if (< (long i) 2) 0xFFFFFF 0x67E3DC) (- 1.0 (/ (long i) 15.0)))]))
        last  (when leaving
                (let [[x y] (times (seen (path 1.0)) 6.1)]
                  [[[x y] 2 (shade 0xFFFFFF leaving)]]))]
    (concat still comet last)))

(defn- draw-sky [^LivingRenderState state poses queue middle right up toward size glow specks]
  (let [pixel (/ (double size) pixels)
        half  (/ (double size) 2.0)
        frame (long (mod (quot (long (.time state)) 8) 4))
        [u v] [(* 0.5 (mod frame 2)) (* 0.5 (quot frame 2))]
        wide  (/ 14.0 32.0)
        white [(/ 15.2 32.0) (/ 15.2 32.0) (/ 15.8 32.0) (/ 15.8 32.0)]
        level (long (* 255.0 (min 1.0 (double glow))))
        color (bit-or 0xFF000000 (bit-shift-left level 16) (bit-shift-left level 8) level)
        at    (fn [x y near] (plus middle (times right x) (times up y) (times toward near)))
        pane  (fn [out pose x0 y0 x1 y1 near uv color]
                (quad out pose [(at x0 y0 near) (at x1 y0 near) (at x1 y1 near) (at x0 y1 near)] uv [0 1 0] color full-bright))]
    ;; One kind of geometry for all of it, so that the strands before it hide the lights as well.
    (submit! queue poses (RenderTypes/entityCutoutCull @sky-texture) [pose out]
             (pane out pose (- half) (- half) half half 0.0 [u v (+ (double u) wide) (+ (double v) wide)] color)
             (doseq [[i [[x y] wide color]] (map-indexed vector specks)
                     ;; On the sphere's own grid, so that a light is a pixel of it.
                     :let [snap #(* pixel (double (Math/round (double %))))
                           [x y] [(snap x) (snap y)]]]
               (pane out pose x (- (double y) (* pixel (long wide))) (+ (double x) (* pixel (long wide))) y
                     (+ 0.002 (* 0.00005 (long i))) white color)))))

;; --- all of it ------------------------------------------------------------

(defn draw
  "Turned to its aim. It breathes, kicks back as it fires, and winds round once as a burst goes through."
  [^LivingRenderState state ^PoseStack poses queue ^CameraRenderState camera]
  (let [data  (.data state)
        time  (.time state)
        [dx dy dz :as aim] (mapv double (rules/aim data))
        shot-age (when-let [fired (:fired data)] (let [age (- time (double fired))] (when (< -1.0 age 60.0) (max 0.0 age))))
        flare (if shot-age (Math/exp (* -0.17 (double shot-age))) 0.0)
        {:keys [from age due leaves?] :as burst} (passing state)
        t     (if burst (/ (double age) (double due)) 2.0)
        lift  (if (< t 1.0) (* (if leaves? 1.0 0.35) (Math/sin (* Math/PI t))) 0.0)
        ;; Pushed by what comes in, and back from what goes out.
        push  (if (and burst (< (double age) 4.0)) (* -0.045 (Math/sin (* 0.25 Math/PI (double age)))) 0.0)
        middle (plus [0.5 (+ 0.5 (* 0.012 (Math/sin (* 0.055 time)))) 0.5]
                     (times aim (if shot-age (* -0.05 (Math/exp (* -0.35 (double shot-age)))) 0.0))
                     (times (or from aim) push))
        breath (* 0.012 (Math/sin (* 0.08 time)))
        girth (+ 1.0 (* 0.13 flare) breath)
        idle  (* 0.008 (rem time (/ (* 2.0 Math/PI) 0.008)))
        ;; A third of a turn brings the strands to where others were, so it can stop there and nobody sees a jump.
        third (/ (* 2.0 Math/PI) 3.0)
        spin  (+ idle (* third (+ (if (< t 1.0) (ease t) 0.0)
                                  (if shot-age (let [k (max 0.0 (- 1.0 (/ (double shot-age) 10.0)))] (- 1.0 (* k k k))) 0.0))))
        light (.lightCoords state)
        sheet (RenderTypes/entityCutoutCull (@sheets (.kind state)))
        right (turning camera 1 0 0)
        up    (turning camera 0 1 0)
        path  (way-round (or from (times aim -1.0)) aim)
        core  (plus middle (times aim -0.06))
        color (get-in rules/kinds [(.kind state) :color])
        sends (rules/tint data)]
    (.pushPose poses)
    (.translate poses (double (middle 0)) (double (middle 1)) (double (middle 2)))
    (.rotate poses (.rotationYXZ (Quaternionf.) (float (Math/atan2 dx dz)) (float (- (Math/asin (max -1.0 (min 1.0 dy))))) (float 0)))
    (.scale poses (float girth) (float girth) (float (- 1.0 (* 0.06 flare))))
    (if (:fitted data)
      ;; They snap open as it fires, and ease shut.
      (let [faces (hooks (+ flare (* 2.0 breath)))]
        (submit! queue poses (RenderTypes/entityCutoutCull @hook-texture) [pose out] (draw-hooks out pose faces light)))
      (submit! queue poses sheet [pose out] (draw-faces out pose tip light)))
    (.rotate poses (.rotationZ (Quaternionf.) (float spin)))
    (submit! queue poses sheet [pose out] (draw-faces out pose strands light))
    (.popPose poses)
    ;; The fuller it is, the brighter its sky.
    (draw-sky state poses queue core right up (turning camera 0 0 1)
              (* (double sky-size) (+ 1.0 (* 0.06 lift) (* 0.12 flare) breath))
              (+ 0.74 (* 0.26 (rules/fullness (.kind state) data)) (* 0.3 flare))
              (lights state burst path (fn [arrow] [(dot arrow right) (dot arrow up)]) shot-age))
    ;; From where a burst stops, at the edge of the block, into the sphere.
    (when (and burst (< (double age) 2.0))
      (mote poses queue camera (plus middle (times from (- 0.5 (* 0.15 (double age))))) (* 0.2 (- 1.0 (* 0.3 (double age)))) (dim color 1.0)))
    (when (< t 1.0)
      (draw-hoop poses queue middle (path t) (+ 0.32 (* 1.2 (Math/sin (* Math/PI t)))) 0.0 (* 2.5 t)
                 (dim color (if leaves? 0.9 (* 0.7 (- 1.0 (ease (* 1.25 t))))))))
    (when (and shot-age (< (double shot-age) 4.0))
      (let [gone (/ (double shot-age) 4.0)]
        (draw-hoop poses queue middle aim (- 0.32 (* 0.15 gone)) (* 0.2 gone) (+ 2.5 gone) (dim sends (* 0.9 (- 1.0 gone))))
        (mote poses queue camera (plus middle (times aim point)) 0.2 (dim sends (- 1.0 gone)))))))
