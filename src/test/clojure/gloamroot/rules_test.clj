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

(deftest a-caster-fires-only-at-something-with-room
  (let [ready {:mana 200 :aim [0 0 1]}
        fire  #(second (rules/step :sporecaster %1 {:target %2 :now 50}))]
    (is (= [[:fire]] (fire ready {:pos [0 0 5] :room 10})))
    (is (= [0.0 0.0 -1.0] (-> (rules/step :sporecaster {:mana 160} {:target {:room 10} :now 50}) first :shot :dir)) "north, if never aimed")
    (is (= [] (fire ready {:pos [0 0 5] :room 0})))
    (is (= [] (fire ready nil)))
    (is (= [] (fire (assoc ready :mana 159) {:pos [0 0 5] :room 10})))
    (is (= [] (fire (assoc ready :shot {:dir [0 0 1] :born 40}) {:pos [0 0 5] :room 10})) "one in the air at a time")
    (is (= {:mana 40 :aim [0 0 1] :shot {:dir [0 0 1] :born 50}}
           (first (rules/step :sporecaster ready {:target {:pos [0 0 5] :room 10} :now 50}))))))

(deftest a-burst-fades-with-distance
  (is (= [160 160 156 80 0 0] (map #(rules/burst-mana :sporecaster %) [0 59 60 79 99 500])))
  (is (= 99 (rules/burst-lifetime :sporecaster)))
  (testing "full strength for about 12 blocks, gone by about 20"
    (let [far #(- (nth (rules/burst-offset [0 0 1] %) 2) 0.5)]
      (is (< 12 (far 59) 13))
      (is (< 20 (far 99) 21)))))

(def far "How far a burst gets by that age, in blocks." #(- (nth (rules/burst-offset [0 0 1] %) 2) 0.5))
(def ages (range 4))

(deftest copper-is-the-weak-one
  (testing "a copper caster gets better with age"
    (let [casters (map #(rules/aged :copper_sporecaster %) ages)]
      (is (= [40 50 65 80] (map rules/burst-load casters)))
      (is (= [250 320 400 500] (map #(get-in rules/kinds [% :cap]) casters)) "up to half of gold's 1000")
      (doseq [kind casters]
        (is (= (rules/burst-load kind) (rules/burst-mana kind 29)) "full strength for six blocks")
        (is (< 6 (far 29) 7))
        (is (< 9 (far (rules/burst-lifetime kind)) 12) "and gone by about eleven"))))
  (testing "a copper caster fires as a gold one does"
    (is (= [{:mana 5 :shot {:dir [0.0 0.0 -1.0] :born 9}} [[:fire]]]
           (rules/step :copper_sporecaster {:mana 45} {:target {:room 1} :now 9})))
    (is (= [] (second (rules/step :copper_sporecaster_3 {:mana 79} {:target {:room 1} :now 9}))))))

(deftest rain-is-not-too-kind
  (is (= 20 (->> (iterate (fn [[state]] (rules/step :rainbell state {:crops [[2 0 2]] :link (assoc link :mana 9999) :roll 0.0})) [{} []])
                 (take 121) (mapcat second) (filter #(= :rain (first %))) count))
      "twenty growths a minute, 120 beats"))

(deftest a-direction-has-length-one
  (let [d (rules/direction [1 2 3] [4 6 3])]
    (is (= [0.6 0.8 0.0] d))
    (is (nil? (rules/direction [1 2 3] [1 2 3])))))

(deftest rainbell-needs-mana-to-rain
  (is (= [] (second (rules/step :rainbell {} {:crops [[2 0 2]] :roll 0.0}))))
  (let [[state effects] (rules/step :rainbell {:mana 40} {:crops [[2 0 2]] :roll 0.0})]
    (is (= 0 (:mana state)))
    (is (= [[:rain [2 0 2]]] effects)))
  (testing "a garden with nothing to grow costs nothing"
    (is (= 120 (:mana (first (rules/step :rainbell {:mana 120} {:crops [] :link (assoc link :mana 500) :roll 0.0})))))))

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

(deftest every-flower-has-an-area-to-show
  (doseq [[kind {:keys [role area]}] rules/kinds]
    (is (= (contains? #{:generator :consumer :gatherer} role) (and (= 2 (count area)) (every? pos-int? area))) (str kind))))

(deftest a-broomsedge-takes-what-fits
  (let [sweep (fn [litter] (second (rules/step :broomsedge {} {:litter litter})))
        dirt  {:id 7 :count 64 :room 1000 :to "chest"}]
    (is (= [[:sweep 7 8 "chest"]] (sweep dirt)) "eight to a beat")
    (is (= [[:sweep 7 3 "chest"]] (sweep (assoc dirt :count 3))))
    (is (= [[:sweep 7 2 "chest"]] (sweep (assoc dirt :room 2))))
    (is (= [] (sweep nil)))))

(defn- play
  "A whole garden for n beats: n-coal pieces of coal, a bell, a caster, a pool `flight` ticks away and a rainbell."
  [n-coal flight n]
  (loop [n n, now 0, coal-left n-coal, bell {}, caster {:aim [0 0 1]}, pool 0, rain {}, spent 0]
    (if (zero? n)
      {:pool pool :spent spent
       :total (+ pool spent (rules/mana bell) (rules/mana caster) (rules/mana rain) (if (:shot caster) 160 0))}
      (let [born       (get-in caster [:shot :born])
            landed?    (and born (>= (- now born) flight))
            pool       (if landed? (+ pool (rules/burst-mana :sporecaster flight)) pool)
            caster     (if landed? (dissoc caster :shot) caster)
            [bell a]   (rules/step :emberbell bell {:fuel (if (pos? coal-left) [coal] [])
                                                    :link {:pos [0 0 0] :room (rules/room :sporecaster caster)}})
            caster     (update caster :mana (fnil + 0) (amount a :give))
            [caster _] (rules/step :sporecaster caster {:now now :target {:pos [0 0 9] :room (- 10000 pool)}})
            [rain b]   (rules/step :rainbell rain {:crops [[2 0 2]] :link {:pos [0 0 9] :mana pool} :roll 0.0})]
        (recur (dec n) (+ now rules/beat)
               (- coal-left (count (filter #(= :eat (first %)) a)))
               bell caster (- pool (amount b :take)) rain
               (+ spent (* 40 (count (filter #(= :rain (first %)) b)))))))))

(deftest a-garden-neither-makes-nor-loses-mana
  (doseq [flight [5 30 59] coals [1 3]]
    (is (= (* 1200 coals) (:total (play coals flight 400))) (str coals " coal, " flight " ticks of flight"))))

(deftest a-shot-that-is-too-long-costs-mana
  (is (< (:total (play 3 80 400)) 3600)))

(deftest memory-survives-the-save
  (let [state {:mana 120 :rest 2 :link [-3 64 12] :aim [0.6 0.8 0.0] :shot {:dir [0.6 0.8 0.0] :born 123456789012}}]
    (is (= state (data/read :sporecaster (data/write state))))
    (is (= {} (data/read :sporecaster "{}")))))

(deftest every-plant-can-reload-what-it-wrote
  (let [food     [{:id 1 :item "minecraft:bread" :count 1 :value 5}]
        far-link (assoc link :pos [-30 64 12])
        senses   {:fuel [coal] :food food :link far-link :crops [[2 0 2]] :roll 0.5 :now 77
                  :furnaces [oven] :items [] :target far-link :litter {:id 1 :count 1 :room 1 :to "chest"}}]
    (doseq [kind  (keys rules/kinds)
            state (take 60 (iterate #(first (rules/step kind % senses))
                                    ;; A Broomsedge holds no mana.
                                    (cond-> {:aim [0.0 0.6 -0.8] :link [-30 64 12]} (:cap (rules/kinds kind)) (assoc :mana 100))))]
      (is (= state (data/read kind (data/write state))) (str kind)))))

(deftest a-spoiled-memory-is-refused
  (doseq [text ["" "nil" "[1 2 3]" "{:mana" "#=(+ 1 2)" "{:mana \"lots\"}" "{:mana -1}" "{:mana 1e400M}" "{:mana 99999999999999999999}"
                "{:aim nil}" "{:aim [1.0]}" "{:aim [0.0 0.0 0.0]}" "{:aim [##NaN 0.0 1.0]}" "{:aim [##Inf 0.0 0.0]}"
                "{:shot {}}" "{:shot {:dir nil, :born 1}}" "{:shot {:dir [0.0 0.0 1.0], :born -9223372036854775808}}"
                "{:link [1 2]}" "{:link [1 2 99999999999]}" "{:chew 3}" "{:streak 8}" "{:foods [\"Not An Item\"]}"
                (apply str (repeat 60000 "["))]]
    (is (nil? (data/read :sporecaster text)) (subs text 0 (min 60 (count text)))))
  (is (= {:mana 1000} (data/read :sporecaster "{:mana 5000, :stray 1}")) "no fuller than it can be, and nothing extra")
  (testing "nor anything hidden in a burst, which could be too deep to write down again"
    (doseq [depth (range 250 10000 250)]
      (let [deep (str (apply str (repeat depth "[")) (apply str (repeat depth "]")))
            data (data/read :stillpool (str "{:shot {:dir [0.0 0.0 1.0], :born 1, :stray " deep "}}"))]
        (is (contains? #{nil "{:shot {:dir [0.0 0.0 1.0], :born 1}}"}
                       (when data (try (data/write data) (catch StackOverflowError _ "too deep to write"))))
            (str depth " deep"))))))
