(ns gloamroot.canopy
  "The shape of the Allbough. No Minecraft in here.

  Space is cut into cells, 64 blocks a side, with one point in each. A point joins its nearest neighbours by branches.
  Where many branches meet there is a knot, which is open ground; everywhere else a leaf grows, as big as an island and
  tilted any way at all. Now and then a great branch climbs three cells at once.

  Every number comes from a hash of the seed and a cell, so any chunk can be made alone, in any order, on any thread.
  From bottom to top the land repeats, so whoever falls out below can come back in above."
  (:import (java.util.concurrent ConcurrentHashMap)))

(set! *warn-on-reflection* true)
(set! *unchecked-math* :warn-on-boxed)

(def ^:const cell-size 64)
(def ^:const cells-high 8)
(def ^:const min-y -256)
(def ^:const height 512)

;; What a block is made of. Where shapes overlap the higher number wins, so the order they are drawn in cannot matter.
(def ^:const AIR 0)
(def ^:const LEAF 1)
(def ^:const LEAF-LIGHT 2)
(def ^:const VEIN 3)
(def ^:const BARK 4)
(def ^:const BARK-DARK 5)
(def ^:const MOSS 6)

;; --- chance ---------------------------------------------------------------

(defn- mix ^long [^long h]
  (let [h (* (bit-xor h (unsigned-bit-shift-right h 30)) -4658895280553007687)
        h (* (bit-xor h (unsigned-bit-shift-right h 27)) -7723592293110705685)]
    (bit-xor h (unsigned-bit-shift-right h 31))))

(defn- pick "The i-th number, 0 to 1, that belongs to a hash." ^double [^long h ^long i]
  (* (double (unsigned-bit-shift-right (mix (+ h (* (inc i) -7046029254386353131))) 11)) 1.1102230246251565E-16))

(defn- hash3 ^long [^long x ^long y ^long z]
  (mix (+ (* x 73856093) (mix (+ (* y 19349663) (mix (+ (* z 83492791) 7)))))))

(defn- fade ^double [^double t] (* t t (- 3.0 (* 2.0 t))))

(defn- noise "Soft blobs, 0 to 1, about one wide." ^double [^double x ^double y]
  (let [xi (Math/floor x)       yi (Math/floor y)
        i  (long xi)            j  (long yi)
        fx (fade (- x xi))      fy (fade (- y yi))
        a  (pick (hash3 i j 0) 0)       b (pick (hash3 (inc i) j 0) 0)
        c  (pick (hash3 i (inc j) 0) 0) d (pick (hash3 (inc i) (inc j) 0) 0)
        ab (+ a (* fx (- b a)))
        cd (+ c (* fx (- d c)))]
    (+ ab (* fy (- cd ab)))))

;; --- drawing --------------------------------------------------------------

(definterface Shape
  (^boolean touches [^long x0 ^long z0])
  (^void draw [^bytes out ^long x0 ^long z0]))

(defn- spot "Where a block lives in a chunk's array." ^long [^long x ^long y ^long z]
  (+ (* (- y min-y) 256) (* z 16) x))

(defn- put! [^bytes out ^long i ^long material]
  (when (> material (long (aget out i))) (aset out i (byte material)))
  nil)

(defn- low ^long [^double v ^long floor] (max floor (long (Math/floor v))))
(defn- high ^long [^double v ^long ceiling] (min ceiling (long (Math/ceil v))))

(defn- near-chunk? [^doubles box ^long x0 ^long z0]
  (and (<= (aget box 0) (+ x0 16)) (>= (aget box 3) x0)
       (<= (aget box 2) (+ z0 16)) (>= (aget box 5) z0)))

(def ^:private ^:const top (+ min-y height -1))

;; A leaf: `a` runs along it, `s` across it, and `u` is its upper face.
(deftype Leaf [^long h ^double x ^double y ^double z
               ^double ax ^double ay ^double az ^double sx ^double sy ^double sz ^double ux ^double uy ^double uz
               ^double length ^double wide ^double droop ^doubles box]
  Shape
  (touches [_ x0 z0] (near-chunk? box x0 z0))
  (draw [_ out x0 z0]
    (let [salt (* 60.0 (pick h 20))
          x1   (low (- (aget box 0) x0) 0) x2 (high (- (aget box 3) x0) 15)
          z1   (low (- (aget box 2) z0) 0) z2 (high (- (aget box 5) z0) 15)
          y1   (low (aget box 1) min-y)    y2 (high (aget box 4) top)]
      (loop [bx x1]
        (when (<= bx x2)
          (loop [bz z1]
            (when (<= bz z2)
              (let [dx (- (+ bx x0 0.5) x) dz (- (+ bz z0 0.5) z)]
                (loop [by y1]
                  (when (<= by y2)
                    (let [dy (- (+ by 0.5) y)
                          t  (+ 0.12 (/ (+ (* dx ax) (* dy ay) (* dz az)) length))]
                      (when (and (> t 0.0) (< t 1.0))
                        (let [v    (Math/abs (+ (* dx sx) (* dy sy) (* dz sz)))
                              side (+ (* dx sx) (* dy sy) (* dz sz))
                              half (* wide (Math/pow (Math/sin (* Math/PI (Math/pow t 0.74))) 0.8))]
                          (when (< v half)
                            (let [k     (/ v wide)
                                  lift  (- (* k k wide 0.5) (* t t droop))
                                  depth (- lift (+ (* dx ux) (* dy uy) (* dz uz)))]
                              (when (and (>= depth 0.0) (< depth 7.0))
                                (let [thick (+ 1.75 (* 7.0 (min (- 1.0 (/ v half)) (Math/sin (* t 3.14)))
                                                       (noise (+ salt (* t 14.0)) (+ 50.0 (/ side 4.0)))))]
                                  (when (< depth thick)
                                    (let [skin (< depth 1.05)
                                          w    (- (* t 8.0) (* k 1.5))]
                                      (put! out (spot bx by bz)
                                            (cond
                                              (and skin (or (< v 1.3) (< (- w (Math/floor w)) 0.1)))      VEIN
                                              (> (+ (noise (+ salt (* t 20.0)) (+ 70.0 (/ side 3.0)))
                                                    (if skin 0.1 -0.2))
                                                 0.6)                                                     LEAF-LIGHT
                                              :else                                                       LEAF)))))))))))
                    (recur (inc by)))))
              (recur (inc bz))))
          (recur (inc bx)))))))

;; A branch: a string of balls. Where it is too steep to walk, a stair of moss winds round it.
(deftype Branch [^doubles xs ^doubles ys ^doubles zs ^doubles rs ^doubles steps ^doubles box]
  Shape
  (touches [_ x0 z0] (near-chunk? box x0 z0))
  (draw [_ out x0 z0]
    (dotimes [i (alength xs)]
      (let [r (aget rs i)
            x (- (aget xs i) x0) y (aget ys i) z (- (aget zs i) z0)]
        (when (and (> (+ x r 1.0) 0.0) (< (- x r 1.0) 16.0) (> (+ z r 1.0) 0.0) (< (- z r 1.0) 16.0))
          (let [x1 (low (- x r) 0)     x2 (high (+ x r) 15)
                y1 (low (- y r) min-y) y2 (high (+ y r) top)
                z1 (low (- z r) 0)     z2 (high (+ z r) 15)
                rr (* r r)]
            (loop [bx x1]
              (when (<= bx x2)
                (loop [bz z1]
                  (when (<= bz z2)
                    (loop [by y1]
                      (when (<= by y2)
                        (let [dx (- (+ bx 0.5) x) dy (- (+ by 0.5) y) dz (- (+ bz 0.5) z)]
                          (when (<= (+ (* dx dx) (* dy dy) (* dz dz)) rr)
                            (let [wx (+ bx x0) wz (+ bz z0)]
                              (put! out (spot bx by bz)
                                    (cond
                                      (and (> dy (* r 0.55)) (< (noise (* wx 0.3) (+ (* wz 0.3) (* by 0.1))) 0.6)) MOSS
                                      (< (noise (* (+ wx wz) 0.7) (+ 300.0 (* by 0.18))) 0.3)                      BARK-DARK
                                      :else                                                                        BARK)))))
                        (recur (inc by))))
                    (recur (inc bz))))
                (recur (inc bx))))))))
    (loop [i 0]
      (when (< i (alength steps))
        (let [x (- (aget steps i) x0) by (long (Math/floor (aget steps (+ i 1)))) z (- (aget steps (+ i 2)) z0)]
          (when (and (<= min-y by top) (> x -2.0) (< x 18.0) (> z -2.0) (< z 18.0))
            (loop [bx (low (- x 1.6) 0)]
              (when (<= bx (high (+ x 1.6) 15))
                (loop [bz (low (- z 1.6) 0)]
                  (when (<= bz (high (+ z 1.6) 15))
                    (let [dx (- (+ bx 0.5) x) dz (- (+ bz 0.5) z)]
                      (when (< (+ (* dx dx) (* dz dz)) 2.4) (put! out (spot bx by bz) MOSS)))
                    (recur (inc bz))))
                (recur (inc bx))))))
        (recur (+ i 3))))))

(def ^:private ^:const knot-top "How far a knot's ground lies over its point. The branches come in underneath." 6)

;; A knot: branches meet and spread into level ground, thick in the middle.
(deftype Knot [^long h ^double x ^double y ^double z ^double r ^doubles box]
  Shape
  (touches [_ x0 z0] (near-chunk? box x0 z0))
  (draw [_ out x0 z0]
    (let [ground (+ knot-top (long (Math/floor y)))
          salt   (* 60.0 (pick h 21))]
      (dotimes [bx 16]
        (dotimes [bz 16]
          (let [dx (- (+ bx x0 0.5) x) dz (- (+ bz z0 0.5) z)
                q  (+ (/ (Math/sqrt (+ (* dx dx) (* dz dz))) r)
                      (* 0.4 (- (noise (+ salt (/ dx 5.0)) (+ salt (/ dz 5.0))) 0.5)))]
            (when (< q 1.0)
              (let [deep   (long (+ 3.0 (* (- 1.0 q) 13.0)))
                    ;; level in the middle, falling away at the rim to meet the branches
                    ground (- ground (long (* 14.0 (max 0.0 (- q 0.5)))))]
                (loop [d 0]
                  (when (< d deep)
                    (let [by (- ground d)]
                      (when (<= min-y by top)
                        (put! out (spot bx by bz)
                              (cond (zero? d)                                             MOSS
                                    (< (noise (/ (+ dx dz) 1.6) (+ 90.0 (/ d 5.0))) 0.35) BARK-DARK
                                    :else                                                 BARK))))
                    (recur (inc d))))))))))))

;; --- cells ----------------------------------------------------------------

(deftype Cell [^long i ^long j ^long k ^long h ^double x ^double y ^double z])

(defn- cell-at ^Cell [^long seed ^long i ^long j ^long k]
  (let [h     (mix (+ seed (hash3 i (Math/floorMod j (long cells-high)) k)))
        place (fn ^double [^long c ^long n] (* cell-size (+ c 0.15 (* 0.7 (pick h n)))))]
    (Cell. i j k h (place i 0) (place j 1) (place k 2))))

(defn- distance ^double [^Cell a ^Cell b]
  (let [x (- (.x a) (.x b)) y (- (.y a) (.y b)) z (- (.z a) (.z b))]
    (Math/sqrt (+ (* x x) (* y y) (* z z)))))

(def ^:private around
  (vec (for [i [-1 0 1] j [-1 0 1] k [-1 0 1] :when (not= 0 i j k)
             :when (not (and (= 0 i) (= 0 j) (= 0 k)))]
         [i j k])))

(defn- onward? "Half of all directions: each is onward or its opposite is." [[i j k]]
  (pos? (long (first (remove #(zero? (long %)) [i k j])))))

(defn- chosen
  "The neighbours a cell reaches for, as offsets: the two nearest or, one time in three, the three nearest.
  One of them must lead onward. That way no few leaves can join only each other and drift apart from the tree."
  [seed ^Cell c]
  (let [n       (if (< (pick (.h c) 3) 0.35) 3 2)
        nearest (sort-by (fn [[i j k]] (distance c (cell-at seed (+ (.i c) (long i)) (+ (.j c) (long j)) (+ (.k c) (long k)))))
                         around)
        some-of (set (take n nearest))]
    (if (some onward? some-of) some-of (conj some-of (first (filter onward? nearest))))))

(defn- step ^Cell [seed ^Cell c [i j k]]
  (cell-at seed (+ (.i c) (long i)) (+ (.j c) (long j)) (+ (.k c) (long k))))

(defn- back [[i j k]] [(- (long i)) (- (long j)) (- (long k))])

(defn- joined "Every neighbour a cell is joined to, by its own reaching or theirs." [seed choices ^Cell c]
  (let [mine (choices c)]
    (filterv (fn [o] (or (mine o) (contains? (choices (step seed c o)) (back o)))) around)))

(defn- upward? "Whether a branch belongs to this end of it. Each has one owner, so it is drawn once." [[i j k]]
  (pos? (long (first (remove #(zero? (long %)) [j i k])))))

(defn- box-of "The box round some points, with room to spare." ^doubles [^doubles xs ^doubles ys ^doubles zs ^double spare]
  (let [lo (fn [^doubles a] (- (double (areduce a i m Double/MAX_VALUE (min m (aget a i)))) spare))
        hi (fn [^doubles a] (+ (double (areduce a i m (- Double/MAX_VALUE) (max m (aget a i)))) spare))]
    (double-array [(lo xs) (lo ys) (lo zs) (hi xs) (hi ys) (hi zs)])))

(defn- branch "A winding branch from one point to another." [^long h ^Cell a ^Cell b great?]
  (let [span   (distance a b)
        n      (inc (long (/ span (if great? 1.6 0.8))))
        r0     (if great? 6.0 (+ 2.2 (* 1.8 (pick h 0))))
        bend   (fn ^double [^long i] (* (- (pick h i) 0.5) span 0.55))
        xs     (double-array (inc n)) ys (double-array (inc n)) zs (double-array (inc n)) rs (double-array (inc n))
        curve! (fn [^doubles out p q w1 w2 wind]
                 (let [p (double p) q (double q) w1 (double w1) w2 (double w2)]
                   (dotimes [i (inc n)]
                     (let [t (/ (double i) n) u (- 1.0 t)]
                       (aset out i (+ p (* (- q p) t) (* 3.0 u u t w1) (* 3.0 u t t w2) (double (wind t))))))))
        still  (fn [_] 0.0)
        winds  (fn [turn] (if great? (fn [t] (* 12.0 (Math/sin (* (double t) Math/PI)) (double (turn (* 9.0 (double t)))))) still))]
    (curve! xs (.x a) (.x b) (bend 1) (bend 4) (winds #(Math/cos (double %))))
    (curve! ys (.y a) (.y b) (bend 2) (bend 5) still)
    (curve! zs (.z a) (.z b) (bend 3) (bend 6) (winds #(Math/sin (double %))))
    (dotimes [i (inc n)]
      (aset rs i (* r0 (+ 1.0 (* 0.7 (Math/abs (- (/ (double i) n) 0.5)))))))
    (let [steps (loop [i 1 turn (* 6.28 (pick h 7)) out (transient [])]
                  (if (> i n)
                    (double-array (persistent! out))
                    (let [dx   (- (aget xs i) (aget xs (dec i)))
                          dy   (Math/abs (- (aget ys i) (aget ys (dec i))))
                          dz   (- (aget zs i) (aget zs (dec i)))
                          flat (Math/sqrt (+ (* dx dx) (* dz dz)))
                          out-at (+ (aget rs i) 0.8)]
                      (if (< dy (* 0.6 flat))
                        (recur (inc i) turn out)
                        (let [turn (+ turn (/ (* 1.4 dy) out-at))]
                          (recur (inc i) turn
                                 (-> out
                                     (conj! (+ (aget xs i) (* out-at (Math/cos turn))))
                                     (conj! (aget ys i))
                                     (conj! (+ (aget zs i) (* out-at (Math/sin turn)))))))))))]
      (Branch. xs ys zs rs steps (box-of xs ys zs (+ 4.0 (* 1.4 r0)))))))

(defn- leaf [^Cell c]
  (let [h     (.h c)
        yaw   (* 2.0 Math/PI (pick h 4))
        pitch (* 1.35 (- (+ (pick h 5) (pick h 6)) 1.0))
        roll  (* 0.9 (- (+ (pick h 7) (pick h 8)) 1.0))
        ax    (* (Math/cos yaw) (Math/cos pitch)) ay (Math/sin pitch) az (* (Math/sin yaw) (Math/cos pitch))
        ;; across, before it rolls: level, and square to the leaf
        px    (- (Math/sin yaw)) pz (Math/cos yaw)
        ;; its upper face, before it rolls
        qx    (- (* pz ay))
        qy    (- (* pz ax) (* px az))
        qz    (* px ay)
        ;; upper faces point up
        flip  (if (neg? qy) -1.0 1.0)
        qx    (* qx flip) qy (* qy flip) qz (* qz flip)
        cr    (Math/cos roll) sr (Math/sin roll)
        sx    (+ (* px cr) (* qx sr)) sy (* qy sr) sz (+ (* pz cr) (* qz sr))
        ux    (- (* qx cr) (* px sr)) uy (* qy cr) uz (- (* qz cr) (* pz sr))
        len   (+ 40.0 (* 58.0 (Math/pow (pick h 9) 1.6)))
        wide  (* len (+ 0.27 (* 0.12 (pick h 10))))
        droop (* (- (pick h 11) 0.3) len 0.35)
        rim   (for [t [0.0 0.2 0.4 0.6 0.8 1.0] v [-1.0 0.0 1.0]
                    :let [t (double t) v (double v) a (* (- t 0.12) len) s (* v wide)
                          u (- (* v v wide 0.5) (* t t droop))]]
                [(+ (.x c) (* ax a) (* sx s) (* ux u)) (+ (.y c) (* ay a) (* sy s) (* uy u)) (+ (.z c) (* az a) (* sz s) (* uz u))])
        axis  (fn [i] (double-array (map #(nth % i) rim)))]
    (Leaf. h (.x c) (.y c) (.z c) ax ay az sx sy sz ux uy uz len wide droop (box-of (axis 0) (axis 1) (axis 2) 9.0))))

(defn- knot [^Cell c]
  (let [r (+ 15.0 (* 7.0 (pick (.h c) 12)))]
    (Knot. (.h c) (.x c) (.y c) (.z c) r
           (box-of (double-array [(.x c)]) (double-array [(.y c)]) (double-array [(.z c)]) (* 1.25 r)))))

(def ^:private ^:const many "Branches enough to make a knot." 5)

(defn- great "The cell a great branch climbs to, for the few that have one." [seed ^Cell c]
  (let [h (.h c)]
    (when (< (pick h 13) 0.05)
      (step seed c [(- (long (* 3.0 (pick h 14))) 1) 3 (- (long (* 3.0 (pick h 15))) 1)]))))

(defn- grow "What a cell holds: its leaf or its knot, and the branches it owns." [seed choices ^Cell c]
  (let [joins (joined seed choices c)]
    {:cell   c
     :joins  joins
     :knot?  (>= (count joins) many)
     :shapes (-> [(if (>= (count joins) many) (knot c) (leaf c))]
                 (into (map (fn [[i j k :as o]]
                              (branch (mix (+ (.h c) (hash3 i j k))) c (step seed c o) false)))
                       (filter upward? joins))
                 (into (map (fn [up] (branch (mix (+ (.h c) 99)) c up true)))
                       (some-> (great seed c) list)))}))

;; --- chunks ---------------------------------------------------------------

(defn- remember "f, remembering its answers for a while. Two threads may both work one out; they agree." [f]
  (let [seen (ConcurrentHashMap.)]
    (fn [k]
      (or (.get seen k)
          (let [v (f k)]
            (when (> (.size seen) 20000) (.clear seen))
            (.put seen k v)
            v)))))

(defn tree "Everything that grows from one seed: a function from a cell's [i j k] to what it holds." [^long seed]
  (let [picks   (remember (fn [[i j k]] (chosen seed (cell-at seed i j k))))
        choices (fn [^Cell c] (picks [(.i c) (.j c) (.k c)]))]
    (remember (fn [[i j k]] (grow seed choices (cell-at seed i j k))))))

(def ^:private reach "How far, in blocks, a shape may lie from its own cell." 176)

(defn- cells-near [^long from ^long spare]
  (range (Math/floorDiv (- from spare) (long cell-size)) (inc (Math/floorDiv (+ from 15 spare) (long cell-size)))))

(defn fill
  "One chunk, as an array of materials: the lowest layer first, then by z, then by x."
  (^bytes [tree chunk-x chunk-z] (fill tree chunk-x chunk-z reach))
  (^bytes [tree chunk-x chunk-z spare]
   (let [x0   (* 16 (long chunk-x)) z0 (* 16 (long chunk-z))
         out  (byte-array (* 256 height))
         rows (range (- (Math/floorDiv (long min-y) (long cell-size)) 4)
                     (+ (Math/floorDiv (long min-y) (long cell-size)) cells-high 2))]
     (doseq [i (cells-near x0 spare) k (cells-near z0 spare) j rows
             ^Shape shape (:shapes (tree [i j k]))
             :when (.touches shape x0 z0)]
       (.draw shape out x0 z0))
     out)))

(defn material "What is at a block, given its chunk's array." ^long [^bytes chunk ^long x ^long y ^long z]
  (if (<= min-y y top) (long (aget chunk (spot (bit-and x 15) y (bit-and z 15)))) AIR))

(defn- clear? "Whether someone fits, standing on this block." [chunk x y z]
  (and (pos? (material chunk x y z))
       (every? #(zero? (material chunk x (+ (long y) (long %)) z)) [1 2 3])))

(defn landing "The highest place to stand in a column, at or under y, or failing that above it." [tree x y z]
  (let [x (long x) y (long y) z (long z)
        chunk (fill tree (Math/floorDiv x 16) (Math/floorDiv z 16))]
    (first (filter #(clear? chunk x % z) (concat (range (min y (- top 3)) (dec min-y) -1) (range y (- top 3)))))))

(defn- looking "The material at any block near by, from chunks filled as they are needed." [tree]
  (let [chunks (remember (fn [[a b]] (fill tree a b)))]
    (fn [x y z] (material (chunks [(Math/floorDiv (long x) 16) (Math/floorDiv (long z) 16)]) x y z))))

(defn- open-ground? "Whether a block is level moss for two blocks round, with nothing standing on it." [at x y z]
  (every? (fn [[a b]] (let [x (+ (long x) (long a)) z (+ (long z) (long b))]
                        (and (= MOSS (at x y z)) (every? #(zero? (long (at x (+ (long y) (long %)) z))) [1 2 3 4]))))
          (for [a (range -2 3) b (range -2 3)] [a b])))

(defn- furthest-view "The way to face from a block to see furthest, in degrees as Minecraft counts them." [at x y z]
  (let [reach (fn [turn]
                (let [r (Math/toRadians (double turn)) dx (- (Math/sin r)) dz (Math/cos r)]
                  (count (take-while (fn [d] (zero? (long (at (Math/floor (+ (long x) 0.5 (* dx (long d)))) (+ (long y) 2) (Math/floor (+ (long z) 0.5 (* dz (long d))))))))
                                     (range 1 64)))))]
    (apply max-key reach (range 0 360 15))))

(defn home
  "Where to arrive: a block to stand on and the way to face, as {:at [x y z] :facing degrees}.
  It is on open ground, on the nearest knot to the middle of the world that has some."
  [tree]
  (let [at (looking tree)]
    (first
     (for [ring  (range 12)
           i     (range (- (long ring)) (inc (long ring)))
           k     (range (- (long ring)) (inc (long ring)))
           :when (= ring (max (Math/abs (long i)) (Math/abs (long k))))
           j     [0 -1 1 -2]
           :let  [{:keys [knot? ^Cell cell]} (tree [i j k])]
           :when knot?
           :let  [y (+ knot-top (long (Math/floor (.y cell))))]
           [a b] (sort-by (fn [[a b]] (+ (* (long a) (long a)) (* (long b) (long b)))) (for [a (range -9 10) b (range -9 10)] [a b]))
           :let  [x (+ (long (Math/floor (.x cell))) (long a)) z (+ (long (Math/floor (.z cell))) (long b))]
           :when (open-ground? at x y z)]
       {:at [x y z] :facing (furthest-view at x y z)}))))
