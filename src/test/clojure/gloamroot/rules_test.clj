(ns gloamroot.rules-test
  (:require [clojure.test :refer [deftest is testing]]
            [gloamroot.data :as data]
            [gloamroot.rules :as rules]))

(def coal {:id 7 :burn 1600})
(def link {:pos [0 0 0] :mana 0 :room 10000})

(defn- amount [effects tag] (reduce + (keep (fn [[e _ n]] (when (= e tag) n)) effects)))

(defn- steps
  "Runs a plant for n beats with the same senses. Returns its state."
  [kind state senses n]
  (nth (iterate #(first (rules/step kind % senses)) state) n))

(deftest emberbell-burns-fuel
  (let [[state effects] (rules/step :emberbell {} {:fuel [coal]})]
    (is (= [[:eat 7]] effects))
    (is (= 800 (:burn state)) "half as long as in a furnace")
    (testing "one piece at a time"
      (is (= [] (second (rules/step :emberbell state {:fuel [coal]})))))
    (testing "and coal is worth 1200 mana"
      (is (= 1200 (loop [state state, given 0, n 0]
                    (if (= n 100)
                      given
                      (let [[state effects] (rules/step :emberbell state {:link link})]
                        (recur state (+ given (amount effects :give)) (inc n)))))))))
  (testing "it rests between pieces"
    (is (= [[] [] [] [:eat]]
           (->> (iterate (fn [[state]] (rules/step :emberbell state {:fuel [coal]})) [{:rest 4} []])
                rest (take 4) (mapv (comp #(mapv first %) second))))))
  (testing "it will not start one while full"
    (is (= [] (second (rules/step :emberbell {:mana 300} {:fuel [coal]})))))
  (testing "but what is already burning is lost if it has nowhere to go"
    (is (= 300 (rules/mana (steps :emberbell {:burn 800} {} 79))))))

(defn- meals
  "The ticks on which an Emberbell eats, with fuel always there. It steps when it is due, and whenever it could eat."
  [burn ticks]
  (loop [now 0, state {}, eaten []]
    (if (= now ticks)
      eaten
      (let [due?            (rules/due? :emberbell state now 7)
            [state effects] (if (or due? (rules/alert? :emberbell state))
                              (rules/step :emberbell state {:fuel [{:id 1 :burn burn}] :link link :now now :between? (not due?)})
                              [state []])]
        (recur (inc now) state (cond-> eaten (some #(= :eat (first %)) effects) (conj now)))))))

(deftest an-emberbell-keeps-time-like-botanias
  (is (= [0 840 1680] (meals 1600 2000)) "coal: half of its 1600 ticks, and 40 to rest")
  (is (= [0 65 130] (meals 50 180)) "even if it goes out in the middle of a beat"))

(deftest a-caster-fires-only-at-something-with-room
  (let [ready {:mana 200 :aim [0 0 1]}
        fire  #(second (rules/step :strandcaster %1 {:target %2 :now 50}))]
    (is (= [[:fire [0 0 1]]] (fire ready {:pos [0 0 5] :room 160 :load 160})))
    (is (= [] (fire ready {:pos [0 0 5] :room 159 :load 160})) "it waits until all of it would fit")
    (is (= [[:fire [0 0 1]]] (fire ready {:pos [0 0 15] :room 80 :load 80})) "of what would still arrive, that is")
    (is (= [0.0 0.0 -1.0] (-> (rules/step :strandcaster {:mana 160} {:target {:room 160 :load 160} :now 50}) first :shot :dir)) "north, if never aimed")
    (is (= [] (fire ready {:pos [0 0 5] :room 0 :load 160})))
    (testing "but as in Botania, a pool or another caster need only be less than full, or a ring of casters would stand still"
      (doseq [role [:pool :spreader]]
        (is (= [1 0] (map #(count (fire ready {:pos [0 0 5] :role role :room % :load 160})) [1 0])) (str role))))
    (is (= [] (fire ready nil)))
    (is (= [] (fire (assoc ready :mana 159) {:pos [0 0 5] :room 160 :load 160})))
    (is (= [] (fire (assoc ready :shot {:dir [0 0 1] :born 40}) {:pos [0 0 5] :room 160 :load 160})) "one in the air at a time")
    (is (= {:mana 40 :aim [0 0 1] :shot {:dir [0 0 1] :born 50} :fired 50}
           (first (rules/step :strandcaster ready {:target {:pos [0 0 5] :room 160 :load 160} :now 50}))))))

(deftest a-caster-drinks-from-a-pool-it-touches
  (let [sip (fn [state pool target] (rules/step :strandcaster state {:tap {:pos [1 0 0] :mana pool} :target target :now 50}))
        far {:pos [0 0 5] :room 9000 :load 160}]
    (is (= [{:mana 160} [[:take [1 0 0] 160]]] (sip {} 5000 far)) "a burst's worth each beat")
    (is (= [{:mana 30} [[:take [1 0 0] 30]]] (sip {} 30 far)) "no more than there is")
    (is (= [{:mana 1000} [[:take [1 0 0] 5]]] (sip {:mana 995} 5000 (assoc far :room 0))) "nor than it holds")
    (is (= [{} []] (sip {} 5000 nil)) "badly aimed, it drains nothing")
    (is (= [[:fire [0 0 1]] [:take [1 0 0] 160]] (second (sip {:mana 200 :aim [0 0 1]} 5000 far))) "it can do both at once")))

(deftest a-forkthorn-shares-out
  (let [[e s w n :as arms] (rules/arms {})
        at    (fn [dir pos & {:as more}] (merge {:dir dir :pos pos :room 100 :load 40} more))
        all   (mapv at arms [[5 0 0] [0 0 5] [-5 0 0] [0 0 -5]])
        fires (fn [state targets & [roll]] (set (map second (second (rules/step :forkthorn state {:targets targets :now 1000 :roll (or roll 0.0)})))))]
    (is (= (set arms) (fires {:mana 160} all)) "a gold burst is one for each way")
    (is (= #{e} (fires {:mana 40} all 0.0)))
    (is (= #{n} (fires {:mana 40} all 0.9)) "a poor one does not always serve the same way first")
    (is (= #{e n} (fires {:mana 640} [(all 0) (assoc (all 1) :room 39) (assoc (all 2) :back? true) (all 3)]))
        "not at what is too full, nor at a caster that is aimed at it")
    (is (= #{s w n} (fires (rules/fed {:mana 640} [5 0 0] 500) all)) "nor at what has just fed it")
    (is (= (set arms) (fires (rules/fed {:mana 640} [5 0 0] 100) all)) "until it forgets")
    (let [[state _] (rules/step :forkthorn {:mana 640} {:targets all :now 1000 :roll 0.0})]
      (is (= 480 (:mana state)))
      (is (= [] (rules/free-arms :forkthorn state)) "one in the air each way")
      (is (= [s] (rules/free-arms :forkthorn (rules/spent state {:dir s :born 1000}))))
      (is (= 4 (count (rules/free-arms :forkthorn (assoc state :turned true)))) "turned, all four ways are new")
      (is (nil? (:shots (reduce rules/spent state (:shots state))))))
    (doseq [dir (concat arms (rules/arms {:turned true}))]
      (is (< 0.999999 (reduce + (map * dir dir)) 1.000001)))
    (is (= 8 (count (:fed (reduce #(rules/fed %1 [%2 0 0] 900) {} (range 30))))) "it does not remember everybody")))


(deftest a-bite-costs-mana
  (let [shot {:dir [0 0 1] :born 50 :fitted :gnawthorn}
        cuts (take-while #(rules/bites? :strandcaster % 10) (iterate rules/bitten shot))]
    (is (= shot (-> (rules/step :strandcaster {:mana 160 :aim [0 0 1] :fitted :gnawthorn} {:target {:room 160 :load 160} :now 50}) first :shot)))
    (is (= 6 (count cuts)) "six blocks for 160 mana")
    (is (= 88 (rules/carried :strandcaster (nth (iterate rules/bitten shot) 3) 10)))
    (is (= 0 (rules/carried :strandcaster (assoc shot :bitten 150) 62)) "what it loses on the way comes off as well")
    (is (not (rules/bites? :strandcaster (dissoc shot :fitted) 10)))
    (is (= 1 (count (take-while #(rules/bites? :copper_strandcaster % 10) (iterate rules/bitten shot)))) "bright copper manages one")))

(deftest a-click-changes-what-a-caster-wears
  (let [worn {:fitted :gnawthorn}]
    (is (= [[:gnawthorn] nil nil] (map #(apply rules/refit {} %) [[:gnawthorn false] [nil true] [nil false]])))
    (is (= [[nil] [nil] nil] (map #(apply rules/refit worn %) [[:gnawthorn false] [nil true] [nil false]])) "the same again takes it off, and so does an empty hand")))

(deftest a-foxglove-plants
  (let [plant (fn [mana seeds] (rules/step :foxglove {:mana mana} {:seeds seeds}))]
    (is (= [{:mana 4} [[:plant [[7 [1 2 3]]] 1]]] (plant 5 [[7 [1 2 3]]])))
    (is (= [{:mana 1} [[:plant [[7 [1 2 3]]] 0]]] (plant 1 [[7 [1 2 3]]])) "never its last drop")
    (is (= [{:mana 0} [[:plant [[7 [1 2 3]]] 0]]] (plant 0 [[7 [1 2 3]]])) "nor does it need any")
    (is (= [{:mana 5} []] (plant 5 [])))
    (is (= [[6 6] [8 6]] (map #(rules/plants :foxglove {:mana %}) [0 1])))
    (is (= [200 [[:take [1 1 1] 200]]] (update (rules/step :foxglove {} {:link {:pos [1 1 1] :mana 900 :room 0}}) 0 :mana)))))

(deftest a-burst-fades-with-distance
  (is (= [160 160 156 80 0 0] (map #(rules/burst-mana :strandcaster %) [0 59 60 79 99 500])))
  (is (= 99 (rules/burst-lifetime :strandcaster)))
  (testing "full strength for about 12 blocks, gone by about 20"
    (let [far #(- (nth (rules/burst-offset [0 0 1] %) 2) 0.5)]
      (is (< 12 (far 59) 13))
      (is (< 20 (far 99) 21)))))

(def far "How far a burst gets by that age, in blocks." #(- (nth (rules/burst-offset [0 0 1] %) 2) 0.5))
(def ages (range 4))

(deftest copper-is-the-weak-one
  (testing "a copper caster gets better with age"
    (let [casters (map #(rules/aged :copper_strandcaster %) ages)]
      (is (= [40 50 65 80] (map rules/burst-load casters)))
      (is (= [250 320 400 500] (map #(get-in rules/kinds [% :cap]) casters)) "up to half of gold's 1000")
      (doseq [kind casters]
        (is (= (rules/burst-load kind) (rules/burst-mana kind 29)) "full strength for six blocks")
        (is (< 6 (far 29) 7))
        (is (< 9 (far (rules/burst-lifetime kind)) 12) "and gone by about eleven"))))
  (testing "a copper caster fires as a gold one does"
    (is (= [{:mana 5 :shot {:dir [0.0 0.0 -1.0] :born 9} :fired 9} [[:fire [0.0 0.0 -1.0]]]]
           (rules/step :copper_strandcaster {:mana 45} {:target {:room 40 :load 40} :now 9})))
    (is (= [] (second (rules/step :copper_strandcaster_3 {:mana 79} {:target {:room 80 :load 80} :now 9}))))))

(deftest a-rainbell-keeps-time
  (is (= 10 (count (filter #(rules/due? :rainbell {} % 3) (range 60)))) "every 6 ticks"))

(deftest a-direction-has-length-one
  (let [d (rules/direction [1 2 3] [4 6 3])]
    (is (= [0.6 0.8 0.0] d))
    (is (nil? (rules/direction [1 2 3] [1 2 3])))))

(deftest rainbell-needs-mana-to-rain
  (is (= [] (second (rules/step :rainbell {} {:crops [[2 0 2]]}))))
  (is (= [{:mana 190} [[:rain [2 0 2] 5] [:rain [3 0 2] 5]]] (rules/step :rainbell {:mana 200} {:crops [[2 0 2] [3 0 2]]})) "5 for each plant")
  (is (= [{:mana 1} [[:rain [2 0 2] 5]]] (rules/step :rainbell {:mana 6} {:crops [[2 0 2] [3 0 2]]})) "but never its last drop")
  (testing "a garden with nothing to grow costs nothing"
    (is (= 200 (:mana (first (rules/step :rainbell {:mana 200} {:crops [] :link (assoc link :mana 500)})))))))

(defn- dine
  "Feeds a Supperbell one dish after another. Returns the mana it made of each."
  [& dishes]
  (loop [state {} [[item value] & more :as left] dishes made []]
    (if (empty? left)
      made
      (let [before (rules/mana state)
            state  (first (rules/step :supperbell state {:food [{:id 1 :item item :count 1 :value value}]}))
            state  (assoc (steps :supperbell state {} value) :link nil)]
        (recur (assoc state :mana 0) more (conj made (- (rules/mana state) before)))))))

(deftest supperbell-likes-variety
  (is (= [1750] (dine ["bread" 5])))
  (is (= [4480] (dine ["steak" 8])))
  (is (= [1750 875 583] (dine ["bread" 5] ["bread" 5] ["bread" 5])) "the same dish again bores it")
  (is (= [1750 1750 1750 1750] (dine ["bread" 5] ["potato" 5] ["bread" 5] ["potato" 5])))
  (is (= [1750 1750 2275 2275] (dine ["bread" 5] ["potato" 5] ["rabbit" 5] ["bread" 5])))
  (is (= [1750 1750 2275 2625 2800 2975 3062 3150] (apply dine (map #(vector (str "dish" %) 5) (range 8))))
      "eight different dishes, up to 1.8 times as good")
  (is (= [10080] (dine ["feast" 20])) "nothing counts for more than 12 points")
  (is (= 18144 (get-in rules/kinds [:supperbell :cap]) (long (* 12 12 70 1.8))) "it can hold the best meal"))

(deftest supperbell-has-no-manners
  (let [bread {:id 1 :item "bread" :count 3 :value 5}
        cake  {:id 2 :item "cake" :count 1 :value 2}
        [state effects] (rules/step :supperbell {} {:food [bread cake]})]
    (is (= [[:swallow 1 3] [:spoil 2 1]] effects) "a whole stack is one meal, and the rest is ruined")
    (is (= [[:munch "bread"] [:spoil 2 1]] (second (rules/step :supperbell state {:food [cake]}))) "so is anything thrown in while it chews")
    (testing "it eats again the moment it is done, and passes its mana on"
      (let [[state effects] (rules/step :supperbell (steps :supperbell state {} 4) {:food [cake] :link (assoc link :room 1000)})]
        (is (= [[:burp -1] [:swallow 2 1] [:give [0 0 0] 1000]] effects))
        (is (= 750 (:mana state)))))))

(def oven {:pos [1 0 0] :lit 0 :cook 0 :total 200 :burn 200})

(deftest hearthbell-keeps-furnaces-going
  (let [stoke (fn [mana & furnaces] (rules/step :hearthbell {:mana mana} {:furnaces furnaces :roll 0.0}))]
    (is (= [{:mana 144} [[:stoke [1 0 0] 200 5]]] (stoke 300 oven)))
    (is (= [{:mana 295} [[:stoke [1 0 0] 0 5]]] (stoke 300 (assoc oven :lit 120))) "one that burns is only hurried")
    (is (= [{:mana 139} [[:stoke [1 0 0] 100 5]]] (stoke 300 (assoc oven :total 100 :burn 100))) "a smoker costs double")
    (is (= [{:mana 150} []] (stoke 150 oven)) "too poor to light it")
    (is (= [{:mana 300} []] (stoke 300)) "nothing to cook, nothing to pay")
    (is (= [{:mana 300} []] (stoke 300 (assoc oven :lit 120 :cook 198))) "the furnace finishes by itself")
    (is (= [:stoke [2 0 0] 200 5]
           (first (second (rules/step :hearthbell {:mana 160} {:furnaces [oven (assoc oven :pos [2 0 0])] :roll 0.6}))))
        "furnaces take turns")
    (is (= [{:mana 300} [[:take [0 0 0] 300]]] (rules/step :hearthbell {} {:link (assoc link :mana 5000)})))))

(defn- bake
  "Cooks n things in one furnace fed by nothing but mana. Returns [ticks mana]."
  [n]
  (loop [tick 0, bell {}, {:keys [lit cook]} oven, left n, spent 0]
    (if (zero? left)
      [tick spent]
      (let [[bell effects] (if (zero? (mod tick rules/beat))
                             (rules/step :hearthbell bell {:furnaces [(assoc oven :lit lit :cook cook)]
                                                           :link (assoc link :mana 9999) :roll 0.0})
                             [bell []])
            [_ _ burn hurry] (first (filter #(= :stoke (first %)) effects))
            lit   (max 0 (dec (+ lit (or burn 0))))
            cook  (+ 1 cook (or hurry 0))
            done? (>= cook 200)]
        (recur (inc tick) bell {:lit lit :cook (if done? 0 cook)} (if done? (dec left) left)
               (+ spent (amount effects :take)))))))

(deftest cooking-for-the-supperbell-pays
  (let [[ticks mana] (bake 8)]
    (is (< 1040 ticks 1120) "8 items in two thirds of the usual 1600 ticks")
    (is (< (/ mana 8) 220) "a baked potato costs far less than the 1750 it can make")))

(deftest a-pool-changes-what-lies-in-it
  (let [pool (fn [mana & items] (rules/step :stillpool {:mana mana} {:items items}))
        iron {:id 1 :count 5 :makes "dewsteel" :price 3000}
        rock {:id 2 :count 64 :makes "sand" :price 50}]
    (is (= [{:mana 1000} [[:infuse 1 "dewsteel" 3]]] (pool 10000 iron)) "as many as it can pay for")
    (is (= [{:mana 2999} [[:refuse 1]]] (pool 2999 iron)) "but never on credit")
    (is (= [{:mana 10000} []] (pool 10000)) "nothing to change, nothing to pay")
    (is (= [{:mana 9500} [[:infuse 2 "sand" 10]]] (pool 10000 rock)) "ten to a beat")
    (testing "something it cannot afford does not block something it can"
      (is (= [{:mana 0} [[:infuse 2 "sand" 10]]] (pool 500 iron rock))))
    (testing "it makes no more than there is room for"
      (is (= [{:mana 9900} [[:infuse 2 "sand" 2]]] (pool 10000 (assoc rock :room 2))))
      (is (= [{:mana 10000} []] (pool 10000 (assoc rock :room 0))) "and waits without complaint, as it is not the mana that is short")
      (is (= [{:mana 7000} [[:infuse 1 "dewsteel" 1]]] (pool 10000 (assoc rock :room 0) (assoc iron :count 1)))
          "nor does that hold up the rest"))
    (is (= [{:mana 10000} [[:spit]]] (rules/step :stillpool {:mana 10000} {:items [] :stuck? true})) "what it cannot change it does not keep")))

(deftest a-comparator-reads-a-pool
  (is (= [0 1 1 7 14 15] (map #(rules/signal :stillpool {:mana %}) [0 1 100000 500000 999999 1000000])) "any mana at all is at least 1")
  (is (= 7 (rules/signal :copper_basin {:mana 1000}))))

(deftest every-flower-has-an-area-to-show
  (doseq [[kind {:keys [role area]}] rules/kinds]
    (is (= (contains? #{:generator :consumer :gatherer :planter} role) (and (= 2 (count area)) (every? pos-int? area))) (str kind))))

(deftest a-broomsedge-takes-what-fits
  (let [sweep (fn [litter] (second (rules/step :broomsedge {} {:litter litter})))]
    (is (= [[:sweep [7 8 9]]] (sweep [7 8 9])) "all of it at once")
    (is (= [] (sweep []) (sweep nil)))))

(deftest stars-mean-enough-for-dewsteel
  (is (= #{:stillpool :copper_basin_3} (set (filter rules/deep? (keys rules/kinds)))))
  (is (every? #(= (rules/deep? %) (<= 3000 (long (get-in rules/kinds [% :cap])))) (filter #(= :pool (rules/role %)) (keys rules/kinds)))))

(deftest a-broomsedge-remembers-a-few-for-show
  (let [state (rules/swept {:mana 3} [10 -59 12] (repeat 9 ["minecraft:coal" [11.5 -58.75 12.0] [1 0 0]]) 77)]
    (is (= {:mana 3 :swept {:born 77 :things (vec (repeat 5 ["minecraft:coal" [1.5 0.25 0.0] [1 0 0]]))}} state))
    (is (= state (data/read :broomsedge (data/write state))))))

(deftest a-broomsedge-can-be-told-how
  (let [far (fn [state] (rules/area :broomsedge state))]
    (is (= [[6 6] [10 10] [1 1] [2 2]] (map far [{} {:mana 1} {:snipped true} {:snipped true :mana 1}])) "mana lets it reach further, shears less"))
  (is (= {:mana 6} (first (rules/step :broomsedge {:mana 7} {:litter [7 8]}))) "one each time it sweeps, however much")
  (is (= {:mana 7} (first (rules/step :broomsedge {:mana 7} {:litter nil}))) "and nothing while it waits")
  (testing "how long a thing must lie there, in ticks"
    (is (= [61 66 71] (map #(rules/patience :broomsedge % false) [nil :podzol :mycelium])))
    (is (= [5 10 15] (map #(rules/patience :broomsedge % true) [nil :podzol :mycelium])) "what a pool has made hardly has to wait")
    (is (= [60 65 70] (map #(rules/patience :emberbell % false) [nil :podzol :mycelium])) "what burns comes one tick before what sweeps")
    (is (= [1 6 11] (map #(rules/patience :supperbell % false) [nil :podzol :mycelium])))
    (is (= 60 (rules/patience :emberbell nil true))))
  (testing "item frames on a container"
    (is (= [true false true] (map #(apply rules/welcome? nil %) [[true true] [false true] [false false]])) "only what is shown")
    (is (= [false true true] (map #(apply rules/welcome? :except %) [[true true] [false true] [false false]])) "all but what is shown")
    (is (every? #(apply rules/welcome? :any %) [[true true] [false true] [false false]]))
    (is (= [nil :except :any nil] (take 4 (iterate rules/next-mode nil))) "the twig goes round them")))

(defn- play
  "A whole garden for n beats: n-coal pieces of coal, a bell, a caster, a pool `flight` ticks away and a rainbell."
  [n-coal flight n]
  (loop [n n, now 0, coal-left n-coal, bell {}, caster {:aim [0 0 1]}, pool 0, rain {}, spent 0]
    (if (zero? n)
      {:pool pool :spent spent
       :total (+ pool spent (rules/mana bell) (rules/mana caster) (rules/mana rain) (if (:shot caster) 160 0))}
      (let [born       (get-in caster [:shot :born])
            landed?    (and born (>= (- now born) flight))
            pool       (if landed? (+ pool (rules/burst-mana :strandcaster flight)) pool)
            caster     (if landed? (dissoc caster :shot) caster)
            [bell a]   (rules/step :emberbell bell {:fuel (if (pos? coal-left) [coal] [])
                                                    :link {:pos [0 0 0] :room (rules/room :strandcaster caster)}})
            caster     (update caster :mana (fnil + 0) (amount a :give))
            [caster _] (rules/step :strandcaster caster {:now now :target {:pos [0 0 9] :room (- 1000000 pool) :load (rules/burst-mana :strandcaster flight)}})
            [rain b]   (rules/step :rainbell rain {:crops [[2 0 2]] :link {:pos [0 0 9] :mana pool} :roll 0.0})]
        (recur (dec n) (+ now rules/beat)
               (- coal-left (count (filter #(= :eat (first %)) a)))
               bell caster (- pool (amount b :take)) rain
               (+ spent (* 5 (count (filter #(= :rain (first %)) b)))))))))

(deftest a-garden-neither-makes-nor-loses-mana
  (doseq [flight [5 30 59] coals [1 3]]
    (is (= (* 1200 coals) (:total (play coals flight 400))) (str coals " coal, " flight " ticks of flight"))))

(deftest a-caster-shows-what-came-in
  (is (= [0 0 1 2 3 4 4] (map #(rules/lights :strandcaster {:mana %}) [0 39 40 80 120 160 1000])))
  (let [up     [0.0 1.0 0.0]
        struck (fn [state dir now] (rules/struck state :strandcaster {:dir dir :load 40 :now now}))
        first  (struck {:mana 120} up 50)]
    (is (= {:dir up :born 50 :lit 2} (:hit first)) "two lights were there, and this is the third")
    (is (= first (struck first [1.0 0.0 0.0] 59)) "a second burst does not cut the first short")
    (is (= 60 (:born (:hit (struck first [1.0 0.0 0.0] 60)))))
    (is (= 10 (:born (:hit (struck first up 10)))) "nor does a clock that was set back stop it for good"))
  (is (every? (fn [now] (rules/due? :strandcaster {} (+ now (rules/next-beat :strandcaster now -77)) -77)) (range 40)))
  (is (= #{1 2 3 4 5 6 7 8 9 10} (set (map #(rules/next-beat :strandcaster % -77) (range 40))))))

(deftest a-shot-that-is-too-long-costs-mana
  (is (< (:total (play 3 80 400)) 3600)))

(deftest memory-survives-the-save
  (doseq [[kind state] {:forkthorn  {:mana 40 :turned true :swung 99 :fed {[1 -64 3] 77} :shots [{:dir [1.0 0.0 0.0] :born 5} {:dir [0.0 0.0 1.0] :born 9}]}
                        :strandcaster {:mana 40 :hit {:dir [0.0 1.0 0.0] :born 7 :lit 3}}
                        :copper_strandcaster {:fitted :gnawthorn :shot {:dir [0.0 1.0 0.0] :born 7 :fitted :gnawthorn :bitten 24}}
                        :foxglove {:mana 12 :exact true :link [1 2 3]}
                        :broomsedge {:mana 12 :snipped true :mode :except :swept {:born 7 :things [["minecraft:coal" [-5.5 0.2 3.25] [0 -1 0]]]}}}]
    (is (= state (data/read kind (data/write state)))))
  (let [state {:mana 120 :rest 2 :link [-3 64 12] :aim [0.6 0.8 0.0] :shot {:dir [0.6 0.8 0.0] :born 123456789012}}]
    (is (= state (data/read :strandcaster (data/write state))))
    (is (= {} (data/read :strandcaster "{}")))))

(deftest every-plant-can-reload-what-it-wrote
  (let [food     [{:id 1 :item "minecraft:bread" :count 1 :value 5}]
        far-link (assoc link :pos [-30 64 12])
        senses   {:fuel [coal] :food food :link far-link :crops [[2 0 2]] :roll 0.5 :now 77
                  :furnaces [oven] :items [] :target (assoc far-link :load 40) :tap {:pos [1 0 0] :mana 500}
                  :targets (for [dir (rules/arms {})] (assoc far-link :load 40 :dir dir)) :litter [1] :seeds [[1 [2 3 4]]]}]
    (doseq [kind  (keys rules/kinds)
            state (take 60 (iterate #(first (rules/step kind % senses))
                                    {:aim [0.0 0.6 -0.8] :link [-30 64 12] :mana 100}))]
      (is (= state (data/read kind (data/write state))) (str kind)))))

(deftest a-spoiled-memory-is-refused
  (doseq [text ["" "nil" "[1 2 3]" "{:mana" "#=(+ 1 2)" "{:mana \"lots\"}" "{:mana -1}" "{:mana 1e400M}" "{:mana 99999999999999999999}"
                "{:aim nil}" "{:aim [1.0]}" "{:aim [0.0 0.0 0.0]}" "{:aim [##NaN 0.0 1.0]}" "{:aim [##Inf 0.0 0.0]}"
                "{:shot {}}" "{:shot {:dir nil, :born 1}}" "{:shot {:dir [0.0 0.0 1.0], :born -9223372036854775808}}"
                "{:link [1 2]}" "{:link [1 2 99999999999]}" "{:chew 3}" "{:streak 8}" "{:foods [\"Not An Item\"]}"
                "{:hit {:dir [0.0 0.0 1.0], :born 1}}" "{:hit {:dir [0.0 0.0 1.0], :born 1, :lit 5}}" "{:shots []}" "{:shots [{}]}" "{:turned 1}" "{:fed {[1 2] 3}}" "{:fed {[1 2 3] -1}}" "{:mode :other}" "{:fitted :other}" "{:exact 1}" "{:shot {:dir [0.0 0.0 1.0], :born 1, :bitten 24}}" "{:snipped nil}" "{:fired -1}"
                "{:swept {}}" "{:swept {:born 1, :things []}}" "{:swept {:born 1, :things [[\"Not An Item\" [0.0 0.0 0.0] [1 0 0]]]}}" "{:swept {:born 1, :things [[\"a:b\" [0.0 99.0 0.0] [1 0 0]]]}}" "{:swept {:born 1, :things [[\"a:b\" [0.0 ##NaN 0.0] [1 0 0]]]}}" "{:swept {:born 1, :things [[\"a:b\" [0.0 0.0 0.0] [2 0 0]]]}}"
                (apply str (repeat 60000 "["))]]
    (is (nil? (data/read :strandcaster text)) (subs text 0 (min 60 (count text)))))
  (is (= {:mana 1000} (data/read :strandcaster "{:mana 5000, :stray 1}")) "no fuller than it can be, and nothing extra")
  (testing "nor anything hidden in a burst, which could be too deep to write down again"
    (doseq [depth (range 250 10000 250)]
      (let [deep (str (apply str (repeat depth "[")) (apply str (repeat depth "]")))
            data (data/read :stillpool (str "{:shot {:dir [0.0 0.0 1.0], :born 1, :stray " deep "}}"))]
        (is (contains? #{nil "{:shot {:dir [0.0 0.0 1.0], :born 1}}"}
                       (when data (try (data/write data) (catch StackOverflowError _ "too deep to write"))))
            (str depth " deep"))))))
