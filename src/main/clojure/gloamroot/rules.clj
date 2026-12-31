(ns gloamroot.rules
  "What each plant does, with no Minecraft in sight.

  `step` takes a kind, its state and what it senses, and returns [state effects].
  Effects are data; gloamroot.world carries them out.")

(def beat
  "Ticks between two steps of the same plant."
  10)

(def ^:private plants
  ;; :area is how many blocks a flower works to each side, and how many up and down. The Dowsing Twig shows it.
  {:emberbell   {:role     :generator
                 :cap      300
                 :area     [3 3]      ; where it looks for dropped fuel
                 :link     {:to :spreader :within 6}
                 :max-burn 32000      ; furnace ticks; anything longer is cut to this
                 :rest     4          ; beats between two pieces of fuel
                 :color    0xFFB454}
   :supperbell  {:role   :generator
                 :cap    18144        ; the best meal there is
                 :area   [1 1]
                 :link   {:to :spreader :within 6}
                 :filled 12           ; hunger points; richer food counts as this
                 :worth  70           ; mana per hunger point squared
                 ;; By how many different dishes came in a row. A repeat is worth 1/2, then 1/3...
                 :tastes [1.0 1.0 1.3 1.5 1.6 1.7 1.75 1.8]
                 :color  0xD8DC3A}
   :sporecaster {:role  :spreader
                 :cap   1000
                 :burst {:load   160    ; mana it leaves with
                         :steady 59     ; ticks before it starts to fade
                         :fade   4}     ; mana lost per tick after that
                 :color 0x5CE0D8}
   :stillpool   {:role  :pool
                 :cap   10000
                 :batch 10            ; items it changes in one beat
                 :color 0x5CE0D8}
   :rainbell    {:role  :consumer
                 :cap   120
                 :area  [4 1]
                 :link  {:to :pool :within 10}
                 :take  30
                 :cost  40            ; mana for one crop to grow one stage
                 :rest  6             ; beats between two growths
                 :color 0x6FA8FF}
   :hearthbell  {:role   :consumer
                 :cap    300
                 :area   [5 2]
                 :link   {:to :pool :within 10}
                 :take   300
                 :refuel 151          ; mana to cook one thing's worth of ticks, over half of what it holds
                 :color  0xFF6A3C}
   ;; It moves things and changes nothing, so like a hopper it needs no mana.
   :broomsedge  {:role  :gatherer
                 :area  [5 5]
                 :batch 8             ; items it sweeps up in one beat
                 :color 0xE3C27A}})

(def ^:private copper
  "Copper takes mana easily and leaks it. It carries more as it greens: one entry for each age, bright first.
  No copper pool may ever hold what Dewsteel costs, or nobody would need a Stillpool."
  {:copper_sporecaster [{:cap 250 :burst {:load 40 :steady 29 :fade 2}}
                        {:cap 320 :burst {:load 50 :steady 29 :fade 3}}
                        {:cap 400 :burst {:load 65 :steady 29 :fade 3}}
                        {:cap 500 :burst {:load 80 :steady 29 :fade 4}}]
   :copper_basin       [{:cap 2000} {:cap 2200} {:cap 2400} {:cap 2600}]})

(defn aged
  "The kind a copper block has become at that age: 0 is bright, and still goes by its plain name."
  [kind age]
  (if (zero? (long age)) kind (keyword (str (name kind) "_" age))))

(def kinds
  "Everything there is. A copper block is another kind at each :age; the bright one lists them all as :ages."
  (into plants
        (for [[kind like] {:copper_sporecaster :sporecaster, :copper_basin :stillpool}
              [age change] (map-indexed vector (copper kind))]
          [(aged kind age)
           (merge (plants like) change {:age age}
                  (when (zero? (long age)) {:ages (mapv #(aged kind %) (range (count (copper kind))))}))])))

(def green-odds
  "How often copper greens by one age when Minecraft picks it at random, about once a minute: three days or so each."
  1/50)

(defn role [kind] (get-in kinds [kind :role]))

(defn mana ^long [state] (:mana state 0))
(defn room ^long [kind state] (- (long (get-in kinds [kind :cap])) (mana state)))

(defn fullness
  "0.0 to 1.0"
  ^double [kind state]
  (/ (double (mana state)) (double (get-in kinds [kind :cap]))))

;; --- bursts ---------------------------------------------------------------
;; A burst is {:dir [x y z] :born tick}. Where it is and what it carries follow from its age and what fired it.

(def flight
  {:speed  0.2    ; blocks per tick
   :muzzle 0.87}) ; how far from the block's middle it starts: just clear of the corners

(defn burst-load "What a burst leaves with." ^long [kind] (get-in kinds [kind :burst :load]))

(defn burst-mana
  "What a burst still carries at that age. At zero it is gone."
  ^long [kind ^long age]
  (let [{:keys [load steady fade]} (get-in kinds [kind :burst])]
    (max 0 (- (long load) (* (long fade) (max 0 (- age (long steady))))))))

(def ^:private lifetimes
  (into {} (for [[kind {:keys [burst]}] kinds :when burst]
             [kind (first (drop-while #(pos? (burst-mana kind %)) (range)))])))

(defn burst-lifetime "Ticks until nothing is left of it." ^long [kind] (lifetimes kind))

(defn burst-offset
  "Where a burst is at that age, measured from the corner of the block that fired it."
  [dir age]
  (let [d (+ (double (:muzzle flight)) (* (double (:speed flight)) (double age)))]
    (mapv #(+ 0.5 (* d (double %))) dir)))

(defn aim
  "Which way a caster faces: north, if nobody has turned it."
  [state]
  (:aim state [0.0 0.0 -1.0]))

(defn direction
  "A unit vector from one point to another, or nil if they are the same."
  [from to]
  (let [v (mapv #(- (double %1) (double %2)) to from)
        n (Math/sqrt (reduce + (map #(* % %) v)))]
    (when (> n 1e-6) (mapv #(/ % n) v))))

;; --- plants ---------------------------------------------------------------

(defn- rested [state] (update state :rest #(max 0 (dec (or % 0)))))
(defn- idle? [state] (and (zero? (long (:rest state 0))) (zero? (long (:burn state 0)))))
(defn- pick [coll roll] (nth coll (long (* (double roll) (count coll)))))

(defn hungry?
  "Whether an Emberbell would eat right now. Looking for items is dear, so ask first."
  [state]
  (and (idle? state) (pos? (room :emberbell state))))

(defn loaded?
  "Whether a caster could fire right now. It has one burst in the air at a time."
  [kind state]
  (and (nil? (:shot state)) (>= (mana state) (burst-load kind))))

(defmulti step
  "senses: :now in ticks, :roll in [0,1), and depending on the plant
  :link {:pos :mana :room}, the block it is linked to, or nil
  :fuel [{:id :burn}], dropped items and their furnace time, when hungry
  :target {:pos :room}, where a burst would land, when loaded
  :crops [pos]
  :food [{:id :item :count :value}], dropped food and its hunger points
  :furnaces [{:pos :lit :cook :total :burn}], those with something to cook, their timers,
  and how long the heat to cook one thing lasts in them
  :items [{:id :count :makes :price :room}], what a pool could change: what lies in it, and what a hopper put in it.
  One of them becomes :makes, which means nothing here, for :price mana. :room is how many more times it may do so
  before what it made is taken away, or nil if somebody is there to take it
  :stuck?, whether a hopper put something in a pool that it can no longer change
  :litter {:id :count :room :to}, something lying about that would fit in a container, and which, or nil"
  ;; What spreads or holds mana does so in one way, whatever it is made of. Each flower has its own.
  (fn [kind _state _senses] (or (#{:spreader :pool} (role kind)) kind)))

(defmethod step :default [_ state _] [state []])

(defn- pour
  "Hands a generator's mana to the block it is linked to."
  [state link]
  (let [amount (if link (min (mana state) (long (:room link))) 0)]
    (if (pos? amount)
      [(assoc state :mana (- (mana state) amount)) [[:give (:pos link) amount]]]
      [state []])))

(defn- draw
  "Fills a consumer from the pool it is linked to."
  [kind state link]
  (let [amount (if link (min (long (get-in kinds [kind :take])) (room kind state) (long (:mana link))) 0)]
    (if (pos? amount)
      [(assoc state :mana (+ (mana state) amount)) [[:take (:pos link) amount]]]
      [state []])))

(defn- smoulder
  "One beat of burning: 3 mana for every 2 ticks. What does not fit is lost, so keep it drained."
  [kind state]
  (let [burn  (long (:burn state 0))
        ticks (min burn (long beat))
        left  (- burn ticks)]
    (if (zero? burn)
      (rested state)
      (cond-> (assoc state :burn left :mana (+ (mana state) (min (room kind state) (quot (* 3 ticks) 2))))
        (zero? left) (assoc :rest (get-in kinds [kind :rest]))))))

(defmethod step :emberbell [kind state {:keys [fuel link]}]
  (let [state (smoulder kind state)
        meal  (when (hungry? state) (first fuel))
        state (cond-> state
                meal (assoc :burn (quot (min (long (:burn meal)) (long (get-in kinds [kind :max-burn]))) 2)))
        [state gifts] (pour state link)]
    [state (into (if meal [[:eat (:id meal)]] []) gifts)]))

(defn- taste
  "Remembers a dish. :streak is how many different ones came in a row, :repeats how often the last one did."
  [state item]
  (let [foods  (:foods state [])
        since  (count (take-while #(not= item %) foods))
        ;; A dish it does not remember is as good as new.
        streak (min (inc (long (:streak state -1)))
                    (if (= since (count foods)) (dec (count (get-in kinds [:supperbell :tastes]))) since))]
    (assoc state
           :foods   (vec (take 6 (cons item (remove #{item} foods))))
           :streak  streak
           :repeats (if (zero? streak) (inc (long (:repeats state 0))) 1))))

(defn- worth ^long [value {:keys [streak repeats]}]
  (let [{:keys [worth tastes]} (:supperbell kinds)
        liking (if (zero? (long streak)) (/ 1.0 (long repeats)) (double (nth tastes streak)))]
    (max 1 (long (* (long value) (long value) (long worth) liking)))))

(defmethod step :supperbell [kind state {:keys [food link]}]
  (let [chewing (max 0 (dec (long (:chew state 0))))
        done    (when (zero? chewing) (:digest state))
        note    (if (zero? (long (:streak state 0))) (- (long (:repeats state 0))) (:streak state))
        state   (cond-> (assoc state :chew chewing)
                  done (-> (assoc :mana (+ (mana state) (min (room kind state) (long done)))) (dissoc :digest)))
        meal    (when (zero? chewing) (first food))
        state   (if meal
                  (let [value (min (long (:value meal)) (long (get-in kinds [kind :filled])))
                        state (taste state (:item meal))]
                    (assoc state :digest (worth value state) :chew (max 1 value)))
                  state)
        [state gifts] (pour state link)]
    [state (-> []
               (cond-> done           (conj [:burp note])
                       (pos? chewing) (conj [:munch (first (:foods state))])
                       meal           (conj [:swallow (:id meal) (:count meal)]))
               ;; It has no patience and no manners: whatever else lies there is ruined.
               (into (map (fn [{:keys [id count]}] [:spoil id count])) (if meal (rest food) food))
               (into gifts))]))

(defmethod step :spreader [kind state {:keys [target now]}]
  (if (and (loaded? kind state) target (pos? (long (:room target))))
    [(assoc state
            :mana (- (mana state) (burst-load kind))
            :shot {:dir (aim state) :born now})
     [[:fire]]]
    [state []]))

(defmethod step :pool [kind state {:keys [items stuck?]}]
  (let [batch  (long (get-in kinds [kind :batch]))
        offers (map (fn [{:keys [count price room] :as item}]
                      (assoc item :n (min batch (long count) (long (or room batch)) (quot (mana state) (long price)))))
                    items)
        ready  (first (filter #(pos? (long (:n %))) offers))
        dear   (first (filter #(< (mana state) (long (:price %))) offers))]
    (cond
      stuck? [state [[:spit]]]
      ready  [(assoc state :mana (- (mana state) (* (long (:n ready)) (long (:price ready)))))
              [[:infuse (:id ready) (:makes ready) (:n ready)]]]
      dear   [state [[:refuse (:id dear)]]]
      :else  [state []])))

(defmethod step :rainbell [kind state {:keys [crops link roll]}]
  (let [{:keys [cost rest]} (kinds kind)
        [state drinks] (draw kind (rested state) link)
        crop (when (and (seq crops) (zero? (long (:rest state))) (>= (mana state) (long cost)))
               (pick crops roll))]
    [(cond-> state crop (assoc :rest rest :mana (- (mana state) (long cost))))
     (cond-> drinks crop (conj [:rain crop]))]))

(defn- stoke
  "Keeps one furnace lit and hurries it along: half as fast again, for 1 mana every 2 ticks.
  Heat lasts half as long in smokers and blast furnaces, which are twice as fast, so hurrying costs double."
  [[state effects] {:keys [pos lit cook total burn]}]
  (let [refuel (long (get-in kinds [:hearthbell :refuel]))
        light? (and (<= (long lit) (long beat)) (>= (mana state) refuel))
        left   (- (mana state) (if light? refuel 0))
        price  (max 1 (Math/round (/ 200.0 (long burn))))
        ;; The furnace does the last tick itself.
        hurry  (if (or light? (pos? (long lit)))
                 (max 0 (min (quot (long beat) 2) (- (long total) (long cook) 2) (quot left price)))
                 0)]
    (if (or light? (pos? hurry))
      [(assoc state :mana (- left (* price hurry)))
       (conj effects [:stoke pos (if light? burn 0) hurry])]
      [state effects])))

(defmethod step :hearthbell [kind state {:keys [furnaces link roll]}]
  ;; Starts with a different furnace each time, so that a poor pool still serves them all.
  (let [turn (long (* (double (or roll 0)) (count furnaces)))]
    (reduce stoke (draw kind state link) (concat (drop turn furnaces) (take turn furnaces)))))

(defmethod step :broomsedge [kind state {:keys [litter]}]
  [state (if-let [{:keys [id count room to]} litter]
           [[:sweep id (min (long (get-in kinds [kind :batch])) (long count) (long room)) to]]
           [])])
