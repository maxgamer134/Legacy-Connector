package org.kylebeep.legacyconnector.v1_20_1;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.Map;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.TickEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoadingStage;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime half of the Forge 1.20.1 facades ({@code legacyconnector/v1_20_1}): turns NeoForge 1.21.1's events into the old events the translated mods listen
 * to (tick events, the capability registration event) and exposes the capabilities of legacy block entities and entities to NeoForge. Created by the
 * runtime mod when the loader translated at least one 1.20.1 jar, Forge or Fabric ({@link #needed}).
 */
public final class Forge1201Runtime {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static volatile Set<String> modIds;
    private static volatile boolean active;

    private Forge1201Runtime() {
    }

    private static void keepCommands() {
        var kept = new org.kylebeep.legacyconnector.core.KeptCommands<net.minecraft.commands.CommandSourceStack>();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.server.ServerStartingEvent e) ->
                kept.starting(e.getServer().getCommands().getDispatcher()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.RegisterCommandsEvent e) -> {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            int moved = kept.rebuilt(server.getCommands().getDispatcher(), e.getDispatcher());
            if (moved > 0) LOG.info("{} command(s) added since the server started stay after the reload", moved);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> kept.stopped());
    }

    /** True once the Forge 1.20.1 facades are installed (a translated 1.20.1 mod of either loader is present): the layer's own hooks of 1.20.1 events ask it. */
    public static boolean active() {
        return active;
    }

    /** Forge 1.20.1's per-stage work queues ({@code ModLoadingStage}) run with the queue of NeoForge's event of that stage. */
    private static void runStageQueues(IEventBus modBus) {
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLConstructModEvent e) -> e.enqueueWork(ModLoadingStage.CONSTRUCT::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(ModLoadingStage.COMMON_SETUP::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(ModLoadingStage.SIDED_SETUP::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent e) -> e.enqueueWork(ModLoadingStage.SIDED_SETUP::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) -> e.enqueueWork(ModLoadingStage.ENQUEUE_IMC::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.InterModProcessEvent e) -> e.enqueueWork(ModLoadingStage.PROCESS_IMC::mcc$run));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) -> e.enqueueWork(ModLoadingStage.COMPLETE::mcc$run));
    }

    public static void init(IEventBus modBus) {
        active = true;
        Set<String> modIds = modIds();
        if (!modIds.isEmpty()) LOG.info("Forge 1.20.1 facades active for {} mod(s): {}", modIds.size(), modIds);
        if (!FABRIC.isEmpty()) LOG.info("1.20.1 helpers active for {} Fabric mod(s): {}", FABRIC.size(), FABRIC);
        modBus.addListener(Forge1201Runtime::onRegisterCapabilities);
        // before NeoForge's own providers for the same containers: the first one with an answer counts
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.BorrowedTypeTiles1201::register);
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201::register);
        // what hosted Fabric mods registered through Architectury before the containers existed goes on their buses now, before the registry events
        if (!FABRIC.isEmpty()) org.kylebeep.legacyconnector.compat.architectury.EarlyArchitectury.bind(modBus);
        // attributes a mod put into entities' defaults before it registered them
        org.kylebeep.legacyconnector.v1_20_1.migrate.UnregisteredAttributes1201.register(modBus);
        SelfTest1201.register();
        runStageQueues(modBus);
        org.kylebeep.legacyconnector.v1_20_1.migrate.MissingEggs1201.install(modBus);
        // NeoForge's milk fluid exists only when a mod enables it: a legacy mod whose data or code names it (MilkFluid1201)
        org.kylebeep.legacyconnector.v1_20_1.migrate.MilkFluid1201.enableIfNamed();
        // packets of 1.20.1 Architectury mods to clients whose ids the server never declared
        org.kylebeep.legacyconnector.v1_20_1.migrate.ArchitecturyNetCompat.install();
        modBus.addListener(Forge1201Runtime::onLoadComplete);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_12_2.client.BlendedBlockItems1122.registerInPlace(modBus);
        // 1.19.2 mods that open Items.ifPart2 list the bundle in the tools tab (Bundle1192)
        modBus.addListener(org.kylebeep.legacyconnector.v1_19_2.migrate.Bundle1192::onTabContents);
        // Forge 1.19.3/1.19.4 mods make their tabs in an event of their own
        modBus.addListener(org.kylebeep.legacyconnector.v1_19_2.migrate.TabRegisterEvent1194::onRegister);
        // Forge 1.20.1 registry ids 1.21.1 renamed or dropped (attributes, a loot condition): aliases; the stand-in types are there without a hosted mod too
        modBus.addListener(ForgeIds1201::onRegister);
        // Forge 1.20.1's missing-mappings step: the world's aliases from remaps come off when it closes (MissingMappings1201)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201::onServerStopped);
        // Forge posted the id mapping event before its own server stopped event (IdMappings1201)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.IdMappings1201::onServerStopped);
        // up to 1.15.2 a server was about to start before its world's data were read (OldServerStart1152)
        org.kylebeep.legacyconnector.v1_15_2.migrate.OldServerStart1152.install(modIds);
        // server configs read while the first data packs load (trade events): NeoForge fires those before the world's configs load
        org.kylebeep.legacyconnector.v1_20_1.migrate.EarlyServerConfigs1201.install(modBus, modIds);
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) -> LoadGuard1201.loadingDone());
        // the mods' registration is over: from here a walk of the blocks or items shows the host's newer ones too
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> RegistrationWalk1201.registrationOver());
        // Forge 1.20.1's ModLoader.hasCompletedState: each native lifecycle event means the states before it are done
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("CONFIG_LOAD"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("COMMON_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("COMMON_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("SIDED_SETUP"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.InterModProcessEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("ENQUEUE_IMC"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("PROCESS_IMC"));
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.completed("NETWORK_LOCK"));
        // Forge filled @ObjectHolder fields after each registry's event
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> ObjectHolders1201.inject());
        // items a bridged library's native build dropped and installed add-ons still name
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells.DroppedItems1201::onRegister);
        // vanilla states a refused block override took over after its registration go back to the vanilla block
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> legacyconnector.v1_20_1.ForgeApi1201.returnRefusedStates());
        // registries fire one after another for all mods: by a later registry's event the pot patterns of every mod are in
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.registries.RegisterEvent e) -> org.kylebeep.legacyconnector.v1_20_1.migrate.PotPatterns1201.fix());
        // Forge 1.18.2's RegistryEvent.Register<T> for jars hosted through forward stage B (before the deferred entries and holders of the same registry)
        org.kylebeep.legacyconnector.v1_18_2.Registry1182.install(modBus, modIds);
        // legacy features drawing from a level's random off the server thread (it was a java.util.Random up to 1.18.2)
        org.kylebeep.legacyconnector.core.worldgen.LegacyLevelRandom.install();
        // stairs whose base block (Forge's private stateSupplier, set by reflection) and liquid blocks whose fluid was a supplier: written once it answers
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (!e.getRegistryKey().equals(net.minecraft.core.registries.Registries.BLOCK)) {
                org.kylebeep.legacyconnector.v1_20_1.migrate.StairBases1201.resolvePending();
                org.kylebeep.legacyconnector.v1_20_1.migrate.LiquidBlocks1201.resolvePending();
            }
        });
        // Forge 36's RegistryEvent.NewRegistry (forward stage A1): mods make their own registries during NeoForge's NewRegistryEvent
        org.kylebeep.legacyconnector.v1_16_5.migrate.Registry1165.install(modBus, modIds);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper.flushDeferred(e));
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments::onNewRegistry);
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.registries.RegisterEvent e) ->
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.onRegister(e, modIds()));
        // the entity data serializers of plain cat and frog variants
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.PlainVariantSerializers1201::register);
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponents.COMPONENTS.register(modBus);
        // map decorations of legacy subclasses (1.20.1's MapDecoration was open, 1.21.1's is a record): one type per class and legacy type
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.MapDecorations1201::register);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (e.getRegistryKey().equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS)) {
                e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS,
                        helper -> legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.flushConditions(helper::register));
            }
            if (e.getRegistryKey().equals(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
                e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES,
                        helper -> legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.flushTypes(helper::register));
            }
        });
        modBus.addListener((net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent e) ->
                legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager.registerControllers(e, modIds));
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments::contribute);
        // the items the game's own enchantments took by class, in the tags 1.21.1 reads; in the bottom pack, so that any other pack can take one out
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addRecipeContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.EnchantableItems1201::contribute);
        // music discs: a jukebox_song data pack entry per legacy RecordItem plus the item's default jukebox_playable component
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyJukeboxSongs::onModifyDefaultComponents);
        // the main-hand modifiers 1.20.1 swords and tools set in their constructors: the item's default attribute_modifiers component
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemModifiers::onModifyDefaultComponents);
        // Item.maxDamage / maxStackSize written by reflection while mods load: the item's default max_damage / max_stack_size components
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201::onModifyDefaultComponents);
        // items of spell add-ons that wrote a tag into every new stack
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells.DefaultNbtItem::onModifyDefaultComponents);
        // Forge 36 tool types and digger block sets: the item's default tool component (rules per tool type and harvest level)
        modBus.addListener(org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165::onModifyDefaultComponents);
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyJukeboxSongs::contribute);
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201::contribute);
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_18_2.migrate.Paintings1182::contribute);
        // the job sites of professions of mods up to 1.18.2, which villagers without a job look for in a tag since 1.19
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addRecipeContributor(org.kylebeep.legacyconnector.v1_18_2.migrate.JobSites1182::contribute);
        // the plants that keep farmland, which Forge's farmland asked and 1.21.1's looks up in a tag
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.FarmlandPlants1201::contribute);
        org.kylebeep.legacyconnector.v1_20_1.migrate.CuriosSlots1201.install();
        // the map icon sheet legacy models and code name (1.20.5 split it into single icons)
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_20_1.client.MapIcons1201::contribute);
        // 1.13.2 was the last version whose blocks posted the harvest drops event
        if (modIds.stream().anyMatch(id -> sourceVersion(id).equals("1.13.2"))) {
            NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_13_2.migrate.LegacyHarvestDrops1132::onDrops);
            // and the last with an event of its own for a dead player's drops
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_13_2.migrate.PlayerDrops1132::onDrops);
            // and the last whose mobs decided themselves where they may spawn; a handler's answer goes before
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_13_2.migrate.SpawnRules1132::onCheck);
            // and the last whose worlds had listeners, told of entities after every mod had its say
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListeners1132::onJoin);
            NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListeners1132::onLeave);
        }
        // custom stats legacy mods make in common setup: their constant ids into the stat registry while it is open
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.CustomStats1201::onRegister);
        // what legacy mods put in vanilla maps NeoForge reads from data maps (hero gifts, compost chances, stripped logs)
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor(org.kylebeep.legacyconnector.v1_16_5.migrate.DataMaps1165::data);
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addLateContributor(org.kylebeep.legacyconnector.v1_20_1.migrate.LenientData1201::contribute);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel::registerAll);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel::registerAll);
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLibChannel::registerAll);
        // after the channels: the login wrapper exists only when a channel has login payloads
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange::register);
        // the mods and channels of the other side, told before the login payloads as in Forge's handshake
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.ConnectionExchange::register);
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.ConnectionExchange::registerTask);
        NeoForge.EVENT_BUS.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.ConnectionExchange::onServerLogin);
        // the order of the tool tiers, which a data pack may give
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.common.TierOrderSync::register);
        NeoForge.EVENT_BUS.addListener(legacyconnector.v1_20_1.net.minecraftforge.common.TierOrderSync::onDatapackSync);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            NeoForge.EVENT_BUS.addListener(legacyconnector.v1_20_1.net.minecraftforge.common.TierOrderSync.Client::onLogin);
            NeoForge.EVENT_BUS.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.ConnectionExchange.Client::onLogin);
        }
        // raw custom payloads on channels no 1.20.1 channel object owns; the login payloads of legacy channels (configuration phase)
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload::register);
        // NeoForge 20.2 to 20.4 mods register their payloads on an event of their own
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) ->
                net.neoforged.fml.ModLoader.postEvent(new legacyconnector.v1_20_4.net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent(e)));
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent e) ->
                net.neoforged.fml.ModLoader.postEvent(new legacyconnector.v1_20_4.net.neoforged.neoforge.network.event.OnGameConfigurationEvent(e)));
        modBus.addListener(legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange::registerTask);
        // Forge's "a player is logging in" event, which NeoForge kept and never posts
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.Negotiation1201::register);
        NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.Negotiation1201::onServerTick);
        // loot tables are parsed before the server exists: the handlers of legacy mods read enchantments through the registries of this reload
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.LootTableLoadEvent e) -> {
            org.kylebeep.legacyconnector.v1_20_1.migrate.LootTableRegistries.remember(e);
            // Forge before 1.20.5 built a pool's entries as an ArrayList, and handlers of this event added to it (by reflection or an access
            // transformer); 1.21.1's is the codec's immutable list: each pool gets a mutable copy, same entries, before the handlers run
            for (net.minecraft.world.level.storage.loot.LootPool pool : e.getTable().pools) {
                if (!(pool.entries instanceof java.util.ArrayList)) pool.entries = new java.util.ArrayList<>(pool.entries);
            }
        });
        // enchantments legacy code looked up while mods loaded: the ids this world lacks are reported as losses
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) ->
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.reportUnresolved());
        // 1.15.2 and older: the commands mods added when the server started stay after a /reload (KeptCommands)
        if (modIds.stream().anyMatch(id -> org.kylebeep.legacyconnector.core.LegacyKnockback.byChance(sourceVersion(id)))) keepCommands();
        // a Forge 36 tool whose harvest level depends on the stack, or a block whose tool depends on the state: their own answers decide
        if (modIds.stream().anyMatch(id -> before1165(sourceVersion(id)) || sourceVersion(id).startsWith("1.16"))) org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.contribute();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165::onHarvestCheck);
        // soils mods of 1.16.5 and older put into the hoe's table
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165::onTill);
        // Forge 1.19.2/1.20.1 code that rewrote every item's enchantment level answers (IForgeItem defaults): NeoForge's level event runs it
        NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantLevelHooks::onGetLevel);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> org.kylebeep.legacyconnector.v1_20_1.compat.ForgeItemDelegates1201.install());
        // after every mod's data components and before any item: the tag keys those components replaced
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> {
            if (e.getRegistryKey().equals(net.minecraft.core.registries.Registries.BLOCK)) org.kylebeep.legacyconnector.v1_20_1.compat.ModTagKeys1201.install();
        });
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> org.kylebeep.legacyconnector.v1_16_5.compat.ToolInfusionLevels1165.install());
        // 1.14.4 and 1.13.2 blocks answer themselves whether they hide their neighbours
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(org.kylebeep.legacyconnector.v1_14_4.migrate.Occlusion1144::apply));
        // offsets and loot tables blocks answered by method (1.14.4 to 1.18.2)
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(org.kylebeep.legacyconnector.v1_18_2.migrate.BlockAnswers1182::apply));
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onServerTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onLevelTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.GatherSkippedAttributeTooltipsEvent e) -> {
            if (org.kylebeep.legacyconnector.v1_20_1.migrate.TooltipHideFlags1201.hides(e.getStack(),
                    org.kylebeep.legacyconnector.v1_20_1.migrate.TooltipHideFlags1201.MODIFIERS)) e.setSkipAll(true);
        });
        NeoForge.EVENT_BUS.addListener(Forge1201Runtime::onEntityJoin);
        LegacyQueries1201.enable(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.HorseInventory1201::onArmour);
        org.kylebeep.legacyconnector.v1_20_1.migrate.AttributeSlots1201.enable(NeoForge.EVENT_BUS);
        legacyconnector.v1_20_1.CapsSave1201.enable(NeoForge.EVENT_BUS);
        Forge1201Events.init();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Forge1201Client.init(modBus);
    }

    /** The "1.20.1 content registered" line of the server self test (mirrors the 1.12.2 one). */
    private static void onLoadComplete(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        ObjectHolders1201.finish();
        StringBuilder sb = new StringBuilder();
        int blocks = 0;
        int items = 0;
        int entities = 0;
        int blockEntities = 0;
        for (String id : new java.util.TreeSet<>(modIds())) {
            // a reserved id loads as <id>_legacy, its content keeps the original namespace
            String ns = legacyconnector.v1_20_1.ForgeApi1201.originalNamespace(id);
            int b = count(BuiltInRegistries.BLOCK, ns);
            int i = count(BuiltInRegistries.ITEM, ns);
            int e = count(BuiltInRegistries.ENTITY_TYPE, ns);
            int t = count(BuiltInRegistries.BLOCK_ENTITY_TYPE, ns);
            blocks += b;
            items += i;
            entities += e;
            blockEntities += t;
            sb.append("\n  ").append(id).append(": ").append(b).append(" blocks, ").append(i).append(" items, ").append(e).append(" entities, ").append(t).append(" block entity types");
        }
        // FML stops the start at the first phase in which a mod fails (the failed mods are in the "Loading errors encountered" block of the log): reaching load
        // complete means every translated mod constructed and registered; tools/dev/verify/verify.py reads this line as mods_loaded_1201 / mods_failed_1201
        int contained = LoadGuard1201.failedCount();
        if (contained > 0) {
            Map<String, String> leftOut = LoadGuard1201.leftOut();
            Map<String, String> kept = LoadGuard1201.kept();
            if (!leftOut.isEmpty()) LOG.error("Legacy 1.20.1 mods that cannot run here (a load-phase handler uses something 1.21.1 lacks; contained{}): {}",
                    LoadGuard1201.nextLaunch(org.kylebeep.legacyconnector.core.LegacyConfig.quarantineEnabled()), leftOut);
            if (!kept.isEmpty()) LOG.error("Legacy 1.20.1 mods whose load-phase handlers threw (contained; not a missing API, so the mod keeps loading and may be "
                    + "incomplete): {}", kept);
        }
        LOG.info("Legacy 1.20.1 mods: {} loaded, {} failed", modIds().size() - contained, contained);
        logFabricMods();
        // a block item registered before its block resolved (a supplier read too early) answers getBlock() null: other mods iterating the items throw
        java.util.List<String> blockless = new java.util.ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == null) blockless.add(String.valueOf(BuiltInRegistries.ITEM.getKey(item)) + " (" + item.getClass().getName() + ")");
        }
        if (!blockless.isEmpty()) LOG.error("Block items without a block ({}): {}", blockless.size(), blockless);
        // 1.20.1's SmithingTemplateItem named every template "item.minecraft.smithing_template" ("Smithing Template"); 1.21.1 names each by its own key, which a
        // mod written for 1.20.1 never defined (Alex's Caves' Polarity template showed its translation key)
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (modIds().contains(entry.getKey().location().getNamespace()) && entry.getValue() instanceof net.minecraft.world.item.SmithingTemplateItem template) {
                org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.table("en_us").putIfAbsent(template.getDescriptionId(), "Smithing Template");
            }
        }
        LOG.info("1.20.1 content registered: {} blocks, {} items, {} entity types, {} block entity types in {} mod(s){}", blocks, items, entities, blockEntities, modIds().size(), sb);
    }

    /** Which of the translated Fabric mods Sinytra Connector loaded, and what each registered; tools/dev/verify/verify.py reads the first line. */
    private static void logFabricMods() {
        if (FABRIC.isEmpty()) return;
        // a mod is listed by its own id and, when that has a '-', also by the id its container has
        Map<String, Set<String>> mods = new java.util.TreeMap<>();
        for (String id : FABRIC) mods.computeIfAbsent(id.replace('-', '_'), k -> new java.util.TreeSet<>()).add(id);
        java.util.List<String> loaded = new java.util.ArrayList<>(), missing = new java.util.ArrayList<>();
        mods.forEach((key, ids) -> (ids.stream().anyMatch(ModList.get()::isLoaded) ? loaded : missing).add(key));
        LOG.info("Fabric 1.20.1 mods: {} loaded, {} failed; loaded {}; not loaded {}", loaded.size(), missing.size(), loaded, missing);
        // the loader (fabric/FailedStarts) never leaves out a mod that has worked in this game folder: a world may hold its content
        try {
            java.nio.file.Path file = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("fabric-worked.txt");
            Set<String> worked = new java.util.TreeSet<>(loaded);
            if (java.nio.file.Files.isRegularFile(file)) worked.addAll(java.nio.file.Files.readAllLines(file));
            java.nio.file.Files.write(file, worked);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not note the Fabric mods that work: {}", e.toString());
        }
        for (String key : loaded) {
            int[] n = new int[4];
            for (String ns : mods.get(key)) {
                n[0] += count(BuiltInRegistries.BLOCK, ns);
                n[1] += count(BuiltInRegistries.ITEM, ns);
                n[2] += count(BuiltInRegistries.ENTITY_TYPE, ns);
                n[3] += count(BuiltInRegistries.BLOCK_ENTITY_TYPE, ns);
            }
            LOG.info("Fabric 1.20.1 mod {}: {} blocks, {} items, {} entity types, {} block entity types", key, n[0], n[1], n[2], n[3]);
        }
    }

    private static int count(net.minecraft.core.Registry<?> registry, String namespace) {
        int n = 0;
        for (var key : registry.keySet()) if (key.getNamespace().equals(namespace)) n++;
        return n;
    }

    /**
     * The Fabric 1.20.1 mods the loader translated for Sinytra Connector. They use the layer's 1.20.1 helpers (payloads, components, enchantments), but are
     * none of {@link #modIds}: those have Forge mod containers, listeners and load order.
     */
    public static Set<String> fabricModIds() {
        return FABRIC;
    }

    private static final Set<String> FABRIC = ids(Flags.FABRIC1201_MODS.get(""));

    /** Whether a mod for 1.20.1 or an older in-place version, of either loader, is translated: the runtime starts, and the game reads some things the 1.20.1 way. */
    public static boolean needed() {
        return NEEDED;
    }

    /** Read once: registry lookups ask it, and the loader sets both flags before any game class loads. */
    private static final boolean NEEDED = needed(Flags.FORGE1201_MODS.get(""), Flags.FABRIC1201_MODS.get(""));

    static boolean needed(String forge, String fabric) {
        return !ids(forge).isEmpty() || !ids(fabric).isEmpty();
    }

    /** The translated mods of both loaders, for what concerns a mod's data and assets. */
    public static Set<String> contentModIds() {
        Set<String> all = new HashSet<>(modIds());
        all.addAll(FABRIC);
        return all;
    }

    private static Set<String> ids(String list) {
        Set<String> out = new HashSet<>();
        for (String id : list.split(",")) if (!id.isBlank()) out.add(id.strip());
        return java.util.Collections.unmodifiableSet(out);
    }

    /**
     * The translated Forge 1.20.1 mods. Read from the loader's flag on first use, not in {@link #init}: mods are constructed in parallel, and one that registers
     * listeners before this mod's constructor ran must already count as translated (its handlers get the load guard and Forge's register order).
     */
    public static Set<String> modIds() {
        Set<String> ids = modIds;
        if (ids == null) {
            Set<String> read = new HashSet<>(Arrays.asList(Flags.FORGE1201_MODS.get("").split(",")));
            read.remove("");
            modIds = ids = java.util.Collections.unmodifiableSet(read);
        }
        return ids;
    }

    private static volatile Map<String, String> sources;

    /**
     * The Minecraft version a translated mod was made for: "1.20.1", or the older version of a jar hosted through the 1.20.1 pipeline (1.16.5 to 1.19.2), as
     * the loader recorded it. Messages name the version the user installed.
     */
    public static String sourceVersion(String modId) {
        Map<String, String> s = sources;
        if (s == null) {
            Map<String, String> read = new java.util.HashMap<>();
            for (String e : Flags.FORGE1201_SOURCES.get("").split(",")) {
                int eq = e.indexOf('=');
                if (eq > 0) read.put(e.substring(0, eq), e.substring(eq + 1));
            }
            sources = s = java.util.Collections.unmodifiableMap(read);
        }
        return s.getOrDefault(modId, "1.20.1");
    }

    /** Whether {@code modId} is a mod of 1.16.5 or an older version of the in-place pipeline (1.15.2 to 1.13.2), whose jars pass the 1.16.5 stage too. */
    public static boolean upTo1165(String modId) {
        return switch (sourceVersion(modId)) {
            case "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2" -> true;
            default -> false;
        };
    }

    /** Whether {@code source} (a {@link #sourceVersion}) is a version before 1.16.5: 1.15.2, 1.14.4 or 1.13.2, whose jars pass the 1.15.2 stage. */
    public static boolean before1165(String source) {
        return switch (source) {
            case "1.15.2", "1.14.4", "1.13.2" -> true;
            default -> false;
        };
    }

    // ---- tick events ------------------------------------------------------------------------------------------------------

    private static void onServerTickPre(ServerTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.START, e::hasTime));
    }

    private static void onServerTickPost(ServerTickEvent.Post e) {
        legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange.serverTick();
        NeoForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.END, e::hasTime));
    }

    private static void onLevelTickPre(LevelTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(org.kylebeep.legacyconnector.v1_17_1.migrate.WorldTick1171.of(side(e.getLevel().isClientSide), TickEvent.Phase.START, e.getLevel(), e::hasTime));
    }

    private static void onLevelTickPost(LevelTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(org.kylebeep.legacyconnector.v1_17_1.migrate.WorldTick1171.of(side(e.getLevel().isClientSide), TickEvent.Phase.END, e.getLevel(), e::hasTime));
    }

    private static void onPlayerTickPre(PlayerTickEvent.Pre e) {
        NeoForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, e.getEntity()));
    }

    private static void onPlayerTickPost(PlayerTickEvent.Post e) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.InventoryTicks1201.tick(e.getEntity());
        NeoForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, e.getEntity()));
    }

    static LogicalSide side(boolean clientSide) {
        return clientSide ? LogicalSide.CLIENT : LogicalSide.SERVER;
    }

    // ---- capabilities -----------------------------------------------------------------------------------------------------

    private static void onEntityJoin(EntityJoinLevelEvent e) {
        Caps1201.attach(e.getEntity());
    }

    private static void onRegisterCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // Forge's registration event goes to the mods that listen to it, on their own mod buses
        for (String id : modIds) {
            ModList.get().getModContainerById(id).ifPresent(c -> {
                if (c.getEventBus() == null) return; // a data-only mod has no event bus
                try {
                    c.getEventBus().post(new RegisterCapabilitiesEvent());
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed in its capability registration: {}", id, ex.toString());
                }
            });
        }
        // legacy block entities and entities answer getCapability themselves: make NeoForge ask them
        int types = 0;
        for (var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace())) continue;
            var type = entry.getValue();
            bridge(event, type, Capabilities.ItemHandler.BLOCK, ForgeCapabilities.ITEM_HANDLER);
            bridge(event, type, Capabilities.FluidHandler.BLOCK, ForgeCapabilities.FLUID_HANDLER);
            bridge(event, type, Capabilities.EnergyStorage.BLOCK, ForgeCapabilities.ENERGY);
            types++;
        }
        // vanilla furnaces: Forge 1.20.1 let mods inject into their getCapability (put back by FurnaceCapabilitiesLegacy1201Mixin); what a mod adds
        // there reaches NeoForge's fluid and energy lookups (the item handlers stay NeoForge's own: hoppers ask them often)
        if (!modIds.isEmpty()) {
            for (var type : java.util.List.of(net.minecraft.world.level.block.entity.BlockEntityType.FURNACE, net.minecraft.world.level.block.entity.BlockEntityType.BLAST_FURNACE,
                    net.minecraft.world.level.block.entity.BlockEntityType.SMOKER)) {
                bridge(event, type, Capabilities.FluidHandler.BLOCK, ForgeCapabilities.FLUID_HANDLER);
                bridge(event, type, Capabilities.EnergyStorage.BLOCK, ForgeCapabilities.ENERGY);
            }
        }
        for (var entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace())) continue;
            var type = entry.getValue();
            bridgeEntity(event, type, Capabilities.ItemHandler.ENTITY, ForgeCapabilities.ITEM_HANDLER);
            bridgeEntity(event, type, Capabilities.FluidHandler.ENTITY, ForgeCapabilities.FLUID_HANDLER);
            bridgeEntity(event, type, Capabilities.EnergyStorage.ENTITY, ForgeCapabilities.ENERGY);
        }
        // legacy items that declare initCapabilities(stack, nbt): the provider of the stack answers NeoForge's item capabilities too
        int items = 0;
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (!modIds.contains(entry.getKey().location().getNamespace())) continue;
            if (!(entry.getValue() instanceof Caps1201.InitCapabilities1201)) {
                milkBucket(event, entry.getValue());
                continue;
            }
            bridgeItem(event, entry.getValue(), Capabilities.ItemHandler.ITEM, ForgeCapabilities.ITEM_HANDLER);
            bridgeItem(event, entry.getValue(), Capabilities.FluidHandler.ITEM, ForgeCapabilities.FLUID_HANDLER_ITEM);
            bridgeItem(event, entry.getValue(), Capabilities.EnergyStorage.ITEM, ForgeCapabilities.ENERGY);
            items++;
        }
        if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) {
            try {
                org.kylebeep.legacyconnector.v1_20_1.migrate.CuriosCompat.registerCapabilities(event);
            } catch (LinkageError e) {
                // the loaded Curios is not the 1.21.1 one this bridge is written for (a 1.20.1 copy a mod bundles, translated because no 1.21.1 build is
                // installed): that copy keeps its own 1.20.1 capability, the bridge stays out
                LOG.warn("Curios item capabilities are not bridged: the installed Curios is not the NeoForge 1.21.1 build ({}); install Curios for 1.21.1", e.toString());
            }
        }
        org.kylebeep.legacyconnector.compat.LibraryCompat.registerCapabilities(event);
        LOG.info("Capabilities of {} legacy block entity type(s) and {} item(s) are visible to NeoForge", types, items);
    }

    /**
     * Forge gave every {@code MilkBucketItem}, subclasses too, a bucket fluid handler; NeoForge gives it to the vanilla milk bucket only. An item with an
     * {@code initCapabilities} of its own is not asked here: it answers itself (and its {@code super} call gets the handler, {@code ForgeApi1201}).
     */
    static void milkBucket(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.item.Item item) {
        if (!(item instanceof net.minecraft.world.item.MilkBucketItem)) return;
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper(stack), item);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridge(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.level.block.entity.BlockEntityType type,
            BlockCapability neo, Capability forge) {
        event.registerBlockEntity(neo, type, (be, side) -> {
            if (!(be instanceof ICapabilityProvider p)) return null;
            return Caps1201.bridged(be, () -> p.getCapability(forge, (net.minecraft.core.Direction) side).resolve().filter(forge::mcc$fits).orElse(null));
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridgeItem(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.item.Item item,
            net.neoforged.neoforge.capabilities.ItemCapability neo, Capability forge) {
        event.registerItem(neo, (stack, ctx) -> {
            ICapabilityProvider p = Caps1201.itemProvider((net.minecraft.world.item.ItemStack) stack);
            return p == null ? null : Caps1201.bridged(stack, () -> p.getCapability(forge, null).resolve().filter(forge::mcc$fits).orElse(null));
        }, item);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridgeEntity(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event, net.minecraft.world.entity.EntityType type,
            EntityCapability neo, Capability forge) {
        event.registerEntity(neo, type, (entity, ctx) -> {
            if (!(entity instanceof ICapabilityProvider p)) return null;
            return Caps1201.bridged(entity, () -> p.getCapability(forge, ctx instanceof net.minecraft.core.Direction d ? d : null).resolve().filter(forge::mcc$fits).orElse(null));
        });
    }
}
