(ns gloamroot.data
  "A block's memory as text: one EDN map in the world save.

  Commands, structures and other people's worlds can put anything there, and a block that throws while it ticks
  takes the whole world down each time it loads. So nothing gets in that the rules could not have written."
  (:refer-clojure :exclude [read])
  (:require [clojure.edn :as edn]
            [gloamroot.rules :as rules]))

(defn write [data]
  (binding [*print-length* nil *print-level* nil *print-namespace-maps* false]
    (pr-str data)))

(defn- amount? [n] (and (int? n) (<= 0 (long n) 1000000000)))
(defn- three? [ok? v] (and (vector? v) (= 3 (count v)) (every? ok? v)))
(defn- place? [v] (three? #(and (int? %) (<= -30000000 (long %) 30000000)) v))
(defn- direction? [v] (and (three? number? v) (< 0.99 (double (reduce + (map #(* (double %) (double %)) v))) 1.01)))
(defn- item? [s] (and (string? s) (some? (re-matches #"[a-z0-9_.-]+:[a-z0-9_./-]+" s))))

(defn- fitting? [v] (contains? rules/fittings v))
(defn- shot? [v] (and (map? v) (direction? (:dir v)) (nat-int? (:born v)) (amount? (:bitten v 0))
                      ;; Only what bites can have bitten, and somebody answers for it.
                      (if (contains? v :fitted)
                        (and (fitting? (:fitted v)) (or (not (contains? v :owner)) (uuid? (:owner v))))
                        (not-any? #(contains? v %) [:bitten :owner]))))

(defn- swept? "An item, where it lay as seen from the block, and the way to where it went." [v]
  (and (vector? v) (= 3 (count v)) (item? (v 0)) (three? #(and (number? %) (< -32.0 (double %) 32.0)) (v 1)) (three? #{-1 0 1} (v 2))))

(def ^:private checks
  {:mana    amount?
   :burn    amount?
   :rest    amount?
   :since   nat-int?
   :search  amount?
   :chew    amount?
   :digest  amount?
   :repeats amount?
   :streak  #(and (amount? %) (< (long %) (count (get-in rules/kinds [:supperbell :tastes]))))
   :foods   #(and (vector? %) (<= (count %) 6) (every? item? %))
   :link    place?
   :aim     direction?
   :shot    shot?
   :fitted  fitting?
   :exact   boolean?
   :owner   uuid?
   :hit     #(and (shot? %) (contains? #{0 1 2 3 4} (:lit %)))
   ;; Four from a plus, and four more if it was turned while they flew.
   :shots   #(and (vector? %) (<= 1 (count %) 8) (every? shot? %))
   :turned  boolean?
   :snipped boolean?
   :mode    #{:except :any}
   :swung   nat-int?
   :fired   nat-int?
   :fed     #(and (map? %) (<= (count %) 8) (every? place? (keys %)) (every? nat-int? (vals %)))
   :swept   #(and (map? %) (nat-int? (:born %)) (vector? (:things %)) (<= 1 (count (:things %)) 5) (every? swept? (:things %)))})

(defn- sound? [data]
  (and (map? data)
       (every? (fn [[k ok?]] (or (not (contains? data k)) (ok? (get data k)))) checks)
       ;; It chews on the last thing it remembers eating.
       (or (zero? (long (:chew data 0))) (some? (seq (:foods data))))))

(defn- parse [text]
  (try (edn/read-string text)
       (catch RuntimeException _ nil)
       ;; Brackets nested thousands deep.
       (catch StackOverflowError _ nil)))

(defn read
  "The memory of a block of that kind, or nil if it makes no sense."
  [kind text]
  (let [data (parse text)]
    (when (sound? data)
      (cond-> (select-keys data (keys checks))
        ;; Reading copes with deeper nesting than writing does, so keep only what is known within a burst as well.
        (:shot data)  (update :shot select-keys [:dir :born :fitted :bitten :owner])
        (:hit data)   (update :hit select-keys [:dir :born :lit])
        (:swept data) (update :swept select-keys [:born :things])
        (:shots data) (update :shots (partial mapv #(select-keys % [:dir :born])))
        (:mana data) (update :mana min (get-in rules/kinds [kind :cap] 0))))))
