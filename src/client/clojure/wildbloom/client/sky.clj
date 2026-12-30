(ns wildbloom.client.sky
  "What is seen between the leaves of the Allbough. Render thread only.

  The game knows how to draw one sky that is a picture on a box: the End's. While someone is in the Allbough it is handed
  another picture, box and shader, and everywhere else it gets its own back. The picture is the leaves and branches. The shader,
  allbough_sky.fsh, draws the void wherever the picture is clear, and moves it."
  (:require [wildbloom.allbough :as allbough]
            [wildbloom.client.skybox :as skybox]
            [wildbloom.registry :as registry])
  (:import (com.mojang.blaze3d.pipeline RenderPipeline RenderPipeline$Snippet)
           (com.mojang.blaze3d.systems RenderSystem)
           (com.mojang.blaze3d.vertex BufferBuilder ByteBufferBuilder DefaultVertexFormat)
           (com.mojang.renderpearl.api.buffers GpuBuffer)
           (com.mojang.renderpearl.api.pipeline BlendFunction ColorTargetState PrimitiveTopology)
           (java.util.function BiFunction Supplier)
           (net.fabricmc.fabric.api.client.rendering.v1.level LevelExtractionContext LevelExtractionEvents$EndExtraction
                                                              LevelRenderEvents)
           (net.minecraft.client Minecraft)
           (net.minecraft.client.renderer BindGroupLayouts SkyRenderer SkyRenderer$SkyElement)
           (net.minecraft.client.renderer.pipeline RenderPipelines RenderPipelines$SkyParameters)
           (net.minecraft.resources Identifier)
           (net.minecraft.world.level.dimension DimensionType$Skybox)))

(set! *warn-on-reflection* true)

(defn- build-box ^GpuBuffer []
  (with-open [bytes (ByteBufferBuilder/exactlySized (* 24 (.getVertexSize DefaultVertexFormat/POSITION_TEX_COLOR)))]
    (let [out (BufferBuilder. bytes PrimitiveTopology/QUADS DefaultVertexFormat/POSITION_TEX_COLOR)]
      (doseq [{[column row] :at :as face} skybox/faces
              [u v] [[-1 -1] [1 -1] [1 1] [-1 1]]]
        (let [[x y z] (skybox/point face u v)]
          (-> out
              (.addVertex (float (* 100 x)) (float (* 100 y)) (float (* 100 z)))
              (.setUv (float (/ (+ column (/ (inc u) 2)) skybox/columns)) (float (/ (+ row (/ (- 1 v) 2)) skybox/rows)))
              (.setColor (unchecked-int 0xFFFFFFFF)))))
      (with-open [mesh (.buildOrThrow out)]
        (.createBuffer (RenderSystem/getDevice) (reify Supplier (get [_] "Allbough sky")) GpuBuffer/USAGE_VERTEX (.vertexBuffer mesh))))))

(def ^:private our-pipeline
  (delay (let [^Identifier shader (registry/id "core/allbough_sky")]
           (-> (RenderPipeline/builder (into-array RenderPipeline$Snippet [RenderPipelines/GLOBALS_SNIPPET]))
               (.withLocation ^Identifier (registry/id "pipeline/allbough_sky"))
               (.withVertexShader shader)
               (.withFragmentShader shader)
               (.withBindGroupLayout BindGroupLayouts/PROJECTION)
               (.withBindGroupLayout BindGroupLayouts/DYNAMIC_TRANSFORMS)
               (.withBindGroupLayout BindGroupLayouts/SAMPLER0)
               (.withColorTargetState (ColorTargetState. BlendFunction/TRANSLUCENT))
               (.withVertexBinding 0 DefaultVertexFormat/POSITION_TEX_COLOR)
               (.withPrimitiveTopology PrimitiveTopology/QUADS)
               .build))))

(def ^:private their-pipeline (delay (RenderPipelines/sky (RenderPipelines$SkyParameters. SkyRenderer$SkyElement/END_SKY))))

(defn- swap-pipeline! "The game looks its pipelines up afresh for every frame, so changing one there is enough." [from to]
  (.replaceAll RenderPipelines/DYNAMIC_PIPELINES_CACHE (reify BiFunction (apply [_ _ pipeline] (if (identical? pipeline from) to pipeline)))))

(defonce ^{:private true :doc "The sky renderer last dressed, what it wore before, and our box."} wardrobe (atom nil))

(defn- dress! [^SkyRenderer sky]
  (let [{:keys [buffer]} (reset! wardrobe {:sky sky :their-buffer (.-endSkyBuffer sky) :their-texture (.-endSkyTexture sky) :buffer (build-box)})]
    (swap-pipeline! @their-pipeline @our-pipeline)
    (set! (.-endSkyBuffer sky) buffer)
    (set! (.-endSkyTexture sky)
          (.getTexture (.getTextureManager (Minecraft/getInstance)) (registry/id "textures/environment/allbough.png")))))

(defn- undress! []
  (when-let [{:keys [^SkyRenderer sky their-buffer their-texture ^GpuBuffer buffer]} @wardrobe]
    (reset! wardrobe nil)
    (swap-pipeline! @our-pipeline @their-pipeline)
    (set! (.-endSkyBuffer sky) their-buffer)
    (set! (.-endSkyTexture sky) their-texture)
    (.close buffer)))

(defn- prepare! [^LevelExtractionContext context]
  (let [sky (.skyRenderer (.levelRenderer context))]
    (if (and sky (allbough/here? (.level context)))
      (do (when-not (identical? sky (:sky @wardrobe)) (undress!) (dress! sky))
          (set! (.-skybox (.-skyRenderState (.levelState context))) DimensionType$Skybox/END))
      (undress!))))

(defn register! []
  (.register LevelRenderEvents/END_EXTRACTION
             (reify LevelExtractionEvents$EndExtraction (endExtraction [_ context] (prepare! context)))))
