(ns gloamroot.client.recipes
  "What the server says a pool can change, for whoever wants to show it."
  (:require [gloamroot.client.loader :as loader])
  (:import (gloamroot.shell Infusion)))

(set! *warn-on-reflection* true)

(defonce ^{:doc "A RecipeHolder for each infusion. Watch it to hear of a data pack that changed them."} infusions (atom []))

(defn register! [] (loader/on-recipes! Infusion/TYPE #(reset! infusions %)))
