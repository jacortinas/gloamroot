(ns gloamroot.core
  (:require [gloamroot.allbough :as allbough]
            [gloamroot.registry :as registry]
            [gloamroot.twig :as twig])
  (:import (net.fabricmc.loader.api FabricLoader)
           (org.slf4j Logger LoggerFactory)))

(def ^Logger log (LoggerFactory/getLogger "gloamroot"))

(defn init []
  (registry/register!)
  (twig/register! (@registry/items "dowsing_twig"))
  (allbough/register!)
  (.info log "Gloamroot is awake, on Clojure {}" (clojure-version))
  (when (.isDevelopmentEnvironment (FabricLoader/getInstance))
    ;; gloamroot.dev is on the path in development only.
    (when-let [start! (try (requiring-resolve 'gloamroot.dev/start!)
                           (catch java.io.FileNotFoundException _ nil))]
      (start!))))
