(ns gloamroot.wild
  "What grows without being planted: five flowers, and a root nobody can explain.
  Where they grow is data: data/gloamroot/worldgen, and one biome tag for each."
  (:import (net.minecraft.core BlockPos Holder)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.tags BlockTags)
           (net.minecraft.world.effect MobEffects)
           (net.minecraft.world.level LevelReader)
           (net.minecraft.world.level.block Block)
           (net.minecraft.world.level.block.state BlockState)
           (gloamroot.shell Greyroot)))

(set! *warn-on-reflection* true)

(def flowers
  "What each does in a suspicious stew and for how many seconds, and whether it also grows on sand and clay."
  {"duskwort"   {:stew MobEffects/NIGHT_VISION    :seconds 8}
   "cinderwort" {:stew MobEffects/FIRE_RESISTANCE :seconds 6}
   "rillstar"   {:stew MobEffects/WATER_BREATHING :seconds 10}
   "mawroot"    {:stew MobEffects/SATURATION      :seconds 0.5}
   "ashlily"    {:stew MobEffects/SLOW_FALLING    :seconds 8 :dry? true}})

(defn soil [{:keys [dry?]}] (if dry? BlockTags/SUPPORTS_DRY_VEGETATION BlockTags/SUPPORTS_VEGETATION))

;; Minecraft picks each block at random about once a minute, near players.
(def spread-odds "A flower spreads every day or two." 1/25)
(def regrow-odds "A stump takes about three days." 1/50)
(def meal-odds "One bone meal in five brings up a new flower." 1/5)

(def crowd "So many of a kind, itself included, within 4 blocks, and it stops spreading." 5)

(defn- around
  "Every position within `reach` sideways and `rise` up or down. Minecraft hands out one object again and again, changed
  each time, and a lazy sequence reads ahead, so each is copied as it comes."
  [^BlockPos pos reach rise]
  (eduction (map (fn [^BlockPos p] (.immutable p)))
            (BlockPos/betweenClosed (.offset pos (int (- reach)) (int (- rise)) (int (- reach)))
                                    (.offset pos (int reach) (int rise) (int reach)))))

(defn- crowded? [^LevelReader level pos ^BlockState state]
  (let [flower (.getBlock state)]
    (<= (long crowd)
        (count (take crowd (filter #(identical? flower (.getBlock (.getBlockState level ^BlockPos %))) (around pos 4 2)))))))

(defn- spots
  "Where a new one could come up, two blocks away at most."
  [^LevelReader level pos ^BlockState state]
  (filterv (fn [^BlockPos p] (and (.isEmptyBlock level p) (.canSurvive state level p))) (around pos 2 1)))

(defn room? "Whether another could come up beside it." [level pos state]
  (boolean (and (not (crowded? level pos state)) (seq (spots level pos state)))))

(defn takes? [roll] (< (double roll) (double meal-odds)))

(defn sprout! [^ServerLevel level pos ^BlockState state]
  (when-let [free (and (not (crowded? level pos state)) (seq (spots level pos state)))]
    (.setBlockAndUpdate level ^BlockPos (rand-nth free) (.defaultBlockState (.getBlock state)))))

(defn spread! [level pos state]
  (when (< (rand) (double spread-odds)) (sprout! level pos state)))

(defn regrow! [^ServerLevel level ^BlockPos pos ^BlockState state]
  (when (< (rand) (double regrow-odds))
    (.setBlockAndUpdate level pos (.setValue state Greyroot/GROWN true))))
