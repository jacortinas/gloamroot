(ns gloamroot.client.loader
  "What the client asks of its mod loader. This is NeoForge's; Fabric has its own, with the same functions."
  (:import (java.util.function Consumer)
           (net.minecraft.client Minecraft)
           (net.neoforged.bus.api IEventBus)
           (net.neoforged.neoforge.client.event ExtractLevelRenderStateEvent RecipesReceivedEvent)
           (net.neoforged.neoforge.common NeoForge)))

(set! *warn-on-reflection* true)

(defn on-extraction!
  "Calls (f sky-renderer level level-state) once a frame, when the game has noted all it will draw. The sky renderer may be nil."
  [f]
  (.addListener ^IEventBus NeoForge/EVENT_BUS ^Class ExtractLevelRenderStateEvent
                (reify Consumer
                  (accept [_ event]
                    (let [^ExtractLevelRenderStateEvent event event]
                      (f (.skyRenderer (.-levelRenderer (Minecraft/getInstance))) (.getLevel event) (.getRenderState event)))))))

(defn on-recipes! "Calls (f holders) with all the recipes of a type, each time the server sends them." [type f]
  (.addListener ^IEventBus NeoForge/EVENT_BUS ^Class RecipesReceivedEvent
                (reify Consumer
                  (accept [_ event] (f (vec (.byType (.getRecipeMap ^RecipesReceivedEvent event) type)))))))
