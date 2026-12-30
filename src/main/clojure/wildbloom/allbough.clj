(ns wildbloom.allbough
  "The Allbough as a place in Minecraft: laying its blocks, coming and going, and being safe there."
  (:require [wildbloom.canopy :as canopy]
            [wildbloom.registry :as registry])
  (:import (com.mojang.brigadier Command)
           (com.mojang.brigadier.builder LiteralArgumentBuilder)
           (java.util EnumSet Set)
           (net.fabricmc.fabric.api.command.v2 CommandRegistrationCallback)
           (net.fabricmc.fabric.api.entity.event.v1 ServerLivingEntityEvents ServerLivingEntityEvents$AllowDamage)
           (net.fabricmc.fabric.api.event.lifecycle.v1 ServerTickEvents ServerTickEvents$EndLevelTick)
           (net.minecraft.commands CommandSourceStack Commands)
           (net.minecraft.core Registry)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.resources ResourceKey)
           (net.minecraft.server.level ServerLevel ServerPlayer)
           (net.minecraft.server.permissions PermissionCheck$Require Permissions)
           (net.minecraft.tags DamageTypeTags)
           (net.minecraft.world.level Level)
           (net.minecraft.world.level.block Block Blocks)
           (net.minecraft.world.level.block.state BlockState)
           (net.minecraft.world.level.chunk ChunkAccess LevelChunkSection)
           (net.minecraft.world.level.levelgen Heightmap Heightmap$Types)
           (net.minecraft.world.level.storage LevelData$RespawnData)
           (wildbloom.shell CanopyGenerator)))

(set! *warn-on-reflection* true)

(def ^ResourceKey dimension (ResourceKey/create Registries/DIMENSION (registry/id "allbough")))

(defn here? [^Level level] (= dimension (.dimension level)))

;; --- the land -------------------------------------------------------------

(def ^:private blocks
  "Material number -> block. A delay, because our own do not exist until the mod has started."
  (delay
    (let [ours #(@registry/plain %)
          out  (make-array BlockState 7)]
      (doseq [[material ^Block block] {canopy/AIR       Blocks/AIR
                                       canopy/LEAF      (ours "greenleaf")   canopy/LEAF-LIGHT (ours "pale_greenleaf")
                                       canopy/VEIN      (ours "greenleaf_vein")
                                       canopy/BARK      Blocks/OAK_WOOD      canopy/BARK-DARK  Blocks/SPRUCE_WOOD
                                       canopy/MOSS      Blocks/MOSS_BLOCK}]
        (aset ^objects out material (.defaultBlockState block)))
      out)))

(defonce ^:private trees (atom {}))

(defn tree "The one tree that grows from a seed, kept so that its cells are only worked out once." [seed]
  (or (@trees seed) (get (swap! trees (fn [known] (if (known seed) known (assoc known seed (canopy/tree seed))))) seed)))

(defn fill! "Lays one chunk's blocks. Called from Minecraft's world-building threads." [^ChunkAccess chunk seed]
  (let [pos       (.getPos chunk)
        materials (canopy/fill (tree seed) (.x pos) (.z pos))
        ^"[Lnet.minecraft.world.level.block.state.BlockState;" states @blocks]
    (dotimes [s (quot canopy/height 16)]
      (let [from (* s 4096)]
        (when (loop [i 0] (and (< i 4096) (or (not (zero? (aget materials (+ from i)))) (recur (inc i)))))
          (let [^LevelChunkSection section (.getSection chunk s)]
            (.acquire section)
            (try
              (dotimes [i 4096]
                (let [m (long (aget materials (+ from i)))]
                  (when-not (zero? m)
                    (.setBlockState section (bit-and i 15) (bit-shift-right i 8) (bit-and (bit-shift-right i 4) 15)
                                    ^BlockState (aget states m) false))))
              (finally (.release section)))))))
    (Heightmap/primeHeightmaps chunk (EnumSet/of Heightmap$Types/OCEAN_FLOOR_WG Heightmap$Types/WORLD_SURFACE_WG))))

;; --- coming and going -----------------------------------------------------

(defonce ^{:private true :doc "player UUID -> where they came from. Forgotten when the game closes."} came-from (atom {}))

(defn- move! [^ServerPlayer player ^ServerLevel level [x y z] yaw pitch]
  (.teleportTo player level (double x) (double y) (double z) (Set/of) (float yaw) (float pitch) true))

(defn enter! "Takes a player to the knot at the middle of the Allbough." [^ServerPlayer player]
  (when-let [level (.getLevel (.getServer (.level player)) dimension)]
    (let [{[x y z] :at facing :facing} (canopy/home (tree (.getSeed level)))]
      (swap! came-from assoc (.getUUID player)
             [(.dimension (.level player)) [(.getX player) (.getY player) (.getZ player)] (.getYRot player) (.getXRot player)])
      (move! player level [(+ x 0.5) (inc y) (+ z 0.5)] facing -5.0))))

(defn leave! "Puts a player back where they came from or, if that is forgotten, at the world's spawn." [^ServerPlayer player]
  (let [server (.getServer (.level player))
        [^ResourceKey from at yaw pitch] (@came-from (.getUUID player))]
    (swap! came-from dissoc (.getUUID player))
    (if-let [level (some->> from (.getLevel server))]
      (move! player level at yaw pitch)
      (let [level (.overworld server)
            pos   (.pos ^LevelData$RespawnData (.getRespawnData level))]
        (move! player level [(+ (.getX pos) 0.5) (inc (.getY pos)) (+ (.getZ pos) 0.5)] 0.0 0.0)))))

(defn- command
  "/allbough goes there and comes back. It stands in for the Boughgate until that is grown."
  ^LiteralArgumentBuilder []
  (-> ^LiteralArgumentBuilder (Commands/literal "allbough")
      (.requires (Commands/hasPermission (PermissionCheck$Require. Permissions/COMMANDS_GAMEMASTER)))
      (.executes (reify Command
                   (run [_ context]
                     (let [player (.getPlayerOrException ^CommandSourceStack (.getSource context))]
                       (if (here? (.level player)) (leave! player) (enter! player))
                       1))))))

;; --- the island of safety -------------------------------------------------

(defn catch!
  "Whoever falls out of the bottom comes back in at the top, still falling. The land there carries on from below."
  [^ServerLevel level]
  (doseq [^ServerPlayer player (.players level)]
    (when (< (.getY player) (- canopy/min-y 24))
      (let [x (long (Math/floor (.getX player))) z (long (Math/floor (.getZ player)))
            y (first (filter #(every? (fn [up] (.isEmptyBlock level (net.minecraft.core.BlockPos. (int x) (int (+ (long %) (long up))) (int z)))) [0 1])
                             (range (+ canopy/min-y canopy/height -2) canopy/min-y -1)))
            speed (.getDeltaMovement player)]
        (.teleportTo player (.getX player) (double (or y (+ canopy/min-y canopy/height))) (.getZ player))
        (.setDeltaMovement player speed)
        (set! (.-syncVelocity player) true)))))

(defn register! []
  (Registry/register BuiltInRegistries/CHUNK_GENERATOR (registry/id "canopy") CanopyGenerator/CODEC)
  (.register CommandRegistrationCallback/EVENT
             (reify CommandRegistrationCallback
               (register [_ dispatcher _ _] (.register dispatcher (command)))))
  (.register ServerLivingEntityEvents/ALLOW_DAMAGE
             (reify ServerLivingEntityEvents$AllowDamage
               ;; Nobody is hurt by falling here. The tree is kind.
               (allowDamage [_ entity source _]
                 (not (and (here? (.level entity)) (.is source DamageTypeTags/IS_FALL))))))
  (.register ServerTickEvents/END_LEVEL_TICK
             (reify ServerTickEvents$EndLevelTick
               (onEndTick [_ level] (when (here? level) (catch! level))))))
