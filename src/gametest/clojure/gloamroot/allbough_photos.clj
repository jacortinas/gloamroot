(ns gloamroot.allbough-photos
  "Goes to the Allbough by command, looks round, falls out of the bottom of it, and comes home.
  Measures how fast it is built and drawn, next to the ordinary world on the same machine."
  (:require [gloamroot.allbough :as allbough]
            [gloamroot.canopy :as canopy])
  (:import (java.awt.image BufferedImage)
           (java.nio.file Path)
           (java.util.function Consumer)
           (javax.imageio ImageIO)
           (net.minecraft.client.renderer SkyRenderer$SkyElement)
           (net.minecraft.client.renderer.pipeline RenderPipelines RenderPipelines$SkyParameters)
           (org.joml Vector3f)
           (net.fabricmc.fabric.api.client.rendering.v1.level LevelRenderEvents LevelRenderEvents$EndMain)
           (net.fabricmc.fabric.api.client.gametest.v1.context ClientGameTestContext TestSingleplayerContext)
           (net.fabricmc.fabric.api.client.gametest.v1.screenshot TestScreenshotOptions)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.gui.screens.worldselection WorldCreationUiState)
           (net.minecraft.core BlockPos)
           (net.minecraft.server MinecraftServer)
           (net.minecraft.server.level ServerLevel ServerPlayer)
           (net.minecraft.world.level.chunk.status ChunkStatus)
           (org.apache.commons.lang3.function FailableConsumer FailableFunction)))

(set! *warn-on-reflection* true)

(defn- commands! [^TestSingleplayerContext game & commands]
  (doseq [^String c commands] (.runCommand (.getServer game) c)))

(defn- on-server [^TestSingleplayerContext game f]
  (.computeOnServer (.getServer game) (reify FailableFunction (apply [_ server] (f server)))))

(defn- on-client [^ClientGameTestContext context f]
  (.computeOnClient context (reify FailableFunction (apply [_ client] (f client)))))

(defn- me ^ServerPlayer [^MinecraftServer server] (first (.getPlayers (.getPlayerList server))))

(defn- check! [ok message] (when-not ok (throw (AssertionError. (str message)))))

(defn- settle! "Waits until everything in view has been drawn, or half a minute." [^ClientGameTestContext context _]
  (.waitTicks context 20)
  (loop [tries 60]
    (when (and (pos? tries) (not (on-client context (fn [^Minecraft client] (.hasRenderedAllSections (.-levelRenderer client))))))
      (.waitTicks context 10)
      (recur (dec tries))))
  (.waitTicks context 20))

(defn- photo [^ClientGameTestContext context ^String title]
  (let [^TestScreenshotOptions options (.withSize (TestScreenshotOptions/of title) 1280 720)]
    (.takeScreenshot context options)))

(def ^:private drawn "When each frame was finished, while anyone is counting." (atom nil))

(defonce ^:private counting
  (.register LevelRenderEvents/END_MAIN
             (reify LevelRenderEvents$EndMain (endMain [_ _] (swap! drawn #(some-> % (conj (System/nanoTime))))))))

(defn- frames "Milliseconds from one frame to the next, the middle of many, while turning on the spot." [^ClientGameTestContext context game]
  (on-client context (fn [^Minecraft client] (.onInputReceived (.getFramerateLimitTracker client)) nil)) ; or it is idling, and slows down
  (let [_     (reset! drawn [])
        _     (doseq [turn (range 0 360 4)]
                (commands! game (str "execute as @a at @s run tp @s ~ ~ ~ " turn " 0"))
                (.waitTicks context 2))
        marks (first (reset-vals! drawn nil))
        times (sort (map #(/ (- (long %2) (long %1)) 1e6) marks (rest marks)))]
    {:frames (count times) :middle (nth times (quot (count times) 2)) :slowest-tenth (nth times (quot (* 9 (count times)) 10))}))

(defn- building "Milliseconds to finish a chunk nobody has seen, light and all, one after another." [game dimension]
  (on-server game
             (fn [^MinecraftServer server]
               (let [^ServerLevel level (if dimension (.getLevel server dimension) (.overworld server))
                     start (System/nanoTime)]
                 (dotimes [i 100] (.getChunk level (int (+ 400 (mod i 10))) (int (+ 400 (quot i 10))) ChunkStatus/FULL true))
                 (/ (- (System/nanoTime) start) 1e8)))))

(defn- report [what {:keys [frames middle slowest-tenth]} built]
  (println (format "gloamroot: %s: %d frames, frame %.1f ms (slowest tenth %.1f), new chunk %.1f ms" what frames middle slowest-tenth built)))

(defn- at-knot "Views from the knot people arrive at." [context game [x y z]]
  (photo context "20-arrival")
  (doseq [[title yaw pitch] [["21-turned" 140 -12] ["22-looking-up" 250 -50] ["22-turned-again" 40 5]]]
    (commands! game (format "execute in gloamroot:allbough run tp @a %.1f %.1f %.1f %d %d" (+ x 0.5) (+ y 1.0) (+ z 0.5) yaw pitch))
    (settle! context game)
    (photo context title)))

(defn- further-off "Views from the air." [context game [x y z]]
  (doseq [[title dx dy dz yaw pitch] [["23-the-knot" -40 22 -40 -45 22] ["24-down" -25 45 10 -100 60] ["25-across" -70 30 30 -110 8] ["26-from-below" 20 -60 20 135 -35]]]
    (commands! game (format "execute in gloamroot:allbough run tp @a %d %d %d %d %d" (+ x dx) (+ y dy) (+ z dz) yaw pitch))
    (settle! context game)
    (photo context title)))

(defn- towards-the-hole "Which way the great black hole is now, as [x y z]. It turns with the void: see `beyond` in allbough_sky.fsh." [^ServerLevel level]
  (let [axis  (.normalize (Vector3f. 0.35 0.8 -0.48))
        angle (* -2.0 Math/PI (/ (double (mod (.getGameTime level) 24000)) 24000.0))
        way   (.rotateAxis (.normalize (Vector3f. 0.72 0.18 -0.66)) (float angle) (.x axis) (.y axis) (.z axis))]
    [(.x way) (.y way) (.z way)]))

(defn- clear-for "How many blocks can be seen through from a spot, one way." [^ServerLevel level [x y z] [dx dy dz]]
  (count (take-while (fn [d] (.isAir (.getBlockState level (BlockPos/containing (+ x (* dx d)) (+ y (* dy d)) (+ z (* dz d)))))) (range 0 120 2))))

(defn- film! "Ten seconds of the void from wherever there is a good view of the hole. It has to move." [^ClientGameTestContext context game [x y z]]
  (let [[[a b c] [dx dy dz]]
        (on-server game (fn [^MinecraftServer server]
                          (let [level (.getLevel server allbough/dimension) [dx dy dz :as way] (towards-the-hole level)]
                            [(apply max-key (fn [spot] (reduce + (for [e [-0.35 0 0.35] f [-0.2 0 0.2]] (clear-for level spot [(+ dx (* e dz)) (+ dy f) (- dz (* e dx))]))))
                                    (for [i (range -30 31 15) j (range 5 50 15) k (range -30 31 15)] [(+ x i 0.5) (+ y j 0.5) (+ z k 0.5)]))
                             way])))
        yaw   (Math/toDegrees (Math/atan2 (- dx) dz))
        pitch (- (Math/toDegrees (Math/asin dy)))]
    (commands! game (format "execute in gloamroot:allbough run tp @a %.1f %.1f %.1f %.1f %.1f" a b c yaw pitch))
    (settle! context game)
    (let [shots (vec (for [i (range 50)] (do (.waitTicks context 4) (.takeScreenshot context (format "film-%02d" i)))))
          image (fn [^Path path] (ImageIO/read (.toFile path)))
          ^BufferedImage one (image (first shots)) ^BufferedImage two (image (peek shots))
          moved (count (for [px (range 0 (.getWidth one) 8) py (range 0 (.getHeight one) 8)
                             :when (< 24 (reduce + (for [s [0 8 16]] (abs (- (bit-and 255 (bit-shift-right (.getRGB one px py) s)) (bit-and 255 (bit-shift-right (.getRGB two px py) s)))))))]
                         1))]
      (println "gloamroot: in ten seconds" moved "of" (* (quot (.getWidth one) 8) (quot (.getHeight one) 8)) "places in view changed")
      (check! (> moved 100) "the void should move"))))

(defn- fall! "Out of the bottom, in at the top, down on to a leaf, unhurt." [^ClientGameTestContext context game [x _ z]]
  (commands! game "gamemode survival @a" (format "execute in gloamroot:allbough run tp @a %d %d %d" x (- canopy/min-y 10) z))
  (let [height #(on-server game (fn [server] (.getY (me server))))
        seen   (loop [seen [(height)]] ; until they have been still for a second
                 (.waitTicks context 5)
                 (let [seen (conj seen (height))]
                   (if (or (= 120 (count seen)) (and (> (count seen) 5) (apply = (take-last 5 seen)))) seen (recur seen))))
        health (on-server game (fn [server] (.getHealth (me server))))]
    (println "gloamroot: falling" (mapv #(Math/round (double %)) (take-nth 6 seen)) "health" health)
    (check! (some #(> (double %) 100.0) seen) "whoever falls out of the bottom should come in at the top")
    (check! (= (peek seen) (peek (pop seen))) "they should land on something")
    (check! (= 20.0 (double health)) "falling should not hurt here")))

(defn- shoot-all! [^ClientGameTestContext context]
  (.runOnClient context (reify FailableConsumer
                          (accept [_ client]
                            (let [options (.-options ^Minecraft client)]
                              (.set (.renderDistance options) (int 12))
                              (.set (.enableVsync options) false)
                              (.set (.framerateLimit options) (int 260))))))
  (with-open [game (-> (.worldBuilder context)
                       (.setUseConsistentSettings false)
                       (.adjustSettings (reify Consumer (accept [_ state] (.setSeed ^WorldCreationUiState state "42"))))
                       .create)]
    (on-client context (fn [^Minecraft client] (let [hud (.-hud (.-gui client))] (when-not (.isHidden hud) (.toggle hud))) nil))
    (commands! game "gamerule send_command_feedback false" "gamemode spectator @a" "execute as @a at @s run tp @s ~ ~30 ~")
    (settle! context game)
    (report "the ordinary world" (frames context game) (building game nil))
    (let [before (on-server game (fn [server] (.dimension (.level (me server)))))]
      (commands! game "gamemode creative @a" "execute as @a run allbough")
      (settle! context game)
      (let [[in? under home] (on-server game (fn [server]
                                               (let [player (me server) level (.level player)
                                                     {[x y z :as home] :at} (canopy/home (allbough/tree (.getSeed level)))]
                                                 [(allbough/here? level)
                                                  (str (.getBlock (.getBlockState level (BlockPos. (int x) (int y) (int z)))))
                                                  home])))]
        (println "gloamroot: in the Allbough" in? "standing on" under "at" home)
        (check! in? "the command should lead to the Allbough")
        (check! (= "Block{minecraft:moss_block}" under) "you should arrive on the moss of a knot")
        (at-knot context game home)
        (commands! game "gamemode spectator @a")
        (further-off context game home)
        (commands! game (format "execute in gloamroot:allbough run tp @a %d %d %d" (first home) (+ (second home) 20) (peek home)))
        (settle! context game)
        (film! context game home)
        (report "the Allbough" (frames context game) (building game allbough/dimension))
        (fall! context game home)
        (commands! game "execute as @a run allbough")
        (.waitTicks context 20)
        (check! (= before (on-server game (fn [server] (.dimension (.level (me server)))))) "the command should lead home again")
        (check! (= "minecraft" (on-client context (fn [_] (.getNamespace (.getLocation (RenderPipelines/sky (RenderPipelines$SkyParameters. SkyRenderer$SkyElement/END_SKY)))))))
                "the End should have its own sky back")
        (photo context "27-home-again")))))

(defn shoot [context]
  (when-not (System/getenv "GLOAMROOT_ONLY") (shoot-all! context)))
