(ns gloamroot.core
  (:require [gloamroot.allbough :as allbough]
            [gloamroot.loader :as loader]
            [gloamroot.registry :as registry]
            [gloamroot.twig :as twig])
  (:import (org.slf4j Logger LoggerFactory)))

(def ^Logger log (LoggerFactory/getLogger "gloamroot"))

(defn init []
  (registry/register!)
  (twig/register! (@registry/items "dowsing_twig"))
  (allbough/register!)
  (.info log "Gloamroot is awake, on Clojure {}" (clojure-version))
  (when (loader/development?)
    ;; gloamroot.dev is on the path in development only.
    (when-let [start! (try (requiring-resolve 'gloamroot.dev/start!)
                           (catch java.io.FileNotFoundException _ nil))]
      (start!))))
