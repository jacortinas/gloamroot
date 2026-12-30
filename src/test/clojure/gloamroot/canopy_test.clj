(ns gloamroot.canopy-test
  (:require [clojure.test :refer [deftest is testing]]
            [gloamroot.canopy :as canopy])
  (:import (java.util ArrayDeque Arrays)))

(def seeds [1 42 -7731])

(defn- region "Chunks -n to n each way, as a map from [x z] to its array." [tree n]
  (into {} (pmap (fn [at] [at (apply canopy/fill tree at)])
                 (for [x (range (- n) (inc n)) z (range (- n) (inc n))] [x z]))))

(deftest any-chunk-any-time
  (testing "a chunk is the same whoever asks, and whatever was asked for before it"
    (doseq [seed seeds]
      (let [used (canopy/tree seed)]
        (region used 2)
        (is (Arrays/equals (canopy/fill used 3 -5) (canopy/fill (canopy/tree seed) 3 -5))))))
  (testing "another seed is another tree"
    (is (not (Arrays/equals (canopy/fill (canopy/tree 1) 0 0) (canopy/fill (canopy/tree 2) 0 0))))))

(deftest no-seams
  (testing "looking further for shapes never finds one that was missed, so none is cut off at a chunk's edge"
    (doseq [seed seeds, [x z] [[0 0] [7 -3] [-12 9] [100 100]]]
      (let [tree (canopy/tree seed)]
        (is (Arrays/equals (canopy/fill tree x z) (canopy/fill tree x z 400)))))))

(deftest the-land-repeats-upwards
  (testing "what is cut off at the top goes on at the bottom"
    (doseq [seed seeds]
      (let [tree (canopy/tree seed)
            same (fn [[i j k]] (map (juxt :knot? :joins) [(tree [i j k]) (tree [i (+ j canopy/cells-high) k])]))]
        (doseq [at (for [i [0 5] j [-4 0 3] k [-2 1]] [i j k])]
          (is (apply = (same at))))))))

(defn- adrift
  "Groups of cells that are joined to each other and nothing else, looking from every cell within n of the middle.
  A group counts as part of the tree once it has reached 400 cells."
  [tree n]
  (let [next (fn [[i j k :as at]] (map (fn [[a b c]] [(+ i a) (mod (+ j b) canopy/cells-high) (+ k c)]) (:joins (tree at))))]
    (loop [left (set (for [i (range (- n) n) j (range canopy/cells-high) k (range (- n) n)] [i j k])) found []]
      (if-let [start (first left)]
        (let [group (loop [seen #{start} edge [start]]
                      (if (and (seq edge) (< (count seen) 400))
                        (let [more (into #{} (comp (mapcat next) (remove seen)) edge)] (recur (into seen more) more))
                        seen))]
          (recur (reduce disj left group) (if (< (count group) 400) (conj found group) found)))
        found))))

(deftest nothing-drifts-apart
  (doseq [seed seeds]
    (is (empty? (adrift (canopy/tree seed) 7)) "every leaf is joined to the tree")))

(defn- counts [chunks]
  (let [tally (long-array 8)]
    (doseq [^bytes chunk (vals chunks)] (dotimes [i (alength chunk)] (let [m (aget chunk i)] (aset tally m (inc (aget tally m))))))
    (vec tally)))

(deftest mostly-air
  (doseq [seed seeds]
    (let [tally  (counts (region (canopy/tree seed) 6))
          filled (- 1.0 (/ (double (tally canopy/AIR)) (reduce + tally)))]
      (println "canopy seed" seed "filled" (format "%.3f" filled) tally)
      (is (< 0.02 filled 0.12))
      (is (every? pos? (take 7 tally)) "every material turns up"))))

(defn- walk
  "Where someone on foot can get to from a block: a step up of one, down by up to three, no jumping gaps."
  [chunks [x y z]]
  (let [at    (fn [x y z] (if-let [c (chunks [(Math/floorDiv (long x) 16) (Math/floorDiv (long z) 16)])] (canopy/material c x y z) 0))
        ok?   (fn [x y z] (and (pos? (at x y z)) (zero? (at x (+ y 1) z)) (zero? (at x (+ y 2) z))))
        seen  (java.util.HashSet.)
        queue (ArrayDeque.)]
    (.add seen [x y z]) (.add queue [x y z])
    (while (not (.isEmpty queue))
      (let [[x y z] (.poll queue)]
        (doseq [[dx dz] [[1 0] [-1 0] [0 1] [0 -1]]
                :let [x (+ x dx) z (+ z dz) to (first (filter #(ok? x % z) (range (+ y 1) (- y 4) -1)))]
                :when to]
          (when (.add seen [x to z]) (.add queue [x to z])))))
    seen))

(deftest somewhere-to-arrive
  (doseq [seed seeds]
    (let [tree    (canopy/tree seed)
          [x y z] (:at (canopy/home tree))
          near    (into {} (pmap (fn [at] [at (apply canopy/fill tree at)])
                                 (for [a (range -7 8) b (range -7 8)] [(+ a (Math/floorDiv (long x) 16)) (+ b (Math/floorDiv (long z) 16))])))
          walked  (walk near [x y z])
          ys      (map second walked)]
      (println "canopy seed" seed "home" [x y z] "walkable from there" (count walked) "blocks, from y" (reduce min ys) "to" (reduce max ys))
      (is (= canopy/MOSS (canopy/material (near [(Math/floorDiv (long x) 16) (Math/floorDiv (long z) 16)]) x y z)))
      (is (> (count walked) 1500) "there is a good walk from the knot")
      (is (> (- (reduce max ys) (reduce min ys)) 40) "which goes up and down a long way"))))

(deftest quick-enough
  (let [tree (canopy/tree 5)]
    (dotimes [i 60] (canopy/fill tree i 0))
    (let [start (System/nanoTime)]
      (dotimes [i 100] (canopy/fill tree (mod i 10) (+ 40 (quot i 10))))
      (let [ms (/ (- (System/nanoTime) start) 1e8)]
        (println "canopy: one chunk takes" (format "%.2f" ms) "ms")
        (is (< ms 40.0))))))
