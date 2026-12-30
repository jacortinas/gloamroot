;; The far leaves and branches of the Allbough. Loaded by paint.clj. Where the picture is clear, allbough_sky.fsh draws the void.
(ns sky
  (:require [kit :refer [argb]])
  (:import (java.awt.image BufferedImage)
           (java.io File)
           (javax.imageio ImageIO)))

(load-file "src/client/clojure/gloamroot/client/skybox.clj")
(alias 'box 'gloamroot.client.skybox)
(set! *unchecked-math* true)

(def chance (java.util.Random. 20261230))
(defn- roll ^double [] (.nextDouble ^java.util.Random chance))

;; --- directions -----------------------------------------------------------

(defn- norm [[x y z]] (let [x (double x) y (double y) z (double z) l (Math/sqrt (+ (* x x) (* y y) (* z z)))] [(/ x l) (/ y l) (/ z l)]))
(defn- cross [[a b c] [x y z]] [(- (* b z) (* c y)) (- (* c x) (* a z)) (- (* a y) (* b x))])
(defn- anywhere [] (norm (repeatedly 3 #(.nextGaussian ^java.util.Random chance))))

(defn- frame "A spot in the sky with axes of its own, turned any way at all: nothing out there agrees which way is up."
  ([at] (frame at (anywhere)))
  ([at toward] (let [at (norm at) a (norm (cross at toward)) b (cross at a)] (double-array (concat at a b)))))

(defmacro ^:private seen
  "Binds a and b to where a direction falls in a frame, in radians, when it is within `wide` of it."
  [[a b] [f x y z wide] & body]
  (let [f (with-meta f {:tag 'doubles})]
    `(let [c# (+ (* ~x (aget ~f 0)) (* ~y (aget ~f 1)) (* ~z (aget ~f 2)))]
       (when (> c# (Math/cos ~wide))
         (let [k# (let [s# (Math/sqrt (max 1e-12 (- 1.0 (* c# c#))))] (/ (Math/acos (min 1.0 c#)) s#))
               ~a (* k# (+ (* ~x (aget ~f 3)) (* ~y (aget ~f 4)) (* ~z (aget ~f 5))))
               ~b (* k# (+ (* ~x (aget ~f 6)) (* ~y (aget ~f 7)) (* ~z (aget ~f 8))))]
           ~@body)))))

;; --- noise ----------------------------------------------------------------

(def lattice (double-array (repeatedly 4096 roll)))
(defn- at3 ^double [^long x ^long y ^long z]
  (aget ^doubles lattice (bit-and (bit-xor (* x 73856093) (* y 19349663) (* z 83492791) (unsigned-bit-shift-right (* x y 7919) 3)) 4095)))
(defn- cloud ^double [^double x ^double y ^double z]
  (let [xi (long (Math/floor x)) yi (long (Math/floor y)) zi (long (Math/floor z))
        e  (fn ^double [^double t] (* t t (- 3.0 (* 2.0 t))))
        fx (double (e (- x xi))) fy (double (e (- y yi))) fz (double (e (- z zi)))]
    (loop [i 0 sum 0.0]
      (if (= i 8) sum
          (let [a (bit-and i 1) b (bit-and (bit-shift-right i 1) 1) c (bit-shift-right i 2)]
            (recur (inc i) (+ sum (* (at3 (+ xi a) (+ yi b) (+ zi c))
                                     (if (= a 1) fx (- 1.0 fx)) (if (= b 1) fy (- 1.0 fy)) (if (= c 1) fz (- 1.0 fz))))))))))

;; --- the leaves -----------------------------------------------------------

;; They have to look bigger than suns. So there are a few that fill half the view, some further off, and many so far away that
;; they are small, all of one shape with veins too fine to count. Most of the sky is left open. All are nearly black, and some
;; are only a shape. The far ones are the colour of the fog, so that the land fades into them.
(def far-colours [[0x071118 0x081520 0x0C1E28] [0x050F12 0x071618 0x0B2220] [0x030807 0x050F0C 0x091D16]])
(def outline [[0x060F16 0x060F16 0x081219] [0x04090C 0x04090C 0x060E10] [0x020404 0x020404 0x040807]])

(defn- roomy "A direction well away from the others, out of a few tried." [others]
  (apply max-key (fn [d] (reduce min 9.0 (map (fn [[x y z]] (let [[a b c] d] (- 1.0 (+ (* (double a) (double x)) (* (double b) (double y)) (* (double c) (double z)))))) others)))
         (repeatedly 12 anywhere)))

(def leaves "Nearest first: a frame, a length in radians, a width, a depth, colours and a salt."
  (vec (for [[depth many least most] [[2 4 1.35 1.9] [1 8 0.55 0.95] [0 34 0.10 0.36]]
             at (loop [out []] (if (= many (count out)) out (recur (conj out (roomy out)))))]
         [(frame at) (+ (double least) (* (- (double most) (double least)) (roll) (roll))) (+ 0.27 (* 0.13 (roll))) depth
          ((if (< (roll) 0.4) outline far-colours) depth) (* 50 (roll))])))

(defn- leaf-at "The colour of the nearest of some leaves in one direction, or nothing." [leaves x y z]
  (let [x (double x) y (double y) z (double z)]
    (some (fn [[f size wide depth colours salt]]
            (let [size (double size) wide (double wide) salt (double salt)]
              (seen [a b] [f x y z (* 0.75 size)]
                    (let [t (+ 0.5 (/ a size)) v (/ (Math/abs (- b (* 0.10 size (Math/sin (+ salt (* 3.0 t)))))) size)]
                      (when (< 0.0 t 1.0)
                        (let [ragged (+ 0.90 (* 0.13 (cloud (* 17 t) salt 1.0)) (* 0.05 (cloud (* 90 t) salt 4.0)) (* 0.03 (cloud (* 260 t) salt 8.0)))
                              half   (* wide (Math/pow (Math/sin (* Math/PI (Math/pow t 0.74))) 0.8) ragged)]
                          (when (< v half)
                            (let [px    (/ 0.0021 size) ; about a pixel, as a share of the leaf
                                  side  (- (* t 23.0) (* 6.5 (Math/pow (/ v wide) 0.85)) (* 0.25 (cloud (* 14 t) (* 14 v) salt)))
                                  off   (fn ^double [^double w] (let [r (- w (Math/floor w))] (min r (- 1.0 r))))
                                  twig  (+ (* 26.0 (/ v wide)) (* 9.0 t) (* 1.2 (cloud (* 40 t) (* 40 v) salt)))
                                  worn  (cloud (+ salt (* 7 t)) (* 9 v) 7.0)]
                              (cond (< v (max px (* 0.0065 (- 1.25 t))))                                      (colours 2)
                                    (and (< (off side) (max (* 23 px 0.6) (* 0.045 (- 1.0 (/ v half))))) (> worn 0.22)) (colours 2)
                                    (and (< (off twig) (* 26 px 0.55)) (> size 0.5) (> worn 0.45))              (colours 1)
                                    (> (+ (* 0.6 (cloud (+ salt (* 60 t)) (* 60 v) 17.0)) (* 0.4 (cloud (+ salt (* 9 t)) (* 11 v) 27.0))) 0.60)                              (colours 1)
                                    :else                                                                     (colours 0))))))))))
          leaves)))

;; --- the branches ---------------------------------------------------------

;; The land's own branches run out into the fog. These take over from there, up and down and every other way, and each leaf
;; hangs from one, so that everything in sight is one tangle.

(defn- foot "Where a leaf joins its branch." [[^doubles f size]]
  (let [h (* 0.5 (double size))]
    (norm (for [i [0 1 2]] (- (* (Math/cos h) (aget f i)) (* (Math/sin h) (aget f (+ 3 (long i)))))))))

(defn- apart ^double [[a b c] [x y z]] (Math/acos (max -1.0 (min 1.0 (+ (* (double a) (double x)) (* (double b) (double y)) (* (double c) (double z)))))))

(defn- bough "A branch through some directions in turn, thickest in the middle: samples of where it is and how thick." [through thick colours]
  (let [bend   (fn [a b c d t] ; a smooth curve through b and c
                 (let [t (double t) t2 (* t t) t3 (* t2 t)]
                   (norm (map (fn [a b c d] (let [a (double a) b (double b) c (double c) d (double d)]
                                              (* 0.5 (+ (* 2 b) (* t (- c a)) (* t2 (+ (* 2 a) (* -5 b) (* 4 c) (- d))) (* t3 (+ (- a) (* 3 b) (* -3 c) d))))))
                              a b c d))))
        ends   (vec (concat [(first through)] through [(last through)]))
        points (vec (mapcat (fn [[a b c d]] (let [n (long (max 4 (/ (apart b c) (* 0.12 (double thick)))))] (map #(bend a b c d (/ (double %) n)) (range n))))
                            (partition 4 1 ends)))
        n      (count points)
        middle (norm (reduce #(map + %1 %2) points))]
    {:at (double-array (apply concat points)) :n n :colours colours :salt (* 60 (roll)) :middle middle
     :reach (+ (* 2.0 (double thick)) (double (reduce max (map #(apart middle %) points))))
     :thick (double-array (for [i (range n)] (* (double thick) (+ 0.2 (* 0.8 (Math/pow (Math/sin (* Math/PI (/ (double i) n))) 0.6)) (* 0.16 (cloud (* 0.02 i) 3.0 (* 90 (double thick)))))))) }))

(defn- wander "Directions in turn, each some way on from the last." [from toward steps stride]
  (loop [at (norm from) way (norm toward) out [(norm from)]]
    (if (= steps (count out)) out
        (let [side (cross at (cross way at))
              to   (norm (map (fn [a w r] (+ (double a) (* (double stride) (double w)) (* 0.45 (double stride) (double r)))) at (norm side) (anywhere)))]
          (recur to side (conj out to))))))

(def bark [[0x060E14 0x08141B 0x0C1D26] [0x050B0C 0x091211 0x101B19] [0x040303 0x090706 0x15100B]])
(def moss [0x081820 0x08130F 0x08100B])

(def boughs
  "For each depth, the branches its leaves hang from. Then the great ones: up past you, down past you, and round about."
  (let [hung (vec (for [depth [0 1 2]]
                    (let [feet (mapv foot (filter #(= depth (nth % 3)) leaves))]
                      (vec (for [f feet
                                 :let [[_ a b] (sort-by #(apart f %) feet)]
                                 to    (if (< (roll) 0.4) [a b] [b])
                                 :let  [mid (norm (map (fn [p q r] (+ (double p) (double q) (* 0.35 (apart f to) (double r)))) f to (anywhere)))]]
                             (bough [f mid to] (* ([0.004 0.013 0.026] depth) (+ 0.7 (* 0.6 (roll)))) (bark depth)))))))
        great (fn [from depth thick] ; both ends run in behind a leaf
                (let [way (wander from (anywhere) 7 0.5)
                      to-leaf (fn [at] (foot (first (sort-by #(apart at (foot %)) (filter #(= depth (nth % 3)) leaves)))))]
                  (bough (concat [(to-leaf (first way))] (butlast (rest way)) [(to-leaf (last way))]) thick (bark depth))))]
    (-> hung
        (update 0 into (for [i (range 16)] (great (anywhere) 0 (if (< (long i) 4) 0.016 0.008))))
        (update 1 into (concat (for [_ (range 3)] (great (anywhere) 1 0.028)) [(great [-0.5 1 0.1] 1 0.045) (great [-0.3 -1 -0.4] 1 0.045)]))
        (update 2 into [(great [0.6 1 -0.5] 2 0.085) (great [0.7 -1 0.4] 2 0.085)]))))

(defn- bough-at "The colour of a branch in one direction, or nothing." [boughs mossy x y z]
  (let [x (double x) y (double y) z (double z)]
    (some (fn [{:keys [^doubles at ^long n ^doubles thick colours middle reach salt]}]
            (let [[mx my mz] middle salt (double salt)]
              (when (> (+ (* x (double mx)) (* y (double my)) (* z (double mz))) (Math/cos (min 3.1 (double reach))))
                (let [near (long (loop [i 0 best -1 most 1.0]
                                   (if (= i n) best
                                       (let [j (* 3 i) dx (- x (aget at j)) dy (- y (aget at (+ j 1))) dz (- z (aget at (+ j 2)))
                                             d (/ (Math/sqrt (+ (* dx dx) (* dy dy) (* dz dz))) (aget thick i))]
                                         (if (< d most) (recur (inc i) i d) (recur (inc i) best most))))))]
                  (when (>= near 0)
                    (let [j  (* 3 near) k (* 3 (min (dec n) (inc near))) h (* 3 (max 0 (dec near)))
                          p  [(aget at j) (aget at (+ j 1)) (aget at (+ j 2))]
                          [sx sy sz] (norm (cross p [(- (aget at k) (aget at h)) (- (aget at (+ k 1)) (aget at (+ h 1))) (- (aget at (+ k 2)) (aget at (+ h 2)))]))
                          s  (/ (+ (* x (double sx)) (* y (double sy)) (* z (double sz))) (aget thick near))
                          grain (+ (* 0.6 (cloud (+ salt (* 0.028 near)) (* 7.0 s) 11.0)) (* 0.4 (cloud (+ salt (* 0.06 near)) (* 23.0 s) 31.0)))
                          light (+ (* 0.75 (- 1.0 (* s s))) (* 0.3 s) (* 0.9 (- grain 0.5)))]
                      (cond (and (> (+ (* 0.7 (cloud (+ salt (* 0.036 near)) (* 1.6 s) 40.0)) (* 0.3 (cloud (+ salt (* 0.2 near)) (* 9.0 s) 60.0))) 0.62) (< (Math/abs s) 0.85)) mossy
                            (> light 0.72) (colours 2)
                            (> light 0.3)  (colours 1)
                            :else          (colours 0))))))))
          boughs)))

(def by-depth (mapv (fn [depth] (filterv #(= depth (nth % 3)) leaves)) [0 1 2]))

(defn- tangle "Leaves and branches, nearest first: a colour and, in place of how solid it is, how near." [x y z]
  (some (fn [depth] (when-let [c (or (leaf-at (by-depth depth) x y z) (bough-at (boughs depth) (moss depth) x y z))] (argb ([155 205 255] depth) c))) [2 1 0]))

(let [side  box/side
      img   (BufferedImage. (* side box/columns) (* side box/rows) BufferedImage/TYPE_INT_ARGB)
      rows  (for [face box/faces y (range side)] [face y])
      out   (File. "src/main/resources/assets/gloamroot/textures/environment/allbough.png")
      drawn (doall (pmap (fn [[face y]]
                           (let [v (- 1.0 (/ (* 2.0 (+ y 0.5)) side))]
                             (mapv (fn [x] (let [[a b c] (norm (box/point face (- (/ (* 2.0 (+ x 0.5)) side) 1.0) v))] (tangle a b c)))
                                   (range side))))
                         rows))]
  (doseq [[[{[column row] :at} y] pixels] (map vector rows drawn), [x c] (map-indexed vector pixels)]
    (.setRGB img (int (+ x (* side column))) (int (+ y (* side row))) (if c (unchecked-int c) (int 0))))
  (.mkdirs (.getParentFile out))
  (ImageIO/write img "png" out)
  (println "sky:" (.getWidth img) "x" (.getHeight img)
           "gaps" (format "%.2f" (/ (count (filter (fn [_] (let [[x y z] (anywhere)] (nil? (tangle x y z)))) (range 4000))) 4000.0))))
(shutdown-agents)
