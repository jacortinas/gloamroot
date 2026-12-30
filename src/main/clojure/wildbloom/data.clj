(ns wildbloom.data
  "A block's memory as text: one EDN map in the world save."
  (:refer-clojure :exclude [read])
  (:require [clojure.edn :as edn]))

(defn write [data]
  (binding [*print-length* nil *print-level* nil *print-namespace-maps* false]
    (pr-str data)))

(defn read [text]
  (or (edn/read-string text) {}))
