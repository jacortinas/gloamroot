(ns gloamroot.client.jade
  "The lines Jade shows under the name of one of our blocks. Loaded only if Jade is there."
  (:require [gloamroot.jade :as jade]
            [gloamroot.rules :as rules])
  (:import (net.minecraft.network.chat Component)
           (snownee.jade.api BlockAccessor IBlockComponentProvider ITooltip IWailaClientRegistration)
           (gloamroot.shell LivingBlock LivingBlockEntity)))

(set! *warn-on-reflection* true)

(defn lines
  "What there is to say about a block, given what the server told, as [key & arguments]."
  [kind state told]
  (cond-> []
    (and told (get-in rules/kinds [kind :cap]))
    (conj ["gui.gloamroot.mana_of" (format "%,d" (long told)) (format "%,d" (long (get-in rules/kinds [kind :cap])))])

    (= :gatherer (rules/role kind))
    (conj [(str "message.gloamroot.frames." (name (:mode state :only)))])

    (= :planter (rules/role kind))
    (conj [(if (:exact state) "message.gloamroot.ground.exact" "message.gloamroot.ground.kind")])

    (:fitted state)
    (conj [(str "gui.gloamroot.fitted." (name (:fitted state)))])))

(defn register! [^IWailaClientRegistration registration]
  (.registerBlockComponent registration
                           (reify IBlockComponentProvider
                             (getUid [_] jade/uid)
                             (appendTooltip [_ tooltip accessor _config]
                               (let [entity (.getBlockEntity ^BlockAccessor accessor)]
                                 (when (instance? LivingBlockEntity entity)
                                   (let [^LivingBlockEntity entity entity
                                         told (.orElse (.getInt (.getServerData ^BlockAccessor accessor) "mana") nil)]
                                     (doseq [[key & args] (lines (.kind entity) (.data entity) told)]
                                       (.add ^ITooltip tooltip ^Component (Component/translatable key (object-array args)))))))))
                           LivingBlock))
