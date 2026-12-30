(ns gloamroot.client.loader
  "What the client asks of its mod loader. This is Fabric's; NeoForge has its own, with the same functions."
  (:import (net.fabricmc.fabric.api.client.rendering.v1.level LevelExtractionContext LevelExtractionEvents$EndExtraction
                                                              LevelRenderEvents)))

(set! *warn-on-reflection* true)

(defn on-extraction!
  "Calls (f sky-renderer level level-state) once a frame, when the game has noted all it will draw. The sky renderer may be nil."
  [f]
  (.register LevelRenderEvents/END_EXTRACTION
             (reify LevelExtractionEvents$EndExtraction
               (endExtraction [_ context]
                 (let [^LevelExtractionContext context context]
                   (f (.skyRenderer (.levelRenderer context)) (.level context) (.levelState context)))))))
