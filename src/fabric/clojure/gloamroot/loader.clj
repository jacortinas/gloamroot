(ns gloamroot.loader
  "Everything the mod asks of its mod loader. This is Fabric's; NeoForge has its own, with the same functions."
  (:import (com.mojang.authlib GameProfile)
           (net.fabricmc.fabric.api.command.v2 CommandRegistrationCallback)
           (net.fabricmc.fabric.api.creativetab.v1 CreativeModeTabEvents CreativeModeTabEvents$ModifyOutput
                                                   FabricCreativeModeTabOutput)
           (net.fabricmc.fabric.api.entity FakePlayer)
           (net.fabricmc.fabric.api.entity.event.v1 ServerLivingEntityEvents ServerLivingEntityEvents$AllowDamage)
           (net.fabricmc.fabric.api.event Event)
           (net.fabricmc.fabric.api.event.lifecycle.v1 ServerLifecycleEvents ServerLifecycleEvents$ServerStarted
                                                       ServerLifecycleEvents$ServerStopped ServerTickEvents
                                                       ServerTickEvents$EndLevelTick)
           (net.fabricmc.fabric.api.event.player PlayerBlockBreakEvents PlayerBlockBreakEvents$Before UseBlockCallback)
           (net.fabricmc.fabric.api.event.registry FabricRegistry)
           (net.fabricmc.fabric.api.recipe.v1.sync RecipeSynchronization)
           (net.fabricmc.loader.api FabricLoader)
           (net.minecraft.core BlockPos)
           (net.minecraft.resources Identifier)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.world InteractionResult)
           (net.minecraft.world.item CreativeModeTabs)
           (net.minecraft.world.level ItemLike Level)))

(set! *warn-on-reflection* true)

(defn development? [] (.isDevelopmentEnvironment (FabricLoader/getInstance)))

(defn add-to-natural-blocks! "Puts things at the end of the Natural Blocks tab." [things]
  (.register (CreativeModeTabEvents/modifyOutputEvent CreativeModeTabs/NATURAL_BLOCKS)
             (reify CreativeModeTabEvents$ModifyOutput
               (modifyOutput [_ output]
                 (doseq [^ItemLike thing things] (.accept ^FabricCreativeModeTabOutput output thing))))))

(defn open-to-pipes!
  "Lets other mods' pipes reach the slots of these blocks. Fabric sees to that for anything a hopper can reach."
  [_blocks])

(defn also-known-as! "Lets worlds that still have something under its old name find it." [registry old new]
  (.addAlias ^FabricRegistry registry old new))

(defn tell-of-recipes! "Sends these recipes to every client, which the game does not do by itself." [_type serializer]
  (RecipeSynchronization/synchronizeRecipeSerializer serializer))

(def ^:private ^Identifier late (Identifier/fromNamespaceAndPath "gloamroot" "late"))

(defn on-use-block!
  "Calls (f player level hand hit), on both sides, before the block is asked. If it returns true, that was all the click did.
  Other mods come first, as some of them guard land."
  [f]
  (.addPhaseOrdering UseBlockCallback/EVENT Event/DEFAULT_PHASE late)
  (.register UseBlockCallback/EVENT late
             (reify UseBlockCallback
               (interact [_ player level hand hit]
                 (if (f player level hand hit) InteractionResult/SUCCESS InteractionResult/PASS)))))

(defn on-commands! "Calls (f dispatcher) whenever a server gathers its commands." [f]
  (.register CommandRegistrationCallback/EVENT
             (reify CommandRegistrationCallback (register [_ dispatcher _ _] (f dispatcher)))))

(defn refuse-damage! "Nothing is hurt while (f entity source) is true. Server side." [f]
  (.register ServerLivingEntityEvents/ALLOW_DAMAGE
             (reify ServerLivingEntityEvents$AllowDamage
               (allowDamage [_ entity source _] (not (f entity source))))))

(defn after-level-tick! "Calls (f level) at the end of each of a server level's ticks." [f]
  (.register ServerTickEvents/END_LEVEL_TICK
             (reify ServerTickEvents$EndLevelTick (onEndTick [_ level] (f level)))))

(defn on-server! "Calls (started server), and (stopped) once it is gone." [started stopped]
  (.register ServerLifecycleEvents/SERVER_STARTED
             (reify ServerLifecycleEvents$ServerStarted (onServerStarted [_ server] (started server))))
  (.register ServerLifecycleEvents/SERVER_STOPPED
             (reify ServerLifecycleEvents$ServerStopped (onServerStopped [_ _] (stopped)))))

(defn stand-in
  "A player who acts for another, who may be far away or offline. Mods that guard land know them by their id."
  [^ServerLevel level id]
  (FakePlayer/get level (GameProfile. id "[Gloamroot]")))

(defn may-break? "Whether no other mod forbids a player to break that block." [^Level level player ^BlockPos pos]
  (.beforeBlockBreak ^PlayerBlockBreakEvents$Before (.invoker PlayerBlockBreakEvents/BEFORE)
                     level player pos (.getBlockState level pos) (.getBlockEntity level pos)))

(defn may-place?
  "Whether no other mod forbids a player to put a block there. Fabric has no such question, but who may not break may not build."
  [level player pos]
  (may-break? level player pos))

(defn held-in-place? "Whether another mod asks that nothing carries this off. Mods on Fabric have no mark for it." [_item]
  false)
