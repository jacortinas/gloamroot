(ns gloamroot.rules
  "What each plant does, with no Minecraft in sight.

  `step` takes a kind, its state and what it senses, and returns [state effects].
  Effects are data; gloamroot.world carries them out.")

(def beat
  "Ticks between two steps of the same plant, unless it has a :beat of its own."
  10)

(def ^:private plants
  ;; What these share with a flower of Botania's works by the same numbers, so that its guides hold here.
  ;; :area is how many blocks a flower works to each side, and how many up and down. The Dowsing Twig shows it.
  ;; :wait is how many ticks a thing must lie there before it is taken. What burns comes one tick before what sweeps.
  {:emberbell   {:role     :generator
                 :cap      300
                 :area     [3 3]      ; where it looks for dropped fuel
                 :wait     60
                 :link     {:to :spreader :within 6}
                 :max-burn 32000      ; furnace ticks; anything longer is cut to this
                 :rest     4          ; beats between two pieces of fuel
                 :color    0xFFB454}
   :supperbell  {:role   :generator
                 :cap    18144        ; the best meal there is
                 :area   [1 1]
                 :wait   1
                 :link   {:to :spreader :within 6}
                 :filled 12           ; hunger points; richer food counts as this
                 :worth  70           ; mana per hunger point squared
                 ;; By how many different dishes came in a row. A repeat is worth 1/2, then 1/3...
                 :tastes [1.0 1.0 1.3 1.5 1.6 1.7 1.75 1.8]
                 :color  0xD8DC3A}
   :strandcaster {:role  :spreader
                  :cap   1000
                  :burst {:load   160    ; mana it leaves with
                          :steady 59     ; ticks before it starts to fade
                          :fade   4}     ; mana lost per tick after that
                  :color 0x5CE0D8}
   ;; One burst in, four out. It holds four of a gold caster's.
   :forkthorn   {:role  :splitter
                 :cap   640
                 :burst {:load 40 :steady 59 :fade 4}
                 :color 0xA98BE0}
   :stillpool   {:role  :pool
                 :cap   1000000
                 :batch 10            ; items it changes in one beat
                 :color 0x5CE0D8}
   ;; What drinks must have room for a gold caster's burst, 160, before it runs dry.
   :rainbell    {:role  :consumer
                 :cap   200
                 :beat  6
                 :area  [5 1]
                 :tall  4             ; how far up it looks for a plant
                 :link  {:to :pool :within 10}
                 :take  200
                 :tries 5             ; places it picks at random each beat
                 :cost  5             ; mana to hurry one plant along, whether or not it grows
                 :color 0x6FA8FF}
   :hearthbell  {:role   :consumer
                 :cap    300
                 :area   [5 2]
                 :link   {:to :pool :within 10}
                 :take   300
                 :refuel 151          ; mana to cook one thing's worth of ticks, over half of what it holds
                 :color  0xFF6A3C}
   ;; It moves things and changes nothing, so like a hopper it needs no mana. Mana only lets it reach further.
   :broomsedge  {:role     :gatherer
                 :cap      320
                 :area     [6 6]
                 :far      [10 10]    ; while it has mana, 1 for each time it sweeps
                 :snipped  {:area [1 1] :far [2 2]}
                 :wait     61
                 :made     5          ; the same, for what a pool has made
                 :color 0xE3C27A}
   ;; Plants whatever lies near it, on the kind of block that lies under its soil.
   :foxglove    {:role   :planter
                 :cap    200
                 :area   [2 3]
                 :plants [[6 6] [8 6]] ; how far it plants, without mana and with, at 1 for each block
                 :wait   61
                 :link   {:to :pool :within 10}
                 :take   200
                 :color  0xE08A56}})

(def ^:private copper
  "Copper takes mana easily and leaks it. It carries more as it greens: one entry for each age, bright first.
  Only a copper pool that is green all over holds enough for Dewsteel."
  {:copper_strandcaster [{:cap 250 :burst {:load 40 :steady 29 :fade 2}}
                        {:cap 320 :burst {:load 50 :steady 29 :fade 3}}
                        {:cap 400 :burst {:load 65 :steady 29 :fade 3}}
                        {:cap 500 :burst {:load 80 :steady 29 :fade 4}}]
   :copper_basin       [{:cap 2000} {:cap 2400} {:cap 2800} {:cap 10000}]})

(defn aged
  "The kind a copper block has become at that age: 0 is bright, and still goes by its plain name."
  [kind age]
  (if (zero? (long age)) kind (keyword (str (name kind) "_" age))))

(def kinds
  "Everything there is. A copper block is another kind at each :age; the bright one lists them all as :ages."
  (into plants
        (for [[kind like] {:copper_strandcaster :strandcaster, :copper_basin :stillpool}
              [age change] (map-indexed vector (copper kind))]
          [(aged kind age)
           (merge (plants like) change {:age age}
                  (when (zero? (long age)) {:ages (mapv #(aged kind %) (range (count (copper kind))))}))])))

(def green-odds
  "How often copper greens by one age when Minecraft picks it at random, about once a minute: three days or so each."
  1/50)

(defn role [kind] (get-in kinds [kind :role]))

(defn deep?
  "Whether a pool has stars in it: one of stone, or of copper that is green all over."
  [kind]
  (let [{:keys [role age]} (kinds kind)]
    (and (= :pool role) (or (nil? age) (= age (dec (count (copper :copper_basin))))))))

(def fittings
  "What a caster can wear in place of its point, by the name of the item. Whatever it fires then does the same.
  A :gnawthorn bites through what stops a burst, for so much mana a block."
  {:gnawthorn {:price 24 :color 0xF0B64A}})

(defn tint "The colour of a burst, or of what a caster sends." [{:keys [fitted]}]
  (get-in fittings [fitted :color] (get-in kinds [:strandcaster :color])))

(defn mana ^long [state] (:mana state 0))
(defn room ^long [kind state] (- (long (get-in kinds [kind :cap])) (mana state)))

(defn area
  "How many blocks a flower works to each side, and how many up and down, as it is now. Nil if it has no such thing."
  [kind state]
  (let [plant (kinds kind)
        plant (if (:snipped state) (:snipped plant) plant)]
    (if (and (:far plant) (pos? (mana state))) (:far plant) (:area plant))))

(defn plants
  "How many blocks away a Foxglove plants, to each side, and up and down. Nil for everything else."
  [kind state]
  (when-let [[near far] (get-in kinds [kind :plants])] (if (pos? (mana state)) far near)))

(def ^:private slow-soils "Ticks that a flower waits longer on them." {:podzol 5 :mycelium 10})

(def reprieve "Ticks longer that every plant leaves alone what a crate dropped under redstone." 200)

(defn patience "Ticks a thing must lie there before a plant on that soil takes it. Less if a pool `made?` it."
  ^long [kind soil made?]
  (let [{:keys [wait made]} (kinds kind)]
    (+ (long (or (when made? made) wait)) (long (slow-soils soil 0)))))

(defn welcome?
  "Whether a container takes something, given what the item frames on it show: only that, or in :except mode anything else."
  [mode shown? labelled?]
  (case mode
    :any    true
    :except (not shown?)
    (or shown? (not labelled?))))

(def next-mode "How the Dowsing Twig turns it from one to the next. Nil is to take only what the frames show."
  {nil :except, :except :any, :any nil})

(defn signal
  "What a comparator reads off something that holds mana: 0 to 15, and at least 1 if there is any."
  ^long [kind state]
  (let [held (mana state)]
    (if (zero? held) 0 (max 1 (quot (* 15 held) (long (get-in kinds [kind :cap])))))))

(defn fullness
  "0.0 to 1.0"
  ^double [kind state]
  (/ (double (mana state)) (double (get-in kinds [kind :cap]))))

;; --- bursts ---------------------------------------------------------------
;; A burst is {:dir [x y z] :born tick}. Where it is and what it carries follow from its age and what fired it. One from a
;; caster that wears something says so, as :fitted, and how much mana it has used up that way, as :bitten.

(def flight
  {:speed  0.2    ; blocks per tick
   :muzzle 0.87}) ; how far from the block's middle it starts: just clear of the corners

(defn burst-load "What a burst leaves with." ^long [kind] (get-in kinds [kind :burst :load]))

(defn burst-mana
  "What a burst still carries at that age. At zero it is gone."
  ^long [kind ^long age]
  (let [{:keys [load steady fade]} (get-in kinds [kind :burst])]
    (max 0 (- (long load) (* (long fade) (max 0 (- age (long steady))))))))

(defn carried "What is left of one burst at that age." ^long [kind shot age]
  (max 0 (- (burst-mana kind age) (long (:bitten shot 0)))))

(defn bites? "Whether a burst can still pay to get through a block." [kind shot age]
  (boolean (when-let [price (get-in fittings [(:fitted shot) :price])] (<= (long price) (carried kind shot age)))))

(defn bitten "A burst that has gone through a block." [shot]
  (update shot :bitten (fnil + 0) (get-in fittings [(:fitted shot) :price])))

(defn refit
  "What a caster wears after a click, as [what], or nil if that changes nothing. As in Botania, holding another changes them
  over, and holding the same or nothing takes it off."
  [state held empty-hand?]
  (let [worn (:fitted state)]
    (cond (and held (not= held worn))      [held]
          (and worn (or held empty-hand?)) [nil])))

(defn fires? "Whether a kind sends bursts." [kind] (some? (get-in kinds [kind :burst])))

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

(def ^:private crosses
  (let [d (Math/sqrt 0.5)]
    {false [[1.0 0.0 0.0] [0.0 0.0 1.0] [-1.0 0.0 0.0] [0.0 0.0 -1.0]]
     true  [[d 0.0 d] [(- d) 0.0 d] [(- d) 0.0 (- d)] [d 0.0 (- d)]]}))

(defn arms "The four ways a Forkthorn fires: a plus, or an X if it was turned." [state] (crosses (boolean (:turned state))))

(defn shots
  "The bursts a block has in the air. A caster has one at most, a Forkthorn one for each way it fires."
  [state]
  (if-let [shot (:shot state)] [shot] (:shots state [])))

(defn spent "The state without that burst." [state shot]
  (if (= shot (:shot state))
    (dissoc state :shot)
    (let [left (into [] (remove #{shot}) (:shots state))]
      (if (seq left) (assoc state :shots left) (dissoc state :shots)))))

(def ^:private grudge "Ticks a Forkthorn remembers what fed it." 600)

(defn- fed-lately? [state from now] (when-let [then (get-in state [:fed from])] (<= 0 (- (long now) (long then)) (long grudge))))

(defn fed
  "A Forkthorn's state once a burst from that place has reached it. It never fires back, or two would pass mana to and fro."
  [state from now]
  (assoc state :fed (into {from now} (comp (filter #(and (not= from (key %)) (fed-lately? state (key %) now))) (take 7)) (:fed state))))

(defn swept
  "A Broomsedge's state once it has taken things, each [item, where it lay, the way to its container]: a few of them are remembered, seen from its corner."
  [state pos things now]
  (assoc state :swept {:born now :things (mapv (fn [[item from to]] [item (mapv #(- (double %1) (double %2)) from pos) to]) (take 5 things))}))

(def swing "Ticks a caster takes to show a burst going round inside it. It is only for show, and holds nothing up." 10)

(defn lights "How many quarters of its next burst a caster holds, 0 to 4." ^long [kind state]
  (min 4 (quot (* 4 (mana state)) (burst-load kind))))

(defn struck
  "A caster's state once a burst has come into it that way with so much mana, which it has already. :lit is how many lights
  it had until then. While it still shows one burst, it lets the next go unseen."
  [state kind {:keys [dir load now]}]
  (let [last (get-in state [:hit :born])]
    (if (and last (<= 0 (- (long now) (long last)) (dec (long swing))))
      state
      (assoc state :hit {:dir dir :born now :lit (lights kind {:mana (max 0 (- (mana state) (long load)))})}))))

(defn next-beat "Ticks from now until a block steps again, at least 1." ^long [kind now offset]
  (let [beat (long (get-in kinds [kind :beat] beat))]
    (- beat (long (mod (- (long now) (long offset)) beat)))))

(defn direction
  "A unit vector from one point to another, or nil if they are the same."
  [from to]
  (let [v (mapv #(- (double %1) (double %2)) to from)
        n (Math/sqrt (reduce + (map #(* % %) v)))]
    (when (> n 1e-6) (mapv #(/ % n) v))))

;; --- plants ---------------------------------------------------------------

(defn- rested [state] (update state :rest #(max 0 (dec (or % 0)))))
(defn- idle? [state] (and (zero? (long (:rest state 0))) (zero? (long (:burn state 0)))))

(defn hungry?
  "Whether an Emberbell would eat right now. Looking for items is dear, so ask first."
  [state]
  (and (idle? state) (pos? (room :emberbell state))))

(defn alert?
  "Whether a plant takes a thing on the very tick it has lain there long enough, without waiting for its next beat."
  [kind state]
  (case kind
    :emberbell (hungry? state)
    (:supperbell :broomsedge) true
    false))

(defn due?
  "Whether a plant steps on this tick. One that has eaten counts from then, so that its meal takes as long as it should.
  The others start from their own `offset`, so that a big garden never works all at once."
  [kind state now offset]
  (zero? (mod (- (long now) (long (or (:since state) offset))) (long (get-in kinds [kind :beat] beat)))))

(defn capacity "The most mana a kind holds. A pool can be filled to the brim." ^long [kind] (long (get-in kinds [kind :cap])))

(defn free-arms
  "Which ways a Forkthorn could fire right now: it has one burst in the air each way."
  [kind state]
  (if (>= (mana state) (burst-load kind)) (remove (set (map :dir (shots state))) (arms state)) []))

(defn loaded?
  "Whether a caster could fire right now. It has one burst in the air at a time."
  [kind state]
  (and (nil? (:shot state)) (>= (mana state) (burst-load kind))))

(defmulti step
  "senses: :now in ticks, :roll in [0,1), :between? if this is not one of its beats but something is there to be taken,
  and depending on the plant
  :link {:pos :mana :room}, the block it is linked to, or nil
  :fuel [{:id :burn}], dropped items and their furnace time, when hungry
  :target {:pos :role :room :load}, where a burst would land and with how much, when loaded or touching a pool
  :tap {:pos :mana}, a pool that a caster touches and is not aimed at
  :targets [{:pos :room :load :dir :back?}], where a Forkthorn's would land, each way it could fire. :back? if a caster
  there is aimed at it
  :crops [pos], the plants it happened upon, the same one twice perhaps
  :food [{:id :item :count :value}], dropped food and its hunger points
  :furnaces [{:pos :lit :cook :total :burn}], those with something to cook, their timers,
  and how long the heat to cook one thing lasts in them
  :items [{:id :count :makes :price :room}], what a pool could change: what lies in it, and what a hopper put in it.
  One of them becomes :makes, which means nothing here, for :price mana. :room is how many more times it may do so
  before what it made is taken away, or nil if somebody is there to take it
  :stuck?, whether a hopper put something in a pool that it can no longer change
  :litter [id], what lies about and would fit in a container
  :seeds [[id pos]], what lies about and could be planted, and where"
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
  [kind state now]
  (let [burn  (long (:burn state 0))
        ticks (min burn (long beat))
        left  (- burn ticks)]
    (if (zero? burn)
      (rested state)
      (cond-> (assoc state :burn left :mana (+ (mana state) (min (room kind state) (quot (* 3 ticks) 2))))
        (zero? left) (assoc :rest (get-in kinds [kind :rest]))
        ;; It went out partway through the beat, and rests from then on.
        (and now (< ticks (long beat))) (assoc :since (- (long now) (- (long beat) ticks)))))))

(defmethod step :emberbell [kind state {:keys [fuel link now between?]}]
  (let [state (if between? state (smoulder kind state now))
        meal  (when (hungry? state) (first fuel))
        state (cond-> state
                meal           (assoc :burn (quot (min (long (:burn meal)) (long (get-in kinds [kind :max-burn]))) 2))
                (and meal now) (assoc :since now))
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

(defmethod step :supperbell [kind state {:keys [food link now between?]}]
  (let [chewing (max 0 (- (long (:chew state 0)) (if between? 0 1)))
        done    (when (zero? chewing) (:digest state))
        note    (if (zero? (long (:streak state 0))) (- (long (:repeats state 0))) (:streak state))
        state   (cond-> (assoc state :chew chewing)
                  done (-> (assoc :mana (+ (mana state) (min (room kind state) (long done)))) (dissoc :digest)))
        meal    (when (zero? chewing) (first food))
        state   (if meal
                  (let [value (min (long (:value meal)) (long (get-in kinds [kind :filled])))
                        state (taste state (:item meal))]
                    (cond-> (assoc state :digest (worth value state) :chew (max 1 value))
                      now (assoc :since now)))
                  state)
        [state gifts] (pour state link)]
    [state (-> []
               (cond-> done           (conj [:burp note])
                       (and (pos? chewing) (not between?)) (conj [:munch (first (:foods state))])
                       meal           (conj [:swallow (:id meal) (:count meal)]))
               ;; It has no patience and no manners: whatever else lies there is ruined.
               (into (map (fn [{:keys [id count]}] [:spoil id count])) (if meal (rest food) food))
               (into gifts))]))

(defn- fits? "Whether all of a burst would find room." [{:keys [room load]}] (<= 1 (long load) (long room)))

(defn- wants?
  "Whether a caster should fire at something. As in Botania, a pool or another caster need only be less than full, and what is
  over is lost. If each waited for the one after it to have room for a whole burst, a ring of them would stand still."
  [{:keys [role room] :as target}]
  (if (#{:pool :spreader} role) (pos? (long room)) (fits? target)))

(defmethod step :spreader [kind state {:keys [target tap now]}]
  (let [fires? (and (loaded? kind state) target (wants? target))
        state  (cond-> state
                 fires? (assoc :mana (- (mana state) (burst-load kind))
                               :shot (merge {:dir (aim state) :born now} (when (:fitted state) (select-keys state [:fitted :owner])))
                               ;; The burst may land in the next tick, and the caster still has to settle.
                               :fired now))
        ;; It drinks only if it has somewhere to send it, so one that is badly aimed never drains a pool.
        sip    (if (and tap target) (min (burst-load kind) (room kind state) (long (:mana tap))) 0)]
    [(cond-> state (pos? sip) (assoc :mana (+ (mana state) sip)))
     (cond-> []
       fires?     (conj [:fire (aim state)])
       (pos? sip) (conj [:take (:pos tap) sip]))]))

(defmethod step :forkthorn [kind state {:keys [targets now roll]}]
  (let [ready (filterv #(and (fits? %) (not (:back? %)) (not (fed-lately? state (:pos %) now))) targets)
        ;; Starts with a different one each time, so that a poor Forkthorn still serves them all.
        turn  (long (* (double (or roll 0)) (count ready)))
        load  (burst-load kind)
        goes  (mapv :dir (take (quot (mana state) load) (concat (drop turn ready) (take turn ready))))]
    [(cond-> state
       (seq goes) (assoc :mana (- (mana state) (* load (count goes)))
                         :shots (into (shots state) (map (fn [dir] {:dir dir :born now})) goes)))
     (mapv (fn [dir] [:fire dir]) goes)]))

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

(defmethod step :rainbell [kind state {:keys [crops link]}]
  (let [cost  (long (get-in kinds [kind :cost]))
        [state drinks] (draw kind state link)
        ;; As in Botania, it never spends its last drop.
        lucky (take (quot (max 0 (dec (mana state))) cost) crops)]
    [(cond-> state (seq lucky) (assoc :mana (- (mana state) (* cost (count lucky)))))
     (into drinks (map (fn [crop] [:rain crop cost])) lucky)]))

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

(defmethod step :broomsedge [_ state {:keys [litter]}]
  (if (seq litter)
    [(cond-> state (pos? (mana state)) (assoc :mana (dec (mana state)))) [[:sweep litter]]]
    [state []]))

(defmethod step :foxglove [kind state {:keys [seeds link]}]
  (let [[state drinks] (draw kind state link)
        ;; As in Botania, it never spends its last drop, so it keeps its reach.
        price (if (> (mana state) 1) 1 0)]
    (if (seq seeds)
      [(assoc state :mana (- (mana state) price)) (conj drinks [:plant seeds price])]
      [state drinks])))
