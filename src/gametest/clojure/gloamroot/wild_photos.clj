(ns gloamroot.wild-photos
  "Walks an ordinary world without walking: builds the land round a few far-apart spots, counts what grows there and
  how far it is from the middle, and takes a photo of one of each. GLOAMROOT_SPOTS asks for more spots than usual."
  (:require [gloamroot.registry :as registry]
            [gloamroot.wild :as wild])
  (:import (java.util.concurrent CompletableFuture)
           (java.util.function BiConsumer BooleanSupplier Consumer Predicate)
           (net.fabricmc.fabric.api.client.gametest.v1.context ClientGameTestContext TestSingleplayerContext)
           (net.fabricmc.fabric.api.client.gametest.v1.screenshot TestScreenshotOptions)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.gui.screens.worldselection WorldCreationUiState)
           (net.minecraft.core BlockPos Holder)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.server MinecraftServer)
           (net.minecraft.server.level ChunkResult ServerLevel)
           (net.minecraft.tags BiomeTags TagKey)
           (net.minecraft.world.level.block HorizontalDirectionalBlock)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.chunk ChunkAccess)
           (net.minecraft.world.level.chunk.status ChunkStatus)
           (org.apache.commons.lang3.function FailableConsumer FailableFunction)))

(set! *warn-on-reflection* true)

(def reach "Chunks built each way from a spot." 12)
(def spots "How many spots to look at." (parse-long (or (System/getenv "GLOAMROOT_SPOTS") "3")))
(def plants (conj (vec (keys wild/flowers)) "greyroot"))

(defn- on-server [^TestSingleplayerContext game f]
  (.computeOnServer (.getServer game) (reify FailableFunction (apply [_ server] (f (.overworld ^MinecraftServer server))))))

(defn- biome "Which one it will be there, before any land is built." ^Holder [^ServerLevel level x z]
  (.getNoiseBiome (.createUncachedResolver (.getBiomeSource (.getGenerator (.getChunkSource level))) (.randomState (.getChunkSource level)))
                  (int (bit-shift-right (long x) 2)) (int 17) (int (bit-shift-right (long z) 2))))

(defn- sea? [level x z]
  (let [b (biome level x z)] (or (.is b BiomeTags/IS_OCEAN) (.is b BiomeTags/IS_DEEP_OCEAN))))

(defn- dry-spot "The i-th spot, moved east until it is on land." [level i]
  (let [x (- (* 3000 (mod i 5)) 6000) z (- (* 3000 (quot i 5)) 4500)]
    (first (remove (fn [[x z]] (sea? level x z)) (iterate (fn [[x z]] [(+ (long x) 200) z]) [x z])))))

(defn- chunks "The land round a spot, built on every core at once." [^ServerLevel level [x z]]
  (let [cx (bit-shift-right (long x) 4) cz (bit-shift-right (long z) 4)
        source (.getChunkSource level)
        asked  (vec (for [dx (range (- reach) (inc reach)) dz (range (- reach) (inc reach))]
                      (.getChunkFuture source (int (+ cx dx)) (int (+ cz dz)) ChunkStatus/FEATURES true)))
        all    (CompletableFuture/allOf (into-array CompletableFuture asked))]
    (.managedBlock (.getServer level) (reify BooleanSupplier (getAsBoolean [_] (.isDone all))))
    (mapv (fn [^CompletableFuture f] (.orElse ^ChunkResult (.join f) nil)) asked)))

(defn- walk "How far it is from a spot to the nearest land where a plant could grow, or nil within 3000 blocks." [^ServerLevel level [x z] plant]
  (let [tag   (TagKey/create Registries/BIOME (registry/id (str "grows_" plant)))
        found (.findBiomeHorizontal (.getBiomeSource (.getGenerator (.getChunkSource level))) (int x) (int 70) (int z) (int 3000) (int 16)
                                    (reify Predicate (test [_ b] (.is ^Holder b tag))) (.getRandom level) true (.randomState (.getChunkSource level)))]
    (when found
      (let [^BlockPos at (.getFirst found)] (long (Math/hypot (- (.getX at) (long x)) (- (.getZ at) (long z))))))))

(defn- survey "What grows round a spot: [{:plant :at :away :facing}], and how many chunks could have each." [^ServerLevel level [x z :as spot]]
  (let [ours  (into {} (map (fn [p] [(.getValue BuiltInRegistries/BLOCK (registry/id p)) p])) plants)
        found (volatile! [])
        land  (remove nil? (chunks level spot))]
    (doseq [^ChunkAccess chunk land]
      (.findBlocks chunk
                   (reify Predicate (test [_ state] (contains? ours (.getBlock ^BlockState state))))
                   (reify BiConsumer
                     (accept [_ pos state]
                       (let [^BlockPos pos pos ^BlockState state state plant (ours (.getBlock state))]
                         (vswap! found conj {:plant plant :at [(.getX pos) (.getY pos) (.getZ pos)]
                                             :away (long (Math/hypot (- (.getX pos) (long x)) (- (.getZ pos) (long z))))
                                             :facing (when (= plant "greyroot") (str (.getValue state HorizontalDirectionalBlock/FACING)))}))))))
    {:found @found
     :could (into {} (for [p plants :let [tag (TagKey/create Registries/BIOME (registry/id (str "grows_" p)))]]
                       [p (count (filter (fn [^ChunkAccess c] (.is (biome level (.getMiddleBlockX (.getPos c)) (.getMiddleBlockZ (.getPos c))) tag)) land))]))
     :walk  (into {} (map (fn [p] [p (walk level spot p)])) plants)
     :biome (.getRegisteredName (biome level x z))}))

(defn- report [surveys]
  (doseq [p plants
          :let [all     (mapcat (fn [s] (filter #(= p (:plant %)) (:found s))) surveys)
                could   (reduce + (map #(get-in % [:could p]) surveys))
                nearest (sort (keep (fn [s] (some->> (:found s) (filter #(= p (:plant %))) seq (map :away) (apply min))) surveys))]]
    (println (format "gloamroot: %-10s %4d found, one per %5.1f chunks where it grows; nearest at %d of %d spots, in blocks: %s; the right land is %s away"
                     p (count all) (/ (double could) (max 1 (count all))) (count nearest) (count surveys) (vec nearest)
                     (vec (sort-by #(or % 9999) (map #(get-in % [:walk p]) surveys)))))))

(defn- command! [^TestSingleplayerContext game ^String c] (.runCommand (.getServer game) c))

(defn- settle! [^ClientGameTestContext context]
  (.waitTicks context 20)
  (loop [tries 40]
    (when (and (pos? tries)
               (not (.computeOnClient context (reify FailableFunction (apply [_ client] (.hasRenderedAllSections (.-levelRenderer ^Minecraft client)))))))
      (.waitTicks context 10)
      (recur (dec tries))))
  (.waitTicks context 10))

(defn- photo! "One of them, from three blocks away, as somebody walking by would see it." [^ClientGameTestContext context game {:keys [plant at facing]}]
  (let [[x y z] at
        [dx dz] (get {"south" [0.6 3.0] "east" [3.0 0.6] "west" [-3.0 0.6]} facing [0.6 -3.0])]
    (command! game (format "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f" (+ x 0.5 dx) (+ y 0.0) (+ z 0.5 dz) (+ x 0.5) (- y 0.9) (+ z 0.5)))
    (settle! context)
    (.takeScreenshot context ^TestScreenshotOptions (.withSize (TestScreenshotOptions/of (str "30-wild-" plant)) 1280 720))))

(defn- shoot-all! [^ClientGameTestContext context]
  (with-open [game (-> (.worldBuilder context)
                       (.setUseConsistentSettings false)
                       (.adjustSettings (reify Consumer (accept [_ state] (.setSeed ^WorldCreationUiState state "42"))))
                       .create)]
    (.runOnClient context (reify FailableConsumer (accept [_ client] (let [hud (.-hud (.-gui ^Minecraft client))] (when-not (.isHidden hud) (.toggle hud))))))
    (doseq [c ["gamerule send_command_feedback false" "gamerule advance_time false" "gamerule advance_weather false" "time set 6000" "weather clear" "gamemode spectator @a"]]
      (command! game c))
    (let [start   (System/nanoTime)
          surveys (mapv (fn [i] (let [s (on-server game (fn [level] (survey level (dry-spot level i))))] (.waitTicks context 5) s)) (range spots))]
      (println (format "gloamroot: %d spots of %d chunks built in %.0f seconds: %s" spots (* (inc (* 2 reach)) (inc (* 2 reach)))
                       (/ (- (System/nanoTime) start) 1e9) (pr-str (map :biome surveys))))
      (report surveys)
      (let [found (group-by :plant (mapcat :found surveys))]
        (doseq [p plants :when (found p)] (photo! context game (first (found p))))
        (when-not (and (found "greyroot") (< 1 (count found)))
          (throw (AssertionError. (str "something should grow in " spots " spots, found " (keys found)))))))))

(defn shoot [context]
  (when-not (System/getenv "GLOAMROOT_ONLY") (shoot-all! context)))
