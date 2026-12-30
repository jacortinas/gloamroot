(ns gloamroot.world
  "The seam between the rules and a real Minecraft level. Server thread only."
  (:require [gloamroot.rules :as rules])
  (:import (java.util Optional)
           (net.minecraft.core BlockPos Holder)
           (net.minecraft.core.component DataComponents)
           (net.minecraft.core.particles ColorParticleOption ItemParticleOption ParticleTypes)
           (net.minecraft.core.registries BuiltInRegistries)
           (net.minecraft.resources Identifier)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.sounds SoundEvent SoundEvents SoundSource)
           (net.minecraft.tags ItemTags)
           (net.minecraft.world InteractionHand InteractionResult)
           (net.minecraft.world.entity LivingEntity)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.entity.player Player)
           (net.minecraft.world.food FoodProperties)
           (net.minecraft.world.item Item ItemStack Items)
           (net.minecraft.world.item.component CookingFuel)
           (net.minecraft.world.item.crafting AbstractCookingRecipe RecipeHolder SingleRecipeInput)
           (net.minecraft.world.level ClipContext ClipContext$Block ClipContext$Fluid Level)
           (net.minecraft.world.level.block AbstractFurnaceBlock Block CropBlock LeavesBlock LevelEvent)
           (net.minecraft.world.level.block.entity AbstractFurnaceBlockEntity)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.storage.loot LootContext LootContext$Builder LootParams$Builder)
           (net.minecraft.world.level.storage.loot.parameters LootContextParamSets)
           (net.minecraft.world.phys AABB BlockHitResult HitResult$Type Vec3)
           (net.minecraft.world.phys.shapes CollisionContext)
           (gloamroot.shell CopperBlock LivingBlockEntity Wisp)))

(set! *warn-on-reflection* true)

(defn ->pos ^BlockPos [[x y z]] (BlockPos. (int x) (int y) (int z)))
(defn pos-> [^BlockPos p] [(.getX p) (.getY p) (.getZ p)])

(defn living-at ^LivingBlockEntity [^Level level pos]
  (let [p (->pos pos)]
    (when (.isLoaded level p)
      (let [e (.getBlockEntity level p)]
        (when (instance? LivingBlockEntity e) e)))))

(defn- vec3 ^Vec3 [[x y z]] (Vec3. (double x) (double y) (double z)))
(defn- vec3-> [^Vec3 v] [(.x v) (.y v) (.z v)])
(defn- block-of "The block a point is in." [point] (mapv #(long (Math/floor (double %))) point))
(defn middle [pos] (mapv #(+ 0.5 (double %)) pos))
(defn- kind-at [level pos] (some-> (living-at level pos) .kind))
(defn role-at [level pos] (some-> (kind-at level pos) rules/role))
(defn- color [kind] (get-in rules/kinds [kind :color]))

(defn- cube
  "Every position within `reach` sideways and `rise` up or down."
  [[x y z] reach rise]
  (for [dy (range (- rise) (inc rise))
        dx (range (- reach) (inc reach))
        dz (range (- reach) (inc reach))]
    [(+ x dx) (+ y dy) (+ z dz)]))

(defn- block-state ^BlockState [^Level level pos] (.getBlockState level (->pos pos)))

;; --- flight ---------------------------------------------------------------

(def receivers #{:pool :spreader})

(defn- wall-between
  "Where something solid stops a burst between two points, or nil. Leaves and plants let it through."
  [^Level level from to]
  (let [^BlockHitResult hit (.clip level (ClipContext. (vec3 from) (vec3 to) ClipContext$Block/COLLIDER
                                                       ClipContext$Fluid/NONE (CollisionContext/empty)))]
    (when (and (= HitResult$Type/BLOCK (.getType hit))
               (not (instance? LeavesBlock (.getBlock (.getBlockState level (.getBlockPos hit))))))
      (vec3-> (.getLocation hit)))))

(defn- travel
  "What happens to a burst of that kind from `pos` as it turns `age` ticks old:
  [:flying], [:landed pos], [:splashed point], [:faded point], or [:lost] if it strays out of the loaded world."
  [^Level level kind pos dir age]
  (let [at (fn [age] (mapv + pos (rules/burst-offset dir age)))
        to (at age)
        in (block-of to)]
    (cond
      (not (.isLoaded level (->pos in)))                    [:lost]
      (zero? (rules/burst-mana kind age))                        [:faded to]
      (and (not= in pos) (receivers (role-at level in)))    [:landed in]
      :else (if-let [wall (wall-between level (at (max 0 (dec (long age)))) to)]
              [:splashed wall]
              [:flying]))))

(defn landing
  "The receiver a burst from `pos` would reach, or nil."
  [level pos dir]
  (when-let [kind (kind-at level pos)]
    (loop [age 0]
      (let [[outcome where] (travel level kind pos dir age)]
        (case outcome
          :flying (recur (inc age))
          :landed where
          nil)))))

;; --- senses ---------------------------------------------------------------

(defn- crops [level pos reach]
  (into []
        (filter (fn [p]
                  (let [s (block-state level p)
                        b (.getBlock s)]
                    (and (instance? CropBlock b) (not (.isMaxAge ^CropBlock b s))))))
        (cube pos reach 1)))

(defn- burn-time
  "How long an item burns in a plain furnace, 0 if it does not. Things that leave a bucket behind do not count."
  [^ServerLevel level ^ItemStack stack]
  (let [^CookingFuel fuel (.get stack DataComponents/COOKING_FUEL)]
    (if (and fuel (nil? (.getCraftingRemainder stack)))
      (let [params  (.create (LootParams$Builder. level) LootContextParamSets/EMPTY)
            context ^LootContext (.create (LootContext$Builder. params) (Optional/empty))]
        (long (.get (.burnTime fuel) context (int 0))))
      0)))

(defn- item-id [^ItemStack stack] (str (.getKey BuiltInRegistries/ITEM (.getItem stack))))
(defn- item-named ^Item [id] (.getValue BuiltInRegistries/ITEM (Identifier/parse id)))

(defn- lying
  "Items in a box that have lain there for `settled` ticks, as (f stack) plus their :id, where that is not nil."
  [^ServerLevel level ^AABB box settled f]
  (into []
        (keep (fn [^ItemEntity item]
                (let [stack (.getItem item)]
                  (when (and (>= (.-tickCount item) (long settled)) (not (.isEmpty stack)))
                    (some-> (f stack) (assoc :id (.getId item)))))))
        (.getEntitiesOfClass level ItemEntity box)))

(defn- around ^AABB [pos reach] (.inflate (AABB. (->pos pos)) (double reach)))

(defn- fuel [level pos reach]
  (lying level (around pos reach) 20
         (fn [stack] (let [burn (long (burn-time level stack))] (when (pos? burn) {:burn burn})))))

(defn- food [level pos reach]
  (lying level (around pos reach) 20
         (fn [^ItemStack stack]
           (when-let [^FoodProperties food (.get stack DataComponents/FOOD)]
             {:item (item-id stack) :count (.getCount stack) :value (.nutrition food)}))))

(defn- items-in [level pos]
  (lying level (around pos 0) 10 (fn [^ItemStack stack] {:item (item-id stack) :count (.getCount stack)})))

(defn- cooks?
  "Whether a furnace holds something it can cook, with room for the result."
  [^ServerLevel level ^AbstractFurnaceBlockEntity furnace]
  (let [raw (.getItem furnace 0)]
    (when-not (.isEmpty raw)
      (let [input (SingleRecipeInput. raw)]
        (when-let [^RecipeHolder found (.orElse (.getRecipeFor (.-quickCheck furnace) input level) nil)]
          (let [cooked (.assemble ^AbstractCookingRecipe (.value found) input)
                done   (.getItem furnace 2)]
            (and (not (.isEmpty cooked))
                 (or (.isEmpty done)
                     (and (ItemStack/isSameItemSameComponents done cooked)
                          (<= (+ (.getCount done) (.getCount cooked)) (.getMaxStackSize done)))))))))))

(defn- coal
  "What the Hearthbell's heat behaves like. Fuel decides how fast a furnace works, and each kind asks it in its own way."
  ^ItemStack [] (ItemStack. Items/COAL))

(defn- furnaces
  "Furnaces with something to cook, `reach` to the sides and 2 up or down. Asks the chunks, which keep a list."
  [^ServerLevel level [x y z :as pos] reach]
  (let [chunks (fn [c] (range (bit-shift-right (- (long c) (long reach)) 4) (inc (bit-shift-right (+ (long c) (long reach)) 4))))]
    (vec (for [cx (chunks x), cz (chunks z)
               :let [chunk (.getChunkNow (.getChunkSource level) (int cx) (int cz))]
               :when chunk
               entity (vals (.getBlockEntities chunk))
               :when (instance? AbstractFurnaceBlockEntity entity)
               :let [^AbstractFurnaceBlockEntity furnace entity
                     at    (pos-> (.getBlockPos furnace))
                     [dx dy dz] (map #(abs (- (long %1) (long %2))) at pos)]
               :when (and (<= (long dx) (long reach)) (<= (long dy) 2) (<= (long dz) (long reach)) (cooks? level furnace))
               :let [data (.-dataAccess furnace)]]
           {:pos at :lit (.get data 0) :cook (.get data 2) :total (.get data 3)
            ;; Coal cooks 8 things.
            :burn (max 1 (quot (.getBurnDuration furnace level (coal)) 8))}))))

(defn- block-id [level pos] (str (.getKey BuiltInRegistries/BLOCK (.getBlock (block-state level pos)))))

(defn- distance-sq [a b] (reduce + (map #(let [d (- %1 %2)] (* d d)) a b)))

(defn- find-nearest [level pos {:keys [to within]}]
  (->> (cube pos within 3)
       (filter #(= to (role-at level %)))
       (sort-by #(distance-sq pos %))
       first))

(defn- linked
  "Remember the nearest block this plant works with. Only look again, now and then, when it is gone."
  [level pos state link]
  (cond
    (nil? link)                                                    state
    (and (:link state) (= (:to link) (role-at level (:link state)))) state
    (pos? (long (:search state 0)))                                (-> state (dissoc :link) (update :search dec))
    :else (if-let [found (find-nearest level pos link)]
            (-> state (assoc :link found) (dissoc :search))
            (-> state (dissoc :link) (assoc :search 4)))))

(defn- store-at [level pos]
  (when-let [e (living-at level pos)]
    {:pos pos :mana (rules/mana (.data e)) :room (rules/room (.kind e) (.data e))}))

(defn- sense [^Level level pos kind state]
  (let [{:keys [reach role]} (rules/kinds kind)]
    (cond-> {:now (.getGameTime level) :roll (.nextDouble (.getRandom level))}
      (:link state)                                        (assoc :link (store-at level (:link state)))
      (and (= kind :emberbell) (rules/hungry? state))      (assoc :fuel (fuel level pos reach))
      (and (= role :spreader) (rules/loaded? kind state))  (assoc :target (some->> (landing level pos (rules/aim state))
                                                                                   (store-at level)))
      (= role :pool)                                       (assoc :items (items-in level pos)
                                                                  :under (block-id level (update pos 1 dec)))
      (= kind :supperbell)                                 (assoc :food (food level pos reach))
      (= kind :hearthbell)                                 (assoc :furnaces (furnaces level pos reach))
      (= kind :rainbell)                                   (assoc :crops (crops level pos reach)))))

;; --- sights ---------------------------------------------------------------

(defn- wisp-of [color]
  (ColorParticleOption/create Wisp/TYPE (unchecked-int (bit-or 0xFF000000 (long color)))))

(defn- wisps
  "Send n motes from one point to another. Count 0 makes the client read the offsets as given."
  [^ServerLevel level from to color n]
  (let [opts   (wisp-of color)
        jitter #(* 0.18 (- (rand) 0.5))]
    (dotimes [_ n]
      (let [[x y z] (map #(+ (double %) (jitter)) from)
            [a b c] (map #(+ (double %) (* 2.0 (jitter))) to)]
        (.sendParticles level opts (double x) (double y) (double z) (int 0)
                        (double (- a x)) (double (- b y)) (double (- c z)) 1.0)))))

(defn- blossom [[x y z]] [(+ x 0.5) (+ y 0.7) (+ z 0.5)])
(defn- surface [[x y z] fullness] [(+ x 0.5) (+ y 0.15 (* 0.3 (double fullness))) (+ z 0.5)])
(defn- crown [[x y z]] [(+ x 0.5) (+ y 1.4) (+ z 0.5)])

(defn- splash
  "Motes thrown out from a point."
  [level from color n size]
  (dotimes [_ n]
    (wisps level from (mapv #(+ (double %) (* 2.0 (double size) (- (rand) 0.5))) from) color 1)))

(defn- sound! [^ServerLevel level pos ^SoundEvent sound volume pitch]
  (.playSound level nil (->pos pos) sound SoundSource/BLOCKS (float volume) (float pitch)))

(defn show-path
  "Lights up the line a burst would take: bright if it would land, red if it would not."
  [level pos]
  (let [kind  (kind-at level pos)
        dir   (rules/aim (.data (living-at level pos)))
        lands (landing level pos dir)
        hue   (if lands (color :sporecaster) 0xFF5A4A)]
    (loop [age 0]
      (when (= :flying (first (travel level kind pos dir age)))
        (when (zero? (mod age 3))
          (let [p (mapv + pos (rules/burst-offset dir age))] (wisps level p p hue 1)))
        (recur (inc age))))
    (some? lands)))

;; --- effects --------------------------------------------------------------

(defn- change-mana!
  "Returns how full the block is afterwards, or nil if there is none."
  [level pos f]
  (when-let [e (living-at level pos)]
    (let [kind  (.kind e)
          state (.data e)
          cap   (long (get-in rules/kinds [kind :cap]))]
      (.remember e (assoc state :mana (max 0 (min cap (long (f (rules/mana state)))))) true)
      (rules/fullness kind (.data e)))))

(defmulti perform! (fn [_level _kind _pos [effect]] effect))

(defn- take-item!
  "Removes n from an item lying in the world. Returns where it was, or nil if it is gone."
  [^ServerLevel level id n]
  (let [item (.getEntity level (int id))]
    (when (instance? ItemEntity item)
      (let [^ItemEntity item item
            rest (.copy (.getItem item))]
        (.shrink rest (int n))
        (if (.isEmpty rest) (.discard item) (.setItem item rest))
        [(.getX item) (+ (.getY item) 0.2) (.getZ item)]))))

(defmethod perform! :eat [^ServerLevel level _kind pos [_ id]]
  (when-let [[x y z :as from] (take-item! level id 1)]
    (.sendParticles level ParticleTypes/FLAME (double x) (double y) (double z) (int 6) 0.1 0.1 0.1 0.01)
    (wisps level from (blossom pos) (color :emberbell) 5)
    (sound! level pos SoundEvents/FIRECHARGE_USE 0.3 1.6)))

(def ^:private sparks [0x5CE0D8 0xB48CFF 0xFF8FC8 0xFFF2B0])

(defmethod perform! :infuse [^ServerLevel level _kind pos [_ id makes n]]
  (when-let [[x y z :as from] (take-item! level id n)]
    (let [item       (item-named makes)
          [px py pz] (middle pos)
          up         [px (+ (double py) 1.0) pz]]
      ;; It leaps out of the mana and falls back in, ready to be picked up.
      (.addFreshEntity level (doto (ItemEntity. level (double px) (double py) (double pz) (ItemStack. item (int n)) 0.0 0.25 0.0)
                               (.setDefaultPickUpDelay)))
      ;; Mana spirals in from the rim, then bursts upwards in every colour.
      (dotimes [i 12]
        (let [a (* 2.0 Math/PI (/ i 12.0))]
          (wisps level [(+ (double px) (* 0.65 (Math/cos a))) (+ (double py) 0.1) (+ (double pz) (* 0.65 (Math/sin a)))]
                 from (color :stillpool) 1)))
      (doseq [hue sparks] (splash level up hue 3 0.9) (wisps level from up hue 1))
      (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 1.0 (+ 0.7 (* 0.3 (rand))))
      (sound! level pos SoundEvents/BREWING_STAND_BREW 0.35 1.7))))

(defmethod perform! :refuse [level _kind _pos [_ id]]
  ;; Red, like the twig's line when a shot will not land.
  (let [item (.getEntity ^ServerLevel level (int id))]
    (when item
      (let [from [(.getX item) (+ (.getY item) 0.35) (.getZ item)]]
        (wisps level from (update from 1 + 0.35) 0xFF5A4A 1)))))

(defn- crumbs! [^ServerLevel level [x y z] item n]
  (let [item (item-named item)]
    ;; Air, if it came from a mod that has since been removed. Air has no crumbs.
    (when-not (= Items/AIR item)
      (.sendParticles level (ItemParticleOption. ParticleTypes/ITEM item)
                      (double x) (double y) (double z) (int n) 0.12 0.08 0.12 0.04))))

(defmethod perform! :swallow [level kind pos [_ id n]]
  (when-let [from (take-item! level id n)]
    (wisps level from (blossom pos) (color kind) 6)
    (sound! level pos (.value ^Holder SoundEvents/GENERIC_EAT) 0.6 0.7)))

(defmethod perform! :munch [level _kind pos [_ item]]
  (crumbs! level (blossom pos) item 5)
  (sound! level pos (.value ^Holder SoundEvents/GENERIC_EAT) 0.35 (+ 0.9 (* 0.2 (rand)))))

(defmethod perform! :spoil [^ServerLevel level _kind _pos [_ id n]]
  (when-let [[x y z] (take-item! level id n)]
    (.sendParticles level ParticleTypes/SMOKE (double x) (double y) (double z) (int 12) 0.12 0.08 0.12 0.01)))

(defmethod perform! :burp [level kind pos [_ note]]
  ;; The better it liked the menu, the higher the note and the bigger the cloud.
  (let [note (long note)
        from (blossom pos)]
    (sound! level pos SoundEvents/PLAYER_BURP 0.8 (max 0.5 (Math/pow 2.0 (/ note 12.0))))
    (splash level (update from 1 + 0.4) (color kind) (max 2 (+ 5 (* 3 note))) 0.8)))

(defmethod perform! :stoke [^ServerLevel level kind pos [_ at burn hurry]]
  (let [furnace (.getBlockEntity level (->pos at))]
    (when (instance? AbstractFurnaceBlockEntity furnace)
      (let [^AbstractFurnaceBlockEntity furnace furnace
            data  (.-dataAccess furnace)
            state (block-state level at)
            lit   (+ (.get data 0) (long burn))]
        (when (pos? (long burn))
          (.set data 0 (int lit))
          (.set data 1 (int lit))
          ;; As when it lights by itself: the new heat sets the pace, and what is half done stays half done.
          (set! (.-speedMultiplier furnace) (.getSpeedMultiplier furnace level (coal)))
          (let [before (max 1 (.get data 3))
                total  (AbstractFurnaceBlockEntity/getTotalCookTime level furnace)]
            (.set data 2 (int (quot (* (.get data 2) total) before)))
            (.set data 3 (int total)))
          (when-not (.getValue state AbstractFurnaceBlock/LIT)
            (.setBlockAndUpdate level (->pos at) (.setValue state AbstractFurnaceBlock/LIT true)))
          (wisps level (blossom pos) (middle at) (color kind) 8)
          (sound! level at SoundEvents/FIRECHARGE_USE 0.25 1.3))
        (.set data 2 (int (max (.get data 2) (min (+ (.get data 2) (long hurry)) (- (.get data 3) 2)))))
        (.setChanged furnace)
        ;; Now and then a spark, so that you can see which plant is at work.
        (when (< (rand) 0.35) (wisps level (blossom pos) (middle at) (color kind) 1))))))

(defmethod perform! :give [level kind pos [_ to amount]]
  (when (change-mana! level to #(+ (long %) (long amount)))
    (wisps level (blossom pos) (middle to) (color kind) 3)))

(defmethod perform! :fire [level kind pos _]
  (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.9 1.5)
  (splash level (mapv + pos (rules/burst-offset (rules/aim (.data (living-at level pos))) 0)) (color kind) 5 0.5))

(defmethod perform! :take [level _kind pos [_ from amount]]
  (when-let [full (change-mana! level from #(- (long %) (long amount)))]
    (wisps level (surface from full) (blossom pos) (color :stillpool) 6)))

(defmethod perform! :rain [^ServerLevel level kind pos [_ crop]]
  (let [state (block-state level crop)
        ^CropBlock block (.getBlock state)
        [x y z] (crown crop)]
    (.setBlock level (->pos crop) (.getStateForAge block (int (inc (.getAge block state)))) Block/UPDATE_CLIENTS)
    (wisps level (blossom pos) (crown crop) (color kind) 7)
    (.sendParticles level ParticleTypes/FALLING_WATER (double x) (double (+ y 0.1)) (double z) (int 10) 0.3 0.05 0.3 0.0)))

(defn- shimmer
  "Client side: motes drift up off a pool, more of them the fuller it is."
  [^Level level pos ^LivingBlockEntity self]
  (let [full (rules/fullness (.kind self) (.data self))]
    (when (and (pos? full) (< (rand) (+ 0.06 (* 0.2 full))))
      (let [[x y z] (surface pos full)
            spread  #(* 0.6 (- (rand) 0.5))]
        (.addParticle level (wisp-of (color :stillpool))
                      (double (+ x (spread))) (double y) (double (+ z (spread)))
                      0.0 (double (+ 0.5 (rand))) 0.0)))))

(defn- embers
  "Client side: a flame now and then over a bell that is burning something."
  [^Level level pos ^LivingBlockEntity self]
  (when (and (pos? (long (:burn (.data self) 0))) (< (rand) 0.12))
    (let [[x y z] (blossom pos)
          spread  #(* 0.25 (- (rand) 0.5))]
      (.addParticle level ParticleTypes/SMALL_FLAME (double (+ x (spread))) (double y) (double (+ z (spread))) 0.0 0.01 0.0))))

(defn- trail
  "Client side: motes shed by a burst as it flies."
  [^Level level pos ^LivingBlockEntity self]
  (when-let [{:keys [dir born]} (:shot (.data self))]
    (let [age (- (.getGameTime level) (long born))]
      (when (< -1 age (rules/burst-lifetime (.kind self)))
        (let [[x y z] (mapv + pos (rules/burst-offset dir age))
              drift   #(* 0.5 (- (rand) 0.5))]
          (.addParticle level (wisp-of (color :sporecaster)) (double x) (double y) (double z)
                        (double (drift)) (double (drift)) (double (drift))))))))

;; --- the tick -------------------------------------------------------------

(defn- fly!
  "Follows this caster's burst for one tick, and gives its mana to whatever it reaches."
  [^ServerLevel level pos ^LivingBlockEntity self]
  (when-let [{:keys [dir born]} (:shot (.data self))]
    (let [kind (.kind self)
          age  (- (.getGameTime level) (long born))
          hue  (color :sporecaster)
          end! #(.remember self (dissoc (.data self) :shot) true)]
      (if-not (<= 0 age (rules/burst-lifetime kind))
        ;; Only possible if nobody was near enough to keep the garden running, or the world's clock was set back.
        ;; Take the mana back.
        (do (end!) (change-mana! level pos #(+ (long %) (rules/burst-load kind))))
        (let [[outcome where] (travel level kind pos dir age)]
          (case outcome
            :flying   nil
            :landed   (let [full (change-mana! level where #(+ (long %) (rules/burst-mana kind age)))]
                        (end!)
                        (splash level (if (= :pool (role-at level where)) (surface where full) (middle where)) hue 9 0.8)
                        (sound! level where SoundEvents/AMETHYST_BLOCK_CHIME 0.6 0.9))
            :splashed (do (end!) (splash level where hue 9 0.8))
            :faded    (do (end!) (splash level where hue 2 0.4))
            :lost     (end!)))))))

(defn- due?
  "Neighbours beat on different ticks, so a big garden never works all at once."
  [^Level level ^BlockPos pos]
  (zero? (mod (+ (.getGameTime level) (.hashCode pos)) (long rules/beat))))

(defn- live! [^ServerLevel level pos kind ^LivingBlockEntity self]
  (let [before          (.data self)
        state           (linked level pos before (get-in rules/kinds [kind :link]))
        [state effects] (rules/step kind state (sense level pos kind state))
        burning?        #(pos? (long (:burn % 0)))]
    (.remember self state (or (= :pool (rules/role kind))
                              (not= (:shot before) (:shot state))
                              (not= (burning? before) (burning? state))))
    (run! #(perform! level kind pos %) effects)))

(defn tick [^Level level ^BlockPos block-pos ^LivingBlockEntity self]
  (let [kind (.kind self)
        pos  (pos-> block-pos)]
    (if (.isClientSide level)
      (case (rules/role kind)
        :pool      (shimmer level pos self)
        :generator (embers level pos self)
        :spreader  (trail level pos self)
        nil)
      (do
        (when (= :spreader (rules/role kind)) (fly! level pos self))
        (when (due? level block-pos) (live! level pos kind self))))))

;; --- hands ----------------------------------------------------------------

(defn aim-at!
  "Turns the caster at `pos` towards a point. Returns whether a burst would now land somewhere."
  [level pos point]
  (when-let [self (living-at level pos)]
    (when-let [dir (rules/direction (middle pos) point)]
      (.remember self (assoc (.data self) :aim dir) true)
      (show-path level pos))))

(defn greet
  "A caster answers the twig: motes from its mouth to the hand, and its line lit up."
  [level pos hand]
  (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.7 2.0)
  (wisps level (middle pos) hand (color :sporecaster) 8)
  (show-path level pos))

(defn placed
  "A new caster faces the way its planter does, level with the ground."
  [^Level level ^BlockPos block-pos ^LivingEntity planter]
  (let [self (living-at level (pos-> block-pos))]
    (when (and planter (= :spreader (some-> self .kind rules/role)))
      (let [yaw (Math/toRadians (.getYRot planter))]
        (.remember self (assoc (.data self) :aim [(- (Math/sin yaw)) 0.0 (Math/cos yaw)]) true)))))

;; --- copper ---------------------------------------------------------------

(defn- turn!
  "Changes a copper block's age or wax. It never holds more than it now can."
  [^Level level ^BlockPos block-pos ^BlockState state]
  (.setBlockAndUpdate level block-pos state)
  (change-mana! level (pos-> block-pos) identity))

(defn green!
  "Now and then copper greens a little, unless waxed. Never with a burst in the air, whose worth would change."
  [^BlockState state ^ServerLevel level ^BlockPos block-pos]
  (let [pos (pos-> block-pos)]
    (when (and (< (rand) (double rules/green-odds)) (nil? (some-> (living-at level pos) .data :shot)))
      (turn! level block-pos (.setValue state CopperBlock/GREEN (int (inc (int (.getValue state CopperBlock/GREEN))))))
      (splash level (middle pos) 0x6FC2A0 4 0.8))))

(defn- tend
  "What an item does to copper, as in vanilla: [new state, sound, particles], or nil."
  [^ItemStack stack ^BlockState state]
  (let [green (int (.getValue state CopperBlock/GREEN))
        waxed (.getValue state CopperBlock/WAXED)]
    (cond
      (.is stack Items/HONEYCOMB) (when-not waxed
                                    [(.setValue state CopperBlock/WAXED true) SoundEvents/HONEYCOMB_WAX_ON LevelEvent/PARTICLES_WAX_ON])
      (.is stack ItemTags/AXES)   (cond
                                    waxed        [(.setValue state CopperBlock/WAXED false) SoundEvents/AXE_WAX_OFF LevelEvent/PARTICLES_WAX_OFF]
                                    (pos? green) [(.setValue state CopperBlock/GREEN (int (dec green))) SoundEvents/AXE_SCRAPE LevelEvent/PARTICLES_SCRAPE]))))

(defn touch-copper
  "Honeycomb keeps copper as it is. An axe takes off first the wax and then the green."
  [^ItemStack stack state ^Level level ^BlockPos block-pos ^Player player hand]
  (when-let [[next sound particles] (tend stack state)]
    (when-not (.isClientSide level)
      (turn! level block-pos next)
      (sound! level (pos-> block-pos) (.value ^Holder sound) 1.0 1.0)
      (.levelEvent level nil (int particles) block-pos (int 0))
      (if (.is stack Items/HONEYCOMB) (.consume stack 1 player) (.hurtAndBreak stack 1 player ^InteractionHand hand)))
    InteractionResult/SUCCESS))
