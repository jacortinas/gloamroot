(ns gloamroot.jade
  "What a server tells Jade, the mod that names whatever you look at. Loaded only if Jade is there."
  (:require [gloamroot.registry :as registry]
            [gloamroot.rules :as rules])
  (:import (net.minecraft.nbt CompoundTag)
           (snownee.jade.api BlockAccessor IServerDataProvider IWailaCommonRegistration)
           (gloamroot.shell LivingBlock LivingBlockEntity)))

(set! *warn-on-reflection* true)

(def uid (registry/id "mana"))

(defn register! [^IWailaCommonRegistration registration]
  (.registerBlockDataProvider registration
                              (reify IServerDataProvider
                                (getUid [_] uid)
                                (appendServerData [_ tag accessor]
                                  (let [entity (.getBlockEntity ^BlockAccessor accessor)]
                                    (when (instance? LivingBlockEntity entity)
                                      (.putInt ^CompoundTag tag "mana" (int (rules/mana (.data ^LivingBlockEntity entity))))))))
                              LivingBlock))
