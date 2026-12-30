(ns wildbloom.core
  (:require [wildbloom.allbough :as allbough]
            [wildbloom.registry :as registry]
            [wildbloom.twig :as twig])
  (:import (net.fabricmc.loader.api FabricLoader)
           (org.slf4j Logger LoggerFactory)))

(def ^Logger log (LoggerFactory/getLogger "wildbloom"))

(defn init []
  (registry/register!)
  (twig/register! (@registry/items "dowsing_twig"))
  (allbough/register!)
  (.info log "Wildbloom is awake, on Clojure {}" (clojure-version))
  (when (.isDevelopmentEnvironment (FabricLoader/getInstance))
    ;; wildbloom.dev is on the path in development only.
    (when-let [start! (try (requiring-resolve 'wildbloom.dev/start!)
                           (catch java.io.FileNotFoundException _ nil))]
      (start!))))
