(ns gloamroot.world
  "The seam between the rules and a real Minecraft level. Server thread only."
  (:require [gloamroot.infusions :refer [infusion]]
            [gloamroot.loader :as loader]
            [gloamroot.rules :as rules])
  (:import (java.util Optional UUID)
           (net.minecraft.core BlockPos Direction Holder)
           (net.minecraft.core.component DataComponents)
           (net.minecraft.core.particles ColorParticleOption ItemParticleOption ParticleTypes)
           (net.minecraft.core.registries BuiltInRegistries)
           (net.minecraft.resources Identifier)
           (net.minecraft.server.level ServerLevel ServerPlayer)
           (net.minecraft.sounds SoundEvent SoundEvents SoundSource)
           (net.minecraft.tags ItemTags)
           (net.minecraft.world Container InteractionHand InteractionResult WorldlyContainer)
           (net.minecraft.world.entity LivingEntity)
           (net.minecraft.world.entity.decoration ItemFrame)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.entity.player Player)
           (net.minecraft.world.food FoodProperties)
           (net.minecraft.world.item BlockItem Item ItemStack Items)
           (net.minecraft.world.item.component CookingFuel)
           (net.minecraft.world.item.context DirectionalPlaceContext)
           (net.minecraft.world.item.crafting AbstractCookingRecipe RecipeHolder SingleRecipeInput)
           (net.minecraft.world.level ChunkPos ClipContext ClipContext$Block ClipContext$Fluid Level)
           (net.minecraft.world.level.block AbstractFurnaceBlock Block Blocks BonemealSource BonemealableBlock HopperBlock LeavesBlock LevelEvent
                                            NyliumBlock SpreadingSnowyBlock VegetationBlock)
           (net.minecraft.world.level.block.entity AbstractFurnaceBlockEntity HopperBlockEntity)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.storage.loot LootContext LootContext$Builder LootParams$Builder)
           (net.minecraft.world.level.storage.loot.parameters LootContextParamSets)
           (net.minecraft.world.phys AABB BlockHitResult HitResult$Type Vec3)
           (net.minecraft.world.phys.shapes CollisionContext)
           (gloamroot.shell CopperBlock LivingBlockEntity PoolBlockEntity Wisp)))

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

(def ^:private flowers "What a burst flies through, as long as something of the other kind lies further on." #{:consumer :gatherer :planter})
(def ^:private stores #{:pool :spreader :splitter})
(def receivers (into stores flowers))

(defn- wall-between
  "Where something solid stops a burst between two points, and which block it is, or nil. Leaves and plants let it through."
  [^Level level from to]
  (let [^BlockHitResult hit (.clip level (ClipContext. (vec3 from) (vec3 to) ClipContext$Block/COLLIDER
                                                       ClipContext$Fluid/NONE (CollisionContext/empty)))]
    (when (and (= HitResult$Type/BLOCK (.getType hit))
               (not (instance? LeavesBlock (.getBlock (.getBlockState level (.getBlockPos hit))))))
      [(vec3-> (.getLocation hit)) (pos-> (.getBlockPos hit))])))

(def ^:private teeth "A bite is as good as any of these." (delay (mapv #(ItemStack. ^Item %) [Items/DIAMOND_PICKAXE Items/DIAMOND_AXE Items/DIAMOND_SHOVEL Items/DIAMOND_HOE])))

(defn- soft?
  "Whether a burst that bites can get through a block: whatever diamond tools can, but nothing that holds mana."
  [^Level level pos]
  (let [state (block-state level pos)]
    (and (nil? (living-at level pos))
         (<= 0.0 (.getDestroySpeed state level (->pos pos)))
         (or (not (.requiresCorrectToolForDrops state))
             (boolean (some #(.isCorrectToolForDrops ^ItemStack % state) @teeth))))))

(defn- glide
  "What happens to a burst of that kind from `pos` as it turns `age` ticks old, if only those `takers` can stop it:
  [:flying], [:landed pos], [:biting pos], [:splashed point], [:faded point], or [:lost] if it strays out of the loaded
  world. To look `ahead`, one that bites sees through what it would cut, or a caster would wait behind a tree for ever."
  [^Level level kind pos shot takers age ahead?]
  (let [at (fn [age] (mapv + pos (rules/burst-offset (:dir shot) age)))
        to (at age)
        in (block-of to)]
    (cond
      (not (.isLoaded level (->pos in)))                    [:lost]
      (zero? (rules/carried kind shot age))                 [:faded to]
      (and (not= in pos) (takers (role-at level in)))       [:landed in]
      :else (if-let [[point wall] (wall-between level (at (max 0 (dec (long age)))) to)]
              (cond
                (not (and (:fitted shot) (soft? level wall))) [:splashed point]
                ahead?                                        [:flying]
                (rules/bites? kind shot age)                  [:biting wall]
                :else                                         [:splashed point])
              [:flying]))))

(defn- travel
  "What happens to a burst as it turns `age` ticks old, in the words of `glide`. A flower catches it only if it would reach
  no pool, caster or Forkthorn beyond."
  [level kind pos shot age ahead?]
  (let [[outcome where :as found] (glide level kind pos shot receivers age ahead?)]
    (if (and (= :landed outcome) (flowers (role-at level where)))
      (let [[further] (first (drop-while #(= :flying (first %)) (map #(glide level kind pos shot stores % true) (iterate inc (inc (long age))))))]
        (if (= :landed further) [:flying] found))
      found)))

(defn- would-fire "The burst a block would send that way." [level pos dir]
  (if-let [worn (:fitted (.data (living-at level pos)))] {:dir dir :fitted worn} {:dir dir}))

(defn- arrival
  "The receiver a burst from `pos` would reach and what it would still carry, as {:pos :load}, or nil."
  [level pos dir]
  (when-let [kind (kind-at level pos)]
    (loop [age 0]
      (let [[outcome where] (travel level kind pos (would-fire level pos dir) age true)]
        (case outcome
          :flying (recur (inc age))
          :landed {:pos where :load (rules/burst-mana kind age)}
          nil)))))

(defn landing "The receiver a burst from `pos` would reach, or nil." [level pos dir] (:pos (arrival level pos dir)))

;; --- senses ---------------------------------------------------------------

(defn- azalea? "What grows no other way than by bone meal." [^BlockState state] (or (.is state Blocks/AZALEA) (.is state Blocks/FLOWERING_AZALEA)))
(defn- cane? "What grows, but is not a plant to Minecraft." [^BlockState state] (or (.is state Blocks/SUGAR_CANE) (.is state Blocks/CACTUS)))

(defn- mealable? [^Level level pos ^BlockState state]
  (let [block (.getBlock state)]
    (and (instance? BonemealableBlock block) (.isValidBonemealTarget ^BonemealableBlock block level (->pos pos) state BonemealSource/INTERACTION))))

(defn- grows?
  "Whether a Rainbell can hurry something along: any plant that Minecraft grows bit by bit, but not grass over earth."
  [level pos ^BlockState state]
  (let [block (.getBlock state)]
    (and (not (.isAir state))
         (not (instance? SpreadingSnowyBlock block))
         (not (instance? NyliumBlock block))
         (not (.is state Blocks/MANGROVE_LEAVES))
         (if (azalea? state)
           (mealable? level pos state)
           (and (.isRandomlyTicking state)
                (or (instance? VegetationBlock block) (cane? state) (mealable? level pos state)))))))

(defn- crops
  "What a Rainbell happens upon. Each time it picks a column at random, and the topmost plant in it."
  [^Level level [x y z] {:keys [area tall tries]}]
  (let [reach  (long (first area))
        random (.getRandom level)
        stray  #(- (.nextInt random (int (inc (* 2 reach)))) reach)]
    (into []
          (keep (fn [_]
                  (let [x (+ (long x) (long (stray))) z (+ (long z) (long (stray)))]
                    (first (for [dy (range tall -2 -1)
                                 :let [at [x (+ (long y) (long dy)) z]]
                                 :when (grows? level at (block-state level at))]
                             at)))))
          (range tries))))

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
(defn stack-named "One of an item, or an empty stack if its mod is gone." ^ItemStack [id] (ItemStack. (item-named id)))

(def ^:private made "What a pool marks the things with that it has made. A tag, as Minecraft saves those by itself." "gloamroot.made")
(def spared "What a crate marks the things with that it drops while redstone reaches it." "gloamroot.spared")

(defn- lying
  "Items in a box as (f stack) plus their :id, where that is not nil. `ripe` says how many ticks longer than they must they
  have lain there."
  [^ServerLevel level ^AABB box ripe f]
  (into []
        (keep (fn [^ItemEntity item]
                (let [stack (.getItem item)]
                  (when (and (<= 0 (long (ripe item))) (not (.isEmpty stack)))
                    (some-> (f stack) (assoc :id (.getId item)))))))
        (.getEntitiesOfClass level ItemEntity box)))

(defn- around ^AABB [pos [reach rise]] (.inflate (AABB. (->pos pos)) (double reach) (double rise) (double reach)))
(defn- inside ^AABB [pos] (AABB. (->pos pos)))

(defn- below [pos] (update pos 1 dec))

(defn- soil [level pos]
  (let [under (block-state level (below pos))]
    (cond (.is under Blocks/PODZOL) :podzol, (.is under Blocks/MYCELIUM) :mycelium)))

(defn- lain "How many more ticks than it must a thing has lain there for a plant on that soil. Less than none is too few."
  ^long [kind soil ^ItemEntity item]
  (let [tags (.entityTags item)]
    (- (.-tickCount item)
       (rules/patience kind soil (.contains tags made))
       (if (.contains tags spared) (long rules/reprieve) 0))))

(defn- loose? "Whether a plant may carry a thing off. Some may never be picked up, and another mod may be holding one where it lies."
  [^ItemEntity item]
  (not (or (= 32767 (.-pickupDelay item)) (loader/held-in-place? item))))

(defn- fuel [level pos area]
  (lying level (around pos area) (partial lain :emberbell (soil level pos))
         (fn [stack] (let [burn (long (burn-time level stack))] (when (pos? burn) {:burn burn})))))

(defn- food [level pos area]
  (lying level (around pos area) (partial lain :supperbell (soil level pos))
         (fn [^ItemStack stack]
           (when-let [^FoodProperties food (.get stack DataComponents/FOOD)]
             {:item (item-id stack) :count (.getCount stack) :value (.nutrition food)}))))

(defn- heaps
  "What a pool has made that still lies in it, or is in the air over it."
  [^ServerLevel level pos ^ItemStack makes]
  (into []
        (filter (fn [^ItemEntity item] (ItemStack/isSameItemSameComponents makes (.getItem item))))
        (.getEntitiesOfClass level ItemEntity (.expandTowards (inside pos) 0.0 1.0 0.0))))

(defn- times-over
  "How many more times a pool may make something by itself. When a full stack lies there it stops, or it would
  go on all night with nobody to pick any of it up."
  [level pos ^ItemStack makes]
  (let [there (reduce + (map (fn [^ItemEntity item] (.getCount (.getItem item))) (heaps level pos makes)))]
    (max 0 (quot (- (.getMaxStackSize makes) (long there)) (.getCount makes)))))

(defn- fed "What a hopper put in a pool, or nil." ^ItemStack [^PoolBlockEntity pool]
  (let [stack (.getItem pool PoolBlockEntity/IN)] (when-not (.isEmpty stack) stack)))

(defn- offers
  "What a pool could change. What lies in it goes first, as whoever threw it in may be waiting."
  [level pos]
  (let [under (block-state level (below pos))
        offer (fn [^ItemStack stack] (some-> (infusion level stack under) (assoc :count (.getCount stack))))
        found (lying level (inside pos) (fn [^ItemEntity item] (- (.-tickCount item) 10)) offer)]
    (if-let [more (some-> (fed (living-at level pos)) offer)]
      (conj found (assoc more :id :slot :room (times-over level pos (:makes more))))
      found)))

(defn takes?
  "Whether a pool can change this, for no more mana than it can ever hold. A hopper may put nothing else in it."
  [^PoolBlockEntity pool stack]
  (let [level (.getLevel pool)]
    (and (instance? ServerLevel level)
         (if-let [{:keys [price]} (infusion level stack (block-state level (below (pos-> (.getBlockPos pool)))))]
           (<= (long price) (rules/capacity (.kind pool)))
           false))))

(defn- stuck? [level pos]
  (let [pool (living-at level pos)]
    (if-let [stack (fed pool)] (not (takes? pool stack)) false)))

(defn- container-beside
  "What a plant touches on that side, if it holds things."
  ^Container [^Level level pos ^Direction side]
  (let [there (.relative (->pos pos) side)]
    (when (.isLoaded level there) (HopperBlockEntity/getContainerAt level there))))

(defn- space?
  "Whether a container would take an item through one face."
  [^Container box ^ItemStack stack ^Direction face]
  (let [sided (when (instance? WorldlyContainer box) box)
        slots (if sided (.getSlotsForFace ^WorldlyContainer sided face) (range (.getContainerSize box)))]
    (boolean
     (some (fn [slot]
             (let [slot  (int slot)
                   there (.getItem box slot)]
               (and (or (.isEmpty there) (ItemStack/isSameItemSameComponents there stack))
                    (< (.getCount there) (.getMaxStackSize box stack))
                    (.canPlaceItem box slot stack)
                    (or (nil? sided) (.canPlaceItemThroughFace ^WorldlyContainer sided slot stack face)))))
           slots))))

(defn- homes
  "The containers something may go in, in turn: those whose item frames say so, and then those that have none."
  [boxes mode ^ItemStack stack]
  (->> boxes
       (filter (fn [{:keys [labels]}]
                 (rules/welcome? mode (boolean (some (fn [^ItemStack shown] (ItemStack/isSameItem stack shown)) labels)) (some? (seq labels)))))
       (sort-by (fn [{:keys [labels]}] (if (and (seq labels) (not= :any mode)) 0 1)))))

(defn- labels
  "What the item frames on a block show."
  [^Level level ^BlockPos at]
  (into []
        (comp (filter (fn [^ItemFrame frame] (= at (.relative (.getPos frame) (.getOpposite (.getDirection frame))))))
              (map (fn [^ItemFrame frame] (.getItem frame)))
              (remove (fn [^ItemStack shown] (.isEmpty shown))))
        (.getEntitiesOfClass level ItemFrame (.inflate (AABB. at) 0.5))))

(defn- boxes "The containers a plant touches, and what is on their labels. A pool is no chest." [level pos]
  (into []
        (keep (fn [^Direction side]
                (when-let [box (when-not (= :pool (role-at level (pos-> (.relative (->pos pos) side)))) (container-beside level pos side))]
                  {:side side :box box :labels (labels level (.relative (->pos pos) side))})))
        (Direction/values)))

(defn- wanted?
  "Whether something lies in a pool that will change it, now or once it has the mana."
  [level ^ItemEntity item]
  (let [there (living-at level (pos-> (.blockPosition item)))]
    (and (instance? PoolBlockEntity there) (takes? there (.getItem item)))))

(defn- litter
  "What lies about, has done so long enough, and would fit in a container the plant touches."
  [^ServerLevel level pos kind {:keys [mode]} area]
  (when-let [items (seq (.getEntitiesOfClass level ItemEntity (around pos area)))]
    (let [soil  (soil level pos)
          boxes (delay (boxes level pos))
          ;; A hundred of one thing that does not fit are looked at once.
          known (volatile! {})
          fits? (fn [^ItemStack stack]
                  (let [same (ItemStack/hashItemAndComponents stack)]
                    (when-not (contains? @known same)
                      (vswap! known assoc same (boolean (some (fn [{:keys [box ^Direction side]}] (space? box stack (.getOpposite side)))
                                                              (homes @boxes mode stack)))))
                    (@known same)))]
      (into []
            (keep (fn [^ItemEntity item]
                    (let [stack (.getItem item)]
                      (when (and (.isAlive item) (not (.isEmpty stack)) (<= 0 (lain kind soil item))
                                 (loose? item)
                                 (not (wanted? level item))
                                 (fits? stack))
                        (.getId item)))))
            items))))

(defn- placing
  "A block about to be put in a place by something that looks there from `from`."
  ^DirectionalPlaceContext [^Level level from to ^ItemStack stack]
  (let [[dx dy dz] (map - to from)]
    (DirectionalPlaceContext. level (->pos to) (Direction/getApproximateNearest (double dx) (double dy) (double dz)) stack Direction/UP)))

(defn- beds
  "Every place over the kind of block that lies under a Foxglove's soil."
  [^ServerLevel level pos state]
  (let [soil  (block-state level (below (below pos)))
        soil? (if (:exact state)
                (fn [^BlockState there] (identical? soil there))
                (fn [^BlockState there] (.is there (.getBlock soil))))
        [reach rise] (rules/plants :foxglove state)]
    (into [] (comp (filter #(soil? (block-state level %))) (map #(update % 1 inc))) (cube pos reach rise))))

(defn- bed
  "Where a Foxglove would plant something, picked at random from those. Empty ones come first, and then those where another of the same fits in, as with candles."
  [^ServerLevel level pos above ^ItemStack stack]
  (let [free?   (fn [at] (let [there (block-state level at)]
                           (or (.isAir there) (and (.canBeReplaced there) (not (.is stack (.asItem (.getBlock there))))))))
        more?   (fn [at] (.canBeReplaced (block-state level at) (placing level pos at stack)))
        pick    (fn [places] (when (seq places) (nth places (.nextInt (.getRandom level) (int (count places))))))]
    (or (pick (filterv free? above)) (pick (filterv more? above)))))

(defn- seeds
  "What lies about and could be planted, as [id where]. An item frame on the block under a Foxglove's soil says what it may take."
  [^ServerLevel level pos kind state area]
  (when-let [items (seq (.getEntitiesOfClass level ItemEntity (around pos area)))]
    (let [soil   (soil level pos)
          labels (labels level (->pos (below (below pos))))
          beds   (delay (beds level pos state))]
      (into []
            (keep (fn [^ItemEntity item]
                    (let [stack (.getItem item)]
                      (when (and (.isAlive item) (instance? BlockItem (.getItem stack)) (<= 0 (lain kind soil item))
                                 (loose? item)
                                 (not (wanted? level item))
                                 (rules/welcome? nil (boolean (some (fn [^ItemStack shown] (ItemStack/isSameItem stack shown)) labels)) (some? (seq labels))))
                        (when-let [at (bed level pos @beds stack)] [(.getId item) at])))))
            items))))

(defn- ripe?
  "Whether something has just now lain there long enough for a plant that takes things."
  [^ServerLevel level pos kind state]
  (when (rules/alert? kind state)
    (when-let [items (seq (.getEntitiesOfClass level ItemEntity (around pos (rules/area kind state))))]
      (let [soil (soil level pos)]
        (some (fn [item] (zero? (lain kind soil item))) items)))))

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
  "Furnaces with something to cook. Asks the chunks, which keep a list."
  [^ServerLevel level [x y z :as pos] [reach rise]]
  (let [chunks (fn [c] (range (bit-shift-right (- (long c) (long reach)) 4) (inc (bit-shift-right (+ (long c) (long reach)) 4))))]
    (vec (for [cx (chunks x), cz (chunks z)
               :let [chunk (.getChunkNow (.getChunkSource level) (int cx) (int cz))]
               :when chunk
               entity (vals (.getBlockEntities chunk))
               :when (instance? AbstractFurnaceBlockEntity entity)
               :let [^AbstractFurnaceBlockEntity furnace entity
                     at    (pos-> (.getBlockPos furnace))
                     [dx dy dz] (map #(abs (- (long %1) (long %2))) at pos)]
               :when (and (<= (long dx) (long reach)) (<= (long dy) (long rise)) (<= (long dz) (long reach)) (cooks? level furnace))
               :let [data (.-dataAccess furnace)]]
           {:pos at :lit (.get data 0) :cook (.get data 2) :total (.get data 3)
            ;; Coal cooks 8 things.
            :burn (max 1 (quot (.getBurnDuration furnace level (coal)) 8))}))))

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
    {:pos pos :role (rules/role (.kind e)) :mana (rules/mana (.data e)) :room (rules/room (.kind e) (.data e))}))

(defn- target "Where a burst that way would land, with how much, and how much room there is." [level pos dir]
  (when-let [{:keys [pos] :as found} (arrival level pos dir)] (merge (store-at level pos) found)))

(defn- tap
  "The fullest pool that a caster touches, but not the one it is aimed at, or it would fire in circles."
  [level pos aimed]
  (let [pools (for [side (Direction/values)
                    :let [there (pos-> (.relative (->pos pos) ^Direction side))]
                    :when (and (not= there aimed) (= :pool (role-at level there)))]
                (store-at level there))]
    (when (seq pools) (apply max-key :mana pools))))

(defn- aim-sense
  "What a caster senses. Following its line is dear, so only when it could fire, or drink."
  [level pos kind state]
  (let [drink? (and (pos? (rules/room kind state)) (tap level pos nil))]
    (when (or drink? (rules/loaded? kind state))
      (let [found (target level pos (rules/aim state))]
        {:target found :tap (when (and drink? found) (tap level pos (:pos found)))}))))

(defn- arm-sense [level pos kind state]
  (for [dir   (rules/free-arms kind state)
        :let  [found (target level pos dir)]
        :when found
        :let  [there (living-at level (:pos found))]]
    (assoc found
           :dir dir
           :back? (and (= :spreader (rules/role (.kind there))) (= pos (landing level (:pos found) (rules/aim (.data there))))))))

(defn- powered? [^Level level pos] (.hasNeighborSignal level (->pos pos)))

(defn- sense [^Level level pos kind state between?]
  (let [role (rules/role kind)
        area (rules/area kind state)]
    (cond-> {:now (.getGameTime level) :roll (.nextDouble (.getRandom level)) :between? between?}
      (:link state)                                        (assoc :link (store-at level (:link state)))
      (and (= kind :emberbell) (rules/hungry? state))      (assoc :fuel (fuel level pos area))
      (= role :spreader)                                   (merge (aim-sense level pos kind state))
      (= role :splitter)                                   (assoc :targets (arm-sense level pos kind state))
      (= role :pool)                                       (assoc :items (offers level pos) :stuck? (stuck? level pos))
      (= kind :supperbell)                                 (assoc :food (food level pos area))
      (= kind :hearthbell)                                 (assoc :furnaces (furnaces level pos area))
      ;; Redstone stops these three.
      (and (= kind :broomsedge) (not (powered? level pos))) (assoc :litter (litter level pos kind state area))
      (and (= kind :foxglove) (not (powered? level pos)))   (assoc :seeds (seeds level pos kind state area))
      (and (= kind :rainbell) (not (powered? level pos)))   (assoc :crops (crops level pos (rules/kinds kind))))))

;; --- sights ---------------------------------------------------------------

(defn- wisp-of [color]
  (ColorParticleOption/create Wisp/TYPE (unchecked-int (bit-or 0xFF000000 (long color)))))

(defn- wisps
  "Send n motes from one point to another, all along the same line. Count 0 makes the client read the offsets as given."
  [^ServerLevel level from to color n]
  (let [opts    (wisp-of color)
        [x y z] from
        [a b c] (map - to from)]
    (dotimes [_ n]
      (.sendParticles level opts (double x) (double y) (double z) (int 0) (double a) (double b) (double c) 1.0))))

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

(defn- show-line [level pos dir hue ages]
  (let [kind (kind-at level pos)]
    (loop [age 0]
      (when (and (< age (long ages)) (= :flying (first (travel level kind pos (would-fire level pos dir) age true))))
        (when (zero? (mod age 3))
          (let [p (mapv + pos (rules/burst-offset dir age))] (wisps level p p hue 1)))
        (recur (inc age))))))

(defn show-path
  "Lights up the line a burst would take: bright if it would land, red if it would not."
  [level pos]
  (let [dir   (rules/aim (.data (living-at level pos)))
        lands (landing level pos dir)]
    (show-line level pos dir (if lands (color :strandcaster) 0xFF5A4A) 1000)
    (some? lands)))

(defn- show-arms
  "Lights up the ways a Forkthorn fires. One with nothing at its end is no mistake, so it only gets a short line."
  [level pos]
  (doseq [dir (rules/arms (.data (living-at level pos)))]
    (show-line level pos dir (color :strandcaster) (if (landing level pos dir) 1000 10))))

;; --- whose doing it is ----------------------------------------------------

(def ^:private nobody "Who answers for what no player set up, such as a caster from a command. No land is theirs."
  (UUID/nameUUIDFromBytes (.getBytes "gloamroot")))

(defn- allowed?
  "Whether the player with that id may change a place, as far as the game and other mods say: spawn protection, the world's
  border, and land that somebody has claimed. They need not be online. `ask` is the loader's question."
  [^ServerLevel level owner pos ask]
  (let [player ^ServerPlayer (loader/stand-in level (or owner nobody))
        at     (->pos pos)]
    (and (.mayInteract player level at) (ask level player at))))

(defn may-change? "Whether a player may change a block of a garden by hand." [level pos ^Player player]
  (allowed? level (.getUUID player) pos loader/may-break?))

(defn answer-for!
  "From now on this player answers for what a caster bites or a Foxglove plants. Whoever aims or fits a caster does, and not
  only whoever placed it, or a stranger could turn it on its owner's house."
  [level pos ^Player player]
  (when-let [self (living-at level pos)]
    (.remember self (assoc (.data self) :owner (.getUUID player)) false)))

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

(defn- leap!
  "Throws what a pool has made up out of the mana. It falls back in, ready to be picked up, and if it `lasts` it
  lies there until it is."
  [^ServerLevel level pos ^ItemStack makes n lasts?]
  (let [[x y z] (middle pos)]
    (loop [left (* (long n) (.getCount makes))]
      (when (pos? left)
        (let [some (min left (.getMaxStackSize makes))]
          (let [item (ItemEntity. level (double x) (double y) (double z) (.copyWithCount makes (int some)) 0.0 0.25 0.0)]
            (.setDefaultPickUpDelay item)
            (.addTag item made)
            (when lasts? (.setUnlimitedLifetime item))
            (.addFreshEntity level item))
          (recur (- left some)))))))

(defn- heap!
  "Adds to what a pool has already made, and makes the heap hop, or starts one. Nobody may be near, so it never rots."
  [^ServerLevel level pos ^ItemStack makes n]
  (if-let [^ItemEntity heap (first (heaps level pos makes))]
    (do (.setItem heap (.copyWithCount makes (int (+ (.getCount (.getItem heap)) (* (long n) (.getCount makes))))))
        (.setUnlimitedLifetime heap)
        (.setDeltaMovement heap 0.0 0.25 0.0)
        (set! (.-needsSync heap) true))
    (leap! level pos makes n true)))

(defn- swirl! "Mana spirals in from a pool's rim." [level pos to n]
  (let [[x y z] (middle pos)]
    (dotimes [i n]
      (let [a (* 2.0 Math/PI (/ i (double n)))]
        (wisps level [(+ (double x) (* 0.65 (Math/cos a))) (+ (double y) 0.1) (+ (double z) (* 0.65 (Math/sin a)))]
               to (color :stillpool) 1)))))

(defmethod perform! :infuse [^ServerLevel level kind pos [_ id makes n]]
  (let [^PoolBlockEntity pool (living-at level pos)]
    (if (= :slot id)
      ;; This may go on all day, so it is quieter.
      (do (.removeItem pool PoolBlockEntity/IN (int n))
          (heap! level pos makes n)
          (swirl! level pos (surface pos (rules/fullness kind (.data pool))) 4)
          (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.25 (+ 0.7 (* 0.3 (rand)))))
      (when-let [from (take-item! level id n)]
        (let [up (update (middle pos) 1 + 1.0)]
          (leap! level pos makes n false)
          ;; Then it bursts upwards in every colour.
          (swirl! level pos from 12)
          (doseq [hue sparks] (splash level up hue 3 0.9) (wisps level from up hue 1))
          (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 1.0 (+ 0.7 (* 0.3 (rand))))
          (sound! level pos SoundEvents/BREWING_STAND_BREW 0.35 1.7))))))

(defmethod perform! :refuse [^ServerLevel level kind pos [_ id]]
  ;; Red, like the twig's line when a shot will not land.
  (when-let [from (if (= :slot id)
                    (surface pos (rules/fullness kind (.data (living-at level pos))))
                    (when-let [item (.getEntity level (int id))]
                      [(.getX item) (+ (.getY item) 0.35) (.getZ item)]))]
    (wisps level from (update from 1 + 0.35) 0xFF5A4A 1)))

(defmethod perform! :spit [level _kind pos _]
  (let [^PoolBlockEntity pool (living-at level pos)
        stack (.removeItem pool PoolBlockEntity/IN (.getCount (.getItem pool PoolBlockEntity/IN)))]
    (leap! level pos stack 1 true)))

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
  (let [small? (= :splitter (rules/role kind))]
    (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME (if small? 0.35 0.9) (if small? 1.9 1.5))))

(defmethod perform! :take [level kind pos [_ from amount]]
  (when-let [full (change-mana! level from #(- (long %) (long amount)))]
    (wisps level (surface from full) (if (= :spreader (rules/role kind)) (middle pos) (blossom pos)) (color :stillpool) 6)))

(defn- put-in!
  "Puts up to n of an item in a container, one by one as a hopper does, for some slots hold no more than one.
  Returns how many went in."
  [box ^ItemStack stack n face]
  (loop [done 0]
    (if (and (< done (long n)) (.isEmpty (HopperBlockEntity/addItem nil box (.copyWithCount stack 1) face)))
      (recur (inc done))
      done)))

(defn- stow!
  "Puts a thing that lies in the world into those containers, one after another, for as long as they have room.
  Returns [where it was, the item, the side it went to first], or nil if none of it went in."
  [^ServerLevel level id boxes mode]
  (let [item (.getEntity level (int id))]
    (when (and (instance? ItemEntity item) (.isAlive item))
      (let [stack (.copy (.getItem ^ItemEntity item))
            what  (item-id stack)
            went  (reduce (fn [went {:keys [box ^Direction side]}]
                            (let [done (long (put-in! box stack (.getCount stack) (.getOpposite side)))]
                              (.shrink stack (int done))
                              (cond-> went (pos? done) (conj [side done]))))
                          [] (homes boxes mode stack))]
        (when (seq went)
          [(take-item! level id (reduce + (map second went))) what (ffirst went)])))))

(defn- tell-now!
  "Shows a block to the players near it at once. Minecraft would wait a tick, though it tells them straight away when a
  thing is gone, and then there would be a moment with neither."
  [^ServerLevel level pos ^LivingBlockEntity self]
  (let [packet (.getUpdatePacket self)]
    (doseq [^ServerPlayer player (.getPlayers (.-chunkMap (.getChunkSource level)) (ChunkPos/containing (->pos pos)) false)]
      (.send (.-connection player) packet))))

(defmethod perform! :sweep [^ServerLevel level kind pos [_ ids]]
  (let [boxes (boxes level pos)
        self  (living-at level pos)
        mode  (:mode (.data self))
        swept (into [] (keep #(stow! level % boxes mode)) ids)]
    (when (seq swept)
      ;; The client shows them fly in. It may be a hundred at once, so it only hears of a few.
      (.remember self (rules/swept (.data self) pos (for [[from what ^Direction to] swept] [what from [(.getStepX to) (.getStepY to) (.getStepZ to)]]) (.getGameTime level)) false)
      (tell-now! level pos self)
      (sound! level pos SoundEvents/ITEM_PICKUP 0.15 (+ 0.7 (* 0.4 (rand)))))))

(defmethod perform! :rain [^ServerLevel level kind pos [_ crop cost]]
  (let [at     (->pos crop)
        state  (block-state level crop)
        random (.getRandom level)
        [x y z] (crown crop)]
    ;; What was here may have grown into something else a moment ago.
    (when (grows? level crop state)
      (if (azalea? state)
        (let [^BonemealableBlock block (.getBlock state)]
          (when (and (< (.nextFloat random) 0.5) (.isBonemealSuccess block level random at state BonemealSource/INTERACTION))
            (.performBonemeal block level random at state BonemealSource/INTERACTION)))
        (.randomTick state level at random))
      (if (and (cane? state) (identical? state (block-state level crop)))
        ;; It is as tall as it gets, which Minecraft does not say beforehand, so that was for nothing.
        (change-mana! level pos #(+ (long %) (long cost)))
        (do (when (< (rand) 0.3) (wisps level (blossom pos) (crown crop) (color kind) 1))
            (.sendParticles level ParticleTypes/FALLING_WATER (double x) (double (- y 0.3)) (double z) (int 2) 0.25 0.05 0.25 0.0))))))

(defmethod perform! :plant [^ServerLevel level kind pos [_ seeds price]]
  ;; Not everything will stand everywhere, so it goes on to the next thing until one does.
  (when-not (some (fn [[id at]]
                    (let [item (.getEntity level (int id))]
                      (when (and (instance? ItemEntity item) (.isAlive item) (allowed? level (:owner (.data (living-at level pos))) at loader/may-place?))
                        (let [stack (.copyWithCount (.getItem ^ItemEntity item) 1)]
                          (when (.consumesAction (.place ^BlockItem (.getItem stack) (placing level pos at stack)))
                            (wisps level (take-item! level id 1) (blossom pos) (color kind) 3)
                            (wisps level (blossom pos) (middle at) (color kind) 5)
                            true)))))
                  seeds)
    (change-mana! level pos #(+ (long %) (long price)))))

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

;; --- the tick -------------------------------------------------------------

(defn- bite!
  "Cuts a block out of a burst's way, and leaves there what it drops. Returns whether it is gone."
  [^ServerLevel level pos hue]
  (let [at    (->pos pos)
        drops (Block/getDrops (block-state level pos) level at (.getBlockEntity level at) nil ItemStack/EMPTY)]
    (when (.destroyBlock level at false)
      (run! #(Block/popResource level at ^ItemStack %) drops)
      (splash level (middle pos) hue 5 0.5)
      true)))

(defn- cut-through!
  "Has a burst bite its way through whatever stops it just there. Returns the burst, which has less mana then, and what
  becomes of it next."
  [level pos ^LivingBlockEntity self shot age]
  (loop [shot shot]
    (let [kind (.kind self)
          [outcome where :as found] (travel level kind pos shot age false)]
      (cond
        (not= :biting outcome) [shot found]
        ;; The caster may have changed hands since it fired.
        (and (allowed? level (:owner shot) where loader/may-break?)
             (bite! level where (rules/tint shot)))
        (let [next (rules/bitten shot)]
          (.remember self (assoc (.data self) :shot next) true)
          (recur next))
        ;; It is somebody else's, or something else forbids it.
        :else                  [shot [:splashed (middle where)]]))))

(defn- fly!
  "Follows a block's bursts for one tick, and gives their mana to whatever they reach."
  [^ServerLevel level pos ^LivingBlockEntity self]
  (doseq [{:keys [dir born] :as shot} (rules/shots (.data self))]
    (let [kind (.kind self)
          age  (- (.getGameTime level) (long born))
          hue  (rules/tint shot)
          late? (not (<= 0 age (rules/burst-lifetime kind)))
          [shot [outcome where]] (if late? [shot] (cut-through! level pos self shot age))
          load (rules/carried kind shot age)
          end! #(.remember self (rules/spent (.data self) shot) true)]
      (if late?
        ;; Only possible if nobody was near enough to keep the garden running, or the world's clock was set back.
        ;; Take the mana back.
        (do (end!) (change-mana! level pos #(+ (long %) (rules/burst-load kind) (- (long (:bitten shot 0))))))
        (case outcome
          :flying   nil
          :landed   (let [full (change-mana! level where #(+ (long %) load))]
                      (end!)
                      (when-let [there (living-at level where)]
                        (case (rules/role (.kind there))
                          :splitter (.remember there (rules/fed (.data there) pos (.getGameTime level)) true)
                          :spreader (.remember there (rules/struck (.data there) (.kind there) {:dir dir :load load :now (.getGameTime level)}) true)
                          nil))
                      ;; Nothing splashes off a caster or a Forkthorn. It takes the burst in, and the client shows where it goes.
                      (when-not (#{:spreader :splitter} (role-at level where))
                        (splash level (if (= :pool (role-at level where)) (surface where full) (middle where)) hue 4 0.45))
                      (sound! level where SoundEvents/AMETHYST_BLOCK_CHIME 0.6 0.9))
          :splashed (do (end!) (splash level where hue 4 0.45))
          :faded    (do (end!) (splash level where hue 2 0.4))
          :lost     (end!))))))

(defn- drip!
  "A hopper under a pool takes what lies in it, as Minecraft's own would if the pool were not a container as well. It leaves
  what the pool is about to change."
  [^ServerLevel level pos]
  (let [under  (below pos)
        hopper (.getBlockEntity level (->pos under))]
    (when (and (instance? HopperBlockEntity hopper) (.getValue (block-state level under) HopperBlock/ENABLED))
      (some (fn [^ItemEntity item]
              (and (.isAlive item) (not (wanted? level item)) (HopperBlockEntity/addItem ^Container hopper item)))
            (.getEntitiesOfClass level ItemEntity (inside pos))))))

(def ^:private twig (delay (item-named "gloamroot:dowsing_twig")))

(defn- watched?
  "Whether somebody near could be looking at a block with the Dowsing Twig, which shows how full it is."
  [^ServerLevel level pos]
  (let [spot (vec3 (middle pos))]
    (boolean (some (fn [^Player player] (and (.isHolding player ^Item @twig) (< (.distanceToSqr player spot) 64.0)))
                   (.players level)))))

(defn- live! [^ServerLevel level pos kind ^LivingBlockEntity self between?]
  (let [before          (.data self)
        state           (if between? before (linked level pos before (get-in rules/kinds [kind :link])))
        [state effects] (rules/step kind state (sense level pos kind state between?))
        burning?        #(pos? (long (:burn % 0)))]
    (.remember self state (or (= :pool (rules/role kind))
                              (not= (rules/shots before) (rules/shots state))
                              (not= (burning? before) (burning? state))
                              (watched? level pos)))
    (run! #(perform! level kind pos %) effects)))

(defn offset "What sets a block's beats apart from its neighbours'. The client reckons with it too." [^BlockPos block-pos]
  (- (.hashCode block-pos)))

(defn tick [^Level level ^BlockPos block-pos ^LivingBlockEntity self]
  (let [kind (.kind self)
        pos  (pos-> block-pos)]
    (if (.isClientSide level)
      (case (rules/role kind)
        :pool      (shimmer level pos self)
        :generator (embers level pos self)
        nil)
      (do
        (when (rules/fires? kind) (fly! level pos self))
        (let [due? (rules/due? kind (.data self) (.getGameTime level) (offset block-pos))]
          (when (or due? (ripe? level pos kind (.data self))) (live! level pos kind self (not due?)))
          (when (and due? (= :pool (rules/role kind))) (drip! level pos)))))))

(defn signal "What a comparator reads off a block. Called by the shell." [^LivingBlockEntity self] (rules/signal (.kind self) (.data self)))

;; --- hands ----------------------------------------------------------------

(defn aim-at!
  "Turns the caster at `pos` towards a point. Returns whether a burst would now land somewhere."
  [level pos point]
  (when-let [self (living-at level pos)]
    (when-let [dir (rules/direction (middle pos) point)]
      (.remember self (assoc (.data self) :aim dir) true)
      (show-path level pos))))

(defn swing!
  "Turns a Forkthorn from a plus to an X, or back. It starts afresh, so it forgets what fed it."
  [^Level level pos]
  (let [self  (living-at level pos)
        state (dissoc (.data self) :fed)]
    (.remember self (assoc state :turned (not (:turned state)) :swung (.getGameTime level)) true)
    (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.7 1.6)
    (show-arms level pos)))

(defn next-mode!
  "Changes what a Broomsedge makes of the item frames on its containers. Returns the new mode."
  [level pos]
  (let [self (living-at level pos)
        mode (rules/next-mode (:mode (.data self)))]
    (.remember self (if mode (assoc (.data self) :mode mode) (dissoc (.data self) :mode)) true)
    (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.7 (case mode :except 1.4 :any 1.8 1.0))
    mode))

(defn exact!
  "Changes whether a Foxglove plants on any block of the kind under its soil, or only on those just like it. Returns which."
  [level pos]
  (let [self   (living-at level pos)
        exact? (not (:exact (.data self)))]
    (.remember self (if exact? (assoc (.data self) :exact true) (dissoc (.data self) :exact)) true)
    (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.7 (if exact? 1.4 1.0))
    exact?))

(defn- worn-stack ^ItemStack [fitted] (stack-named (str "gloamroot:" (name fitted))))

(defn fit!
  "Gives a caster something to wear in place of its point, or takes it off. Returns what came off, or an empty stack."
  ^ItemStack [level pos fitted]
  (let [self (living-at level pos)
        worn (:fitted (.data self))]
    (.remember self (if fitted (assoc (.data self) :fitted fitted) (dissoc (.data self) :fitted)) true)
    (sound! level pos (if fitted SoundEvents/IRON_TRAPDOOR_CLOSE SoundEvents/IRON_TRAPDOOR_OPEN) 0.5 1.6)
    (splash level (mapv #(+ (double %1) (* 0.45 (double %2))) (middle pos) (rules/aim (.data self))) (rules/tint {:fitted (or fitted worn)}) 6 0.3)
    (if worn (worn-stack worn) ItemStack/EMPTY)))

(defn leave-behind "Drops what a block wore, when it is broken. Called by the shell." [^Level level ^BlockPos block-pos ^LivingBlockEntity self]
  (when-let [worn (and (instance? ServerLevel level) (:fitted (.data self)))]
    (Block/popResource level block-pos (worn-stack worn))))

(defn prune!
  "Shears cut a Broomsedge back and bone meal lets it grow out again. Returns whether that changed anything."
  [level pos snipped?]
  (let [self (living-at level pos)]
    (when (not= snipped? (boolean (:snipped (.data self))))
      (.remember self (if snipped? (assoc (.data self) :snipped true) (dissoc (.data self) :snipped)) true)
      (sound! level pos (if snipped? SoundEvents/GROWING_PLANT_CROP SoundEvents/BONE_MEAL_USE) 0.8 1.0)
      (splash level (blossom pos) (color :broomsedge) 8 0.6)
      true)))

(defn greet
  "A caster answers the twig: motes from its mouth to the hand, and its line lit up."
  [level pos hand]
  (sound! level pos SoundEvents/AMETHYST_BLOCK_CHIME 0.7 2.0)
  (wisps level (middle pos) hand (color :strandcaster) 8)
  (show-path level pos))

(defn placed
  "A new caster faces the way its planter does, level with the ground. The planter answers for it, and for a Foxglove."
  [^Level level ^BlockPos block-pos ^LivingEntity planter]
  (let [self (living-at level (pos-> block-pos))]
    (when (and (instance? Player planter) (#{:spreader :planter} (some-> self .kind rules/role)))
      (answer-for! level (pos-> block-pos) planter))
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
