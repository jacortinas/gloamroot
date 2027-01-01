(ns gloamroot.loader
  "Everything the mod asks of its mod loader. This is NeoForge's; Fabric has its own, with the same functions."
  (:import (com.mojang.authlib GameProfile)
           (java.util.function Consumer)
           (net.minecraft.core BlockPos Direction)
           (net.minecraft.server.level ServerLevel)
           (net.minecraft.world InteractionResult WorldlyContainer)
           (net.minecraft.world.entity.item ItemEntity)
           (net.minecraft.world.item CreativeModeTabs)
           (net.minecraft.world.item.crafting RecipeType)
           (net.minecraft.world.level GameType ItemLike Level)
           (net.minecraft.world.level.block Block)
           (net.neoforged.bus.api EventPriority IEventBus)
           (net.neoforged.fml ModLoadingContext)
           (net.neoforged.fml.loading FMLEnvironment)
           (net.neoforged.neoforge.capabilities Capabilities$Item IBlockCapabilityProvider RegisterCapabilitiesEvent)
           (net.neoforged.neoforge.common CommonHooks NeoForge)
           (net.neoforged.neoforge.common.util BlockSnapshot FakePlayerFactory)
           (net.neoforged.neoforge.event EventHooks BuildCreativeModeTabContentsEvent OnDatapackSyncEvent RegisterCommandsEvent)
           (net.neoforged.neoforge.event.entity.living LivingIncomingDamageEvent)
           (net.neoforged.neoforge.event.entity.player PlayerInteractEvent$RightClickBlock)
           (net.neoforged.neoforge.event.server ServerStartedEvent ServerStoppedEvent)
           (net.neoforged.neoforge.event.tick LevelTickEvent$Post)
           (net.neoforged.neoforge.registries IRegistryExtension)
           (net.neoforged.neoforge.transfer.item WorldlyContainerWrapper)))

(set! *warn-on-reflection* true)

(defn- listen! [^IEventBus bus ^Class event f]
  (.addListener bus event (reify Consumer (accept [_ e] (f e)))))

(defn- in-game! "For what happens while the game is played." [event f] (listen! NeoForge/EVENT_BUS event f))

(defn- in-loading! "For what happens to this mod alone, while the game starts." [event f]
  (listen! (.getEventBus (.getActiveContainer (ModLoadingContext/get))) event f))

(defn development? [] (not (FMLEnvironment/isProduction)))

(defn add-to-natural-blocks! "Puts things at the end of the Natural Blocks tab." [things]
  (in-loading! BuildCreativeModeTabContentsEvent
               (fn [^BuildCreativeModeTabContentsEvent e]
                 (when (= CreativeModeTabs/NATURAL_BLOCKS (.getTabKey e))
                   (doseq [^ItemLike thing things] (.accept e thing))))))

(defn open-to-pipes!
  "Lets other mods' pipes reach the slots of these blocks. Hoppers find them by themselves."
  [blocks]
  (in-loading! RegisterCapabilitiesEvent
               (fn [^RegisterCapabilitiesEvent e]
                 (.registerBlock e Capabilities$Item/BLOCK
                                 (reify IBlockCapabilityProvider
                                   (getCapability [_ _level _pos _state entity side]
                                     (when (instance? WorldlyContainer entity) (WorldlyContainerWrapper. entity side))))
                                 (into-array Block blocks)))))

(defn also-known-as! "Lets worlds that still have something under its old name find it." [registry old new]
  (.addAlias ^IRegistryExtension registry old new))

(defn tell-of-recipes! "Sends these recipes to every client, which the game does not do by itself." [type _serializer]
  (in-game! OnDatapackSyncEvent
            (fn [^OnDatapackSyncEvent e]
              (.sendRecipes e ^"[Lnet.minecraft.world.item.crafting.RecipeType;" (into-array RecipeType [type])))))

(defn on-use-block!
  "Calls (f player level hand hit), on both sides, before the block is asked. If it returns true, that was all the click did.
  Other mods come first, as some of them guard land."
  [f]
  (.addListener NeoForge/EVENT_BUS EventPriority/LOW PlayerInteractEvent$RightClickBlock
                (reify Consumer
                  (accept [_ e]
                    (let [^PlayerInteractEvent$RightClickBlock e e]
                      (when (f (.getEntity e) (.getLevel e) (.getHand e) (.getHitVec e))
                        (.setCancellationResult e InteractionResult/SUCCESS)
                        (.setCanceled e true)))))))

(defn on-commands! "Calls (f dispatcher) whenever a server gathers its commands." [f]
  (in-game! RegisterCommandsEvent (fn [^RegisterCommandsEvent e] (f (.getDispatcher e)))))

(defn refuse-damage! "Nothing is hurt while (f entity source) is true. Server side." [f]
  (in-game! LivingIncomingDamageEvent
            (fn [^LivingIncomingDamageEvent e]
              (when (f (.getEntity e) (.getSource e)) (.setCanceled e true)))))

(defn after-level-tick! "Calls (f level) at the end of each of a server level's ticks." [f]
  (in-game! LevelTickEvent$Post
            (fn [^LevelTickEvent$Post e]
              ;; NeoForge tells of the client's levels too.
              (when (instance? ServerLevel (.getLevel e)) (f (.getLevel e))))))

(defn on-server! "Calls (started server), and (stopped) once it is gone." [started stopped]
  (in-game! ServerStartedEvent (fn [^ServerStartedEvent e] (started (.getServer e))))
  (in-game! ServerStoppedEvent (fn [_] (stopped))))

(defn stand-in
  "A player who acts for another, who may be far away or offline. Mods that guard land know them by their id."
  [^ServerLevel level id]
  (FakePlayerFactory/get level (GameProfile. id "[Gloamroot]")))

(defn may-break? "Whether no other mod forbids a player to break that block." [^Level level player ^BlockPos pos]
  (not (.isCanceled (CommonHooks/fireBlockBreak level GameType/SURVIVAL player pos (.getBlockState level pos)))))

(defn may-place? "Whether no other mod forbids a player to put a block there." [^Level level player ^BlockPos pos]
  (not (EventHooks/onBlockPlace player (BlockSnapshot/create (.dimension level) level pos) Direction/UP)))

(defn held-in-place? "Whether another mod asks that nothing carries this off. Magnets of all kinds heed the same mark." [^ItemEntity item]
  (.getBooleanOr (.getPersistentData item) "PreventRemoteMovement" false))
