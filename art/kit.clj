(ns kit
  "What the art is built from: palettes, hand-drawn sprites, petals and boxes. One unit is a pixel, a sixteenth of a block."
  (:import (java.awt.image BufferedImage)
           (java.io File)
           (javax.imageio ImageIO)))

(def art "Everything drawn so far. Textures are path -> [size painter frames]." (atom {:textures {} :models {}}))

;; --- colour ---------------------------------------------------------------

(defn argb [a rgb] (unchecked-int (bit-or (bit-shift-left (long a) 24) (long rgb))))

(defn clamp [lo hi v] (max lo (min hi v)))

(defn mix [a b t]
  (let [t (clamp 0.0 1.0 (double t))]
    (reduce (fn [acc shift]
              (let [ch #(bit-and 0xFF (bit-shift-right (long %) shift))]
                (bit-or acc (bit-shift-left (Math/round (double (+ (* (- 1 t) (ch a)) (* t (ch b))))) shift))))
            0 [16 8 0])))

(defn noise "Repeatable 0..1 for a pixel." [seed x y]
  (.nextDouble (java.util.Random. (+ (* 7919 (long seed)) (* 341873128712 (long (Math/floor x))) (* 132897987541 (long (Math/floor y)))))))

(defn smooth "Soft noise with blobs `s` pixels wide." [seed s x y]
  (let [x    (/ x (double s)) y (/ y (double s))
        x0   (Math/floor x)   y0 (Math/floor y)
        ease #(* % % (- 3 (* 2 %)))
        fx   (ease (- x x0))  fy (ease (- y y0))
        lerp (fn [a b t] (+ a (* t (- b a))))]
    (lerp (lerp (noise seed x0 y0) (noise seed (inc x0) y0) fx)
          (lerp (noise seed x0 (inc y0)) (noise seed (inc x0) (inc y0)) fx)
          fy)))

(def ^:private bayer [0.0 0.5 0.75 0.25])

(defn pal
  "Picks from a short palette, dark to light. Given a pixel, it dithers between neighbours."
  ([colours t] (nth colours (long (clamp 0 (dec (count colours)) (Math/round (* (clamp 0.0 1.0 t) (dec (count colours))))))))
  ([colours t x y]
   (let [n (dec (count colours))
         b (- (bayer (+ (mod (long x) 2) (* 2 (mod (long y) 2)))) 0.375)]
     (nth colours (long (clamp 0 n (Math/round (double (+ (* (clamp 0.0 1.0 t) n) (* 0.6 b))))))))))

(defn waves "Water, 0..1, that repeats every n pixels." [n x y]
  (let [w (/ (* 2 Math/PI) n)]
    (/ (+ 2 (Math/sin (+ (* w 2 x) (* 1.6 (Math/sin (* w y))))) (Math/sin (+ (* w 3 y) (* 1.9 (Math/sin (* w 2 x)))))) 4)))

;; --- textures -------------------------------------------------------------

(defn sheet! "A square texture at a path. f: x, y -> argb." [path size f]
  (swap! art assoc-in [:textures path] [size f]))

(defn- drawing "Rows of characters, looked up in a palette. Dots are see-through." [name palette rows]
  (doseq [row rows] (assert (= (count (first rows)) (count row)) (str name ": " row)))
  (fn [x y] (if-let [c (palette (get-in (vec rows) [y x]))] (argb 255 c) 0)))

(defn icon! "A hand-drawn inventory icon." [name palette & rows]
  (sheet! (str "item/" name) 16 (drawing name palette rows)))

(defn texture! "Paints w x h pixels for a model to use." [name w h f]
  (sheet! (str "block/" name) 16 (fn [x y] (if (and (< x w) (< y h)) (f x y) 0)))
  {:tex name :w w :h h})

(defn sprite! "A hand-drawn texture for a model to use." [name palette & rows]
  (texture! name (count (first rows)) (count rows) (drawing name palette rows)))

(defn animated! "As texture!, but f also takes the frame." [name w h frames f]
  (swap! art assoc-in [:textures (str "block/" name)] [16 (fn [x y i] (if (and (< x w) (< y h)) (f x y i) 0)) frames])
  {:tex name :w w :h h})

(defn pod! "The Sporecaster's sheet, from four square painters. render.clj draws the pod with it."
  [ribs mouth moss lip]
  (sheet! "block/sporecaster" 32
          (fn [x y] ((if (< y 16) (if (< x 16) ribs mouth) (if (< x 16) moss lip)) (mod x 16) (mod y 16)))))

;; --- models ---------------------------------------------------------------

(defn- face [{:keys [tex]} uv] {:texture (str "#" tex) :uv (mapv #(clamp 0.0 16.0 %) uv)})

(defn- along "The point h further on, tilted from upright and turned about the middle." [[x y z] tilt spin h]
  (let [t (Math/toRadians tilt) s (Math/toRadians spin)]
    [(+ x (* h (Math/sin t) (Math/sin s))) (+ y (* h (Math/cos t))) (+ z (* h (Math/sin t) (Math/cos s)))]))

(defn card
  "A flat card standing on `at`, leaning by `tilt` (0 up, 90 out, 180 down) and turned by `spin`. Two faces.
  :inside is another texture for the inner side. :hangs for a petal whose tip is its lower end.
  Like vanilla's flowers, it is not darkened by the way it faces."
  [{:keys [at spin tilt tex inside hangs glow raise] :or {spin 0 tilt 0 glow 0 raise 0}}]
  (let [{:keys [w h]} tex
        [x y z]       at
        inner         (or inside tex)
        [north south] (if hangs [tex inner] [inner tex])]
    {:from     [(- x (/ w 2.0)) y (- z raise)] :to [(+ x (/ w 2.0)) (+ y h) (+ z raise)]
     :rotation {:origin at :x tilt :y spin :z 0}
     :glow     glow
     :flat     true
     :faces    {:north (face north [w 0 0 h]) :south (face south [0 0 w h])}}))

(defn cross "Two crossed cards: a vanilla flower. Four faces." [tex y glow]
  (for [spin [45 135]] (card {:at [8 y 8] :spin spin :tex tex :glow glow})))

(defn petals "Four cards around a middle, `r` out from it. Eight faces." [{:keys [at r turn] :or {turn 0} :as opts}]
  (for [i (range 4) :let [spin (+ turn (* 90.0 i))]]
    (card (assoc opts :spin spin :at (along at 90.0 spin r)))))

(defn box
  "A box with a texture for each side: {:all :up :down :side}. :only names the sides to draw, since every face costs.
  :rot [x y z] turns it about :pivot."
  [[x y z] [w h d] skins & {:keys [rot pivot glow only] :or {glow 0}}]
  (let [skin  #(or (some skins %) (:all skins))
        sides {:up    [(skin [:up]) w d]   :down  [(skin [:down]) w d]
               :south [(skin [:side]) w h] :north [(skin [:side]) w h]
               :east  [(skin [:side]) d h] :west  [(skin [:side]) d h]}]
    (cond-> {:from  [x y z] :to [(+ x w) (+ y h) (+ z d)] :glow glow
             :faces (into {} (for [[side [t a b]] sides :when (or (nil? only) (only side))]
                               [side (face t [0 0 (min a (:w t)) (min b (:h t))])]))}
      rot (assoc :rotation (zipmap [:origin :x :y :z] (cons pivot rot))))))

(def budget "The most faces a block may use. An azalea has 14 and a lectern 16." 16)

(defn model! [block & parts]
  (let [elements (vec (flatten parts))
        n        (reduce + (map (comp count :faces) elements))]
    (assert (<= n budget) (str block " has " n " faces"))
    (println block n "faces")
    (swap! art assoc-in [:models block] elements)))

;; --- writing --------------------------------------------------------------

(defn- json [v]
  (cond (map? v)                          (str "{" (apply str (interpose ", " (for [[k x] v] (str (json k) ": " (json x))))) "}")
        (coll? v)                         (str "[" (apply str (interpose ", " (map json v))) "]")
        (or (string? v) (keyword? v))     (str "\"" (name v) "\"")
        (integer? v)                      (str v)
        (number? v)                       (str (/ (Math/round (* 1000.0 (double v))) 1000.0))
        :else                             (str v)))

(defn- element [{:keys [glow flat] :as e}]
  (cond-> (dissoc e :glow :flat)
    (pos? glow) (assoc :light_emission glow)
    flat        (assoc :shade_direction_override "up")))

(defn- model [elements]
  (let [used (distinct (map #(subs (:texture %) 1) (mapcat (comp vals :faces) elements)))
        path #(str "wildbloom:block/" %)]
    (str "{\n\t\"parent\": \"minecraft:block/block\",\n"
         (when (some :flat elements) "\t\"ambientocclusion\": false,\n")
         "\t\"textures\": "
         (json (into {:particle (path (first used))} (map (juxt keyword path) used)))
         ",\n\t\"elements\": [\n\t\t" (apply str (interpose ",\n\t\t" (map (comp json element) elements))) "\n\t]\n}\n")))

(defn write! [out]
  (let [file (fn [path] (doto (File. (str out path)) (-> .getParentFile .mkdirs)))]
    (doseq [[path [size f frames]] (:textures @art)
            :let [n (or frames 1) img (BufferedImage. size (* size n) BufferedImage/TYPE_INT_ARGB)]]
      (doseq [i (range n) y (range size) x (range size)]
        (.setRGB img x (+ y (* i size)) (if frames (f x y i) (f x y))))
      (when frames
        (spit (file (str "textures/" path ".png.mcmeta")) (json {:animation {:frametime 3 :interpolate true}})))
      (ImageIO/write img "png" ^File (file (str "textures/" path ".png"))))
    (doseq [[block elements] (:models @art)]
      (spit (file (str "models/block/" block ".json")) (model elements)))))
