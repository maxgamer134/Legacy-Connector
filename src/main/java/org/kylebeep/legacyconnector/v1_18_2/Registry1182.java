package org.kylebeep.legacyconnector.v1_18_2;

import java.util.List;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.event.RegistryEvent;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Forge 1.18.2's {@code RegistryEvent.Register<T>} for the hosted mods: during NeoForge's {@code RegisterEvent} of a registry the event is posted on
 * the mod bus of every hosted Forge mod, typed with the registry's entry class (the generic guard delivers it only to handlers of that type). The
 * registry handle takes {@code register(entry)} with the name the entry carries (RegistryNames1182). Registries 1.18.2 had no Forge registry for (and
 * data driven ones) get no event, as on Forge.
 */
public final class Registry1182 {
    /** Forge 40's {@code forge:world_types} (entry class {@code ForgeWorldPreset}). */
    static final ResourceKey<Registry<Object>> WORLD_TYPES =
            ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "world_types"));
    private static final Map<ResourceKey<?>, Class<?>> TYPES = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        TYPES.put(Registries.BLOCK, net.minecraft.world.level.block.Block.class);
        TYPES.put(Registries.ITEM, net.minecraft.world.item.Item.class);
        TYPES.put(Registries.FLUID, net.minecraft.world.level.material.Fluid.class);
        TYPES.put(Registries.MOB_EFFECT, net.minecraft.world.effect.MobEffect.class);
        TYPES.put(Registries.SOUND_EVENT, net.minecraft.sounds.SoundEvent.class);
        TYPES.put(Registries.POTION, net.minecraft.world.item.alchemy.Potion.class);
        TYPES.put(Registries.ENTITY_TYPE, net.minecraft.world.entity.EntityType.class);
        TYPES.put(Registries.BLOCK_ENTITY_TYPE, net.minecraft.world.level.block.entity.BlockEntityType.class);
        TYPES.put(Registries.PARTICLE_TYPE, net.minecraft.core.particles.ParticleType.class);
        TYPES.put(Registries.MENU, net.minecraft.world.inventory.MenuType.class);
        TYPES.put(Registries.RECIPE_SERIALIZER, net.minecraft.world.item.crafting.RecipeSerializer.class);
        TYPES.put(Registries.ATTRIBUTE, net.minecraft.world.entity.ai.attributes.Attribute.class);
        TYPES.put(Registries.STAT_TYPE, net.minecraft.stats.StatType.class);
        TYPES.put(Registries.VILLAGER_PROFESSION, net.minecraft.world.entity.npc.VillagerProfession.class);
        TYPES.put(Registries.POINT_OF_INTEREST_TYPE, net.minecraft.world.entity.ai.village.poi.PoiType.class);
        TYPES.put(Registries.MEMORY_MODULE_TYPE, net.minecraft.world.entity.ai.memory.MemoryModuleType.class);
        TYPES.put(Registries.SENSOR_TYPE, net.minecraft.world.entity.ai.sensing.SensorType.class);
        TYPES.put(Registries.SCHEDULE, net.minecraft.world.entity.schedule.Schedule.class);
        TYPES.put(Registries.ACTIVITY, net.minecraft.world.entity.schedule.Activity.class);
        TYPES.put(Registries.CARVER, net.minecraft.world.level.levelgen.carver.WorldCarver.class);
        TYPES.put(Registries.FEATURE, net.minecraft.world.level.levelgen.feature.Feature.class);
        TYPES.put(Registries.CHUNK_STATUS, net.minecraft.world.level.chunk.status.ChunkStatus.class);
        TYPES.put(Registries.BLOCK_STATE_PROVIDER_TYPE, net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType.class);
        TYPES.put(Registries.FOLIAGE_PLACER_TYPE, net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType.class);
        TYPES.put(Registries.TREE_DECORATOR_TYPE, net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType.class);
        TYPES.put(Registries.PAINTING_VARIANT, net.minecraft.world.entity.decoration.PaintingVariant.class);
        // Forge's DataSerializerEntry (up to 1.19.2) is the serializer itself since 1.19.3 (forward/1.19.2/forge-classes.tsv): a register made by that class
        // (DeferredRegister.create(DataSerializerEntry.class, modid)) fills NeoForge's entity data serializer registry
        TYPES.put(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, net.minecraft.network.syncher.EntityDataSerializer.class);
        TYPES.put(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, org.kylebeep.legacyconnector.v1_18_2.loot.GlobalLootModifierSerializer1182.class);
        // Forge 40's world type registry: no registry in 1.21.1, only the last legacy event (afterRegisterEvents)
        // 1.18.2's structure features are structure types of 1.21.1 (ForgeRegistries.STRUCTURE_FEATURES, Structures1182)
        TYPES.put(Registries.STRUCTURE_TYPE, org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182.class);
        // biomes: data in 1.21.1, no RegisterEvent; their legacy event goes out at the end, into the 1.19.2 built-in registry stand-in (data pack files)
        TYPES.put(Registries.BIOME, net.minecraft.world.level.biome.Biome.class);
        TYPES.put(WORLD_TYPES, org.kylebeep.legacyconnector.v1_18_2.world.ForgeWorldPreset1182.class);
        // Forge 36's world type registry (Registries1165, the layer's legacyconnector:world_type_1165, spelled out so this class does not initialize it):
        // a 1.16 mod's RegistryEvent.Register<ForgeWorldType> registers into it, and its types become world presets (WorldTypePresets1165)
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "world_type_1165")),
                org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165.class);
        // Forge 31's dimension maker registries (Registries1152, spelled out for the same reason)
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "mod_dimension_1152")),
                org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152.class);
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "chunk_generator_type_1152")),
                org.kylebeep.legacyconnector.v1_15_2.world.LegacyGeneratorType1152.class);
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "biome_source_type_1152")),
                org.kylebeep.legacyconnector.v1_15_2.world.LegacyBiomeSourceType1152.class);
        // Forge 36's surface builder registry: no registry in 1.21.1, only its legacy event (SurfaceBuilders1165)
        TYPES.put(org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165.KEY, org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.class);
        // Forge 36/37's decorator registry (Features1171.DECORATOR_KEY, spelled out so this class does not initialize Features1171): mods filed their
        // decorators in its legacy event, and data pack placements name them (Placements1171.ModDecorator)
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "decorator_1171")),
                org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171.class);
        // Forge 36/37's block placer type registry (BlockPlacerType1171.KEY, spelled out for the same reason)
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "block_placer_type_1171")),
                org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171.class);
        // Keep this key independent of ForgeRegistries.Keys: initializing that nested class reaches
        // LegacyEnchantments.REGISTRY and creates its RegistryBuilder during this late registry
        // event, after NeoForge's NewRegistryEvent has already fired.
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_enchantment")),
                org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment.class);
    }

    private Registry1182() {}

    /** Hooks the event into the layer's mod bus; {@code modIds} are the hosted Forge mods (1.18.2 jars among them). */
    public static void install(IEventBus layerBus, Collection<String> modIds) {
        installedModIds = List.copyOf(modIds);
        // what waited for the items: before any mod's handler or deferred register of the next registry (a potion made with the mod's own effect)
        layerBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (RegisterEvent e) -> {
            if (itemsDueBefore(e.getRegistryKey())) refreshBlockItems();
            afterItems(e.getRegistryKey(), modIds);
        });
        layerBus.addListener((RegisterEvent e) -> post(e.getRegistryKey(), modIds));
        // the LOW and LOWEST handlers of the legacy events posted so far: by this phase every mod's deferred register has registered its entries
        layerBus.addListener(net.neoforged.bus.api.EventPriority.LOW, (RegisterEvent e) -> postLate(modIds, e.getRegistryKey()));
        // Forge 40 fluid attributes become fluid types, registered after the fluids
        layerBus.addListener(org.kylebeep.legacyconnector.v1_18_2.fluids.Fluids1182::register);
        // BiomeLoadingEvent through a biome modifier of the layer
        org.kylebeep.legacyconnector.v1_18_2.world.Biomes1182.install(layerBus);
        // ArgumentTypes.register: command argument types into their 1.19 registry
        org.kylebeep.legacyconnector.v1_18_2.migrate.Arguments1182.install(layerBus);
        // a level's random drawn from off its thread (1.18.2's Level.random was a thread-safe java.util.Random)
        org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.install();
        org.kylebeep.legacyconnector.v1_19_2.migrate.DataRegisters1192.install(layerBus);
        // 1.19.2 command arguments that need the build context of the command registration (Commands1192)
        org.kylebeep.legacyconnector.v1_19_2.migrate.Commands1192.install();
        // names block items without a block (a registry walk in a mod fails on them without an id)
        org.kylebeep.legacyconnector.v1_20_1.migrate.BlockItemCheck1201.install(layerBus);
        org.kylebeep.legacyconnector.v1_18_2.world.structure.Structures1182.install(layerBus);
        org.kylebeep.legacyconnector.v1_18_2.compat.RegistryEntryAcceptorCompat1182.install();
    }

    /** The entry class the 1.18.2 event of {@code key} was typed with, or null (no Forge registry in 1.18.2). */
    public static Class<?> typeOf(ResourceKey<?> key) {
        return TYPES.get(key);
    }

    /**
     * A registry a legacy mod made with {@code RegistryBuilder.setType(type)} (Forge 36-40): its {@code RegistryEvent.Register<type>} is posted during
     * NeoForge's {@code RegisterEvent} of it like a built-in one's, so the mod's own handler fills it. A key already typed keeps its type.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void modRegistry(ResourceKey<?> key, Class<?> type) {
        if (key != null && type != null && TYPES.putIfAbsent(key, type) == null) MOD_REGISTRIES.add(key);
        // holders asked for by this class before the registry existed take its key (another mod's register asked for while it constructs,
        // e.g. parts created for a registry made in the NewRegistry event, hold a provisional key until now)
        if (key != null && type != null) org.kylebeep.legacyconnector.v1_18_2.migrate.Registries1182.named(type, (ResourceKey) key);
    }

    /** The registries legacy mods made ({@link #modRegistry}): their entry count is logged after their event. */
    private static final java.util.Set<ResourceKey<?>> MOD_REGISTRIES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The entry classes of the registries 1.18.2 had a Forge registry for. */
    public static Collection<Class<?>> registryTypes() {
        return java.util.Collections.unmodifiableCollection(TYPES.values());
    }

    /** The registry whose 1.18.2 entry class is exactly {@code type}, or null. */
    public static ResourceKey<? extends Registry<?>> keyOf(Class<?> type) {
        for (Map.Entry<ResourceKey<?>, Class<?>> e : TYPES.entrySet()) {
            if (e.getValue() == type) return (ResourceKey) e.getKey();
        }
        return null;
    }

    /**
     * Forge 25 to 40 posted the events of blocks, then items, then every other registry by name. NeoForge fires attributes before blocks; their legacy event
     * goes out right after the block event, before the items, whose modifiers name them: no 1.13.2 to 1.18.2 mod was found whose attribute handler reads an item.
     * 1.18.2 code cannot rely on these entries at block construction, and libraries take the block event as the first one (Cyclops Core refuses entries
     * after "its registration event"). Only the legacy event moves: deferred registers and native mods keep NeoForge's order, and the registries stay open
     * until every event has been posted.
     */
    static final List<ResourceKey<? extends Registry<?>>> AFTER_BLOCKS_IN_FORGE_40 = List.of(Registries.ATTRIBUTE);

    private static final List<ResourceKey<? extends Registry<?>>> HELD = new ArrayList<>();
    private static boolean blocksPosted;

    /**
     * Registries NeoForge fires before the items whose legacy event came after the item event, in Forge's order (by name). A mod's handler that reads one of
     * its items found it registered on Forge and nothing here: an entity's drop or a projectile's item, sounds named after an instrument mod's items, an
     * effect named after the item that gives it ({@code @ObjectHolder} field: null, and every effect of the handler was lost). The events go out before
     * the first register event after the item event, when every mod bus has had its items; deferred registers and native mods keep NeoForge's order.
     * What the items were made with before is looked up later: an effect by {@code HolderCompat.holder}, a bucket's fluid by {@code LiquidBlocks1201}.
     */
    static final List<ResourceKey<? extends Registry<?>>> AFTER_ITEMS_IN_FORGE_40 =
            List.of(Registries.ENTITY_TYPE, Registries.FLUID, Registries.MOB_EFFECT, Registries.SOUND_EVENT);

    /**
     * NeoForge fires villager professions right before points of interest; by name, Forge posted them after: a profession handler reads the mod's point of
     * interest (the field its own handler filled). Theirs goes out before the first register event after the points of interest.
     */
    private static boolean professionsHeld, pointsPosted;

    private static final List<ResourceKey<? extends Registry<?>>> HELD_FOR_ITEMS = new ArrayList<>();
    private static boolean itemsPosted;
    private static boolean afterItemsPosted;

    /**
     * Whether the legacy event of {@code key} is still held until after the block or the item event. A mod's supplier of such
     * an entry must not be asked yet: a memoizing one would keep the null for good, and Forge 40 did not ask while blocks were built.
     */
    public static boolean legacyEventPending(ResourceKey<?> key) {
        if (installedModIds == null) return false;
        synchronized (HELD) {
            return AFTER_BLOCKS_IN_FORGE_40.contains(key) ? !blocksPosted : AFTER_ITEMS_IN_FORGE_40.contains(key) && !afterItemsPosted;
        }
    }

    /** Before the first register event after the item event: every mod bus (deferred registers included) has had its items. */
    static void afterItems(ResourceKey<? extends Registry<?>> next, Collection<String> modIds) {
        if (!next.equals(Registries.POINT_OF_INTEREST_TYPE)) postHeldProfessions(modIds);
        if (itemsDueBefore(next)) postHeldForItems(modIds);
    }

    /** Whether {@code next} is the first register event after the item event. */
    private static boolean itemsDueBefore(ResourceKey<? extends Registry<?>> next) {
        synchronized (HELD) {
            return itemsPosted && !afterItemsPosted && !next.equals(Registries.ITEM);
        }
    }

    private static void refreshBlockItems() {
        int fixed = org.kylebeep.legacyconnector.v1_18_2.migrate.BlockItems1182.refresh();
        if (fixed > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("{} block(s) asked for their item before it was registered: item found again", fixed);
    }

    private static void postHeldProfessions(Collection<String> modIds) {
        synchronized (HELD) {
            if (!professionsHeld || !pointsPosted) return;
            professionsHeld = false;
        }
        postWhole(Registries.VILLAGER_PROFESSION, modIds);
    }

    private static void postHeldForItems(Collection<String> modIds) {
        List<ResourceKey<? extends Registry<?>>> held;
        synchronized (HELD) {
            held = inForgeOrder(HELD_FOR_ITEMS);
            HELD_FOR_ITEMS.clear();
            afterItemsPosted = true;
        }
        for (ResourceKey<? extends Registry<?>> key : held) postWhole(key, modIds);
    }

    /** The registries of {@link #AFTER_ITEMS_IN_FORGE_40} in the order Forge posted them, whatever order NeoForge fired them in. */
    static List<ResourceKey<? extends Registry<?>>> inForgeOrder(Collection<ResourceKey<? extends Registry<?>>> held) {
        return AFTER_ITEMS_IN_FORGE_40.stream().filter(held::contains).toList();
    }

    static void post(ResourceKey<? extends Registry<?>> key, Collection<String> modIds) {
        // stairs whose base block and liquid blocks whose fluid was a supplier: written once what they wait for is registered
        if (!key.equals(Registries.BLOCK)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.StairBases1201.resolvePending();
            org.kylebeep.legacyconnector.v1_20_1.migrate.LiquidBlocks1201.resolvePending();
        }
        if (typeOf(key) == null) return;
        List<ResourceKey<? extends Registry<?>>> release = null;
        synchronized (HELD) {
            if (!blocksPosted && AFTER_BLOCKS_IN_FORGE_40.contains(key)) {
                HELD.add(key);
                return;
            }
            if (!itemsPosted && AFTER_ITEMS_IN_FORGE_40.contains(key)) {
                HELD_FOR_ITEMS.add(key);
                return;
            }
            if (!pointsPosted && key.equals(Registries.VILLAGER_PROFESSION)) {
                professionsHeld = true;
                return;
            }
            if (key.equals(Registries.POINT_OF_INTEREST_TYPE)) pointsPosted = true;
        }
        // Forge 36/40 sorted the events after blocks and items by registry name: minecraft:worldgen/biome came before every other worldgen registry
        // (carvers, features, structure features, tree decorators...), whose handlers may read the mod's biomes (a structure's biome set)
        if (key.location().getPath().startsWith("worldgen/") && !key.equals(Registries.BIOME)) postBiomesOnce(modIds);
        if (paintingsDueBefore(key, itemsPosted)) postPaintingsOnce(modIds);
        // the layer's registries for Forge 36/37 worldgen registries 1.21.1 lacks: their legacy event at their Forge name's place
        for (ResourceKey<? extends Registry<?>> early : dueBefore(key)) postWhole(early, modIds);
        if (FORGE_NAMES.containsKey(key)) {
            synchronized (HELD) {
                // NeoForge's own event of it: posted already at its Forge place, or now
                if (!FORGE_PLACE_POSTED.add(key)) return;
            }
        }
        postLegacy(key, modIds);
        if (key.equals(Registries.ITEM)) {
            synchronized (HELD) {
                itemsPosted = true;
            }
        }
        synchronized (HELD) {
            if (key.equals(Registries.BLOCK) && !blocksPosted) {
                blocksPosted = true;
                release = new ArrayList<>(HELD);
                HELD.clear();
            }
        }
        if (release == null) return;
        release.sort(Comparator.comparingInt(AFTER_BLOCKS_IN_FORGE_40::indexOf));
        for (ResourceKey<? extends Registry<?>> held : release) postLegacy(held, modIds);
    }

    /**
     * The layer's registries for Forge 36/37 world generation registries that 1.21.1 has no registry for, with the name Forge gave them. Forge posted
     * the events after blocks and items by registry name, so {@code minecraft:worldgen/decorator} came before {@code minecraft:worldgen/feature}: a
     * mod's feature handler configured its features with its decorators ({@code @ObjectHolder} fields of its decorators, filled after their event).
     * NeoForge fires the layer's registries after every vanilla one, so the handler read null (an ore mod's placement: NPE in {@code configured}, the
     * mod's whole feature event lost). Their legacy event goes out whole (every phase, then the holders) before the first legacy event whose name
     * sorts after it; NeoForge's own event of the registry posts nothing then.
     */
    static final Map<ResourceKey<? extends Registry<?>>, String> FORGE_NAMES = Map.of(
            ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "decorator_1171")),
            "minecraft:worldgen/decorator",
            ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "block_placer_type_1171")),
            "minecraft:worldgen/block_placer_type");

    static final java.util.Set<ResourceKey<? extends Registry<?>>> FORGE_PLACE_POSTED = new java.util.HashSet<>();

    /** The registries of {@link #FORGE_NAMES} not posted yet whose Forge name sorts before {@code key}'s, in Forge's order; they count as posted now. */
    static List<ResourceKey<? extends Registry<?>>> dueBefore(ResourceKey<? extends Registry<?>> key) {
        if (FORGE_NAMES.containsKey(key)) return List.of();
        String name = key.location().toString();
        List<ResourceKey<? extends Registry<?>>> due = new ArrayList<>();
        synchronized (HELD) {
            for (Map.Entry<ResourceKey<? extends Registry<?>>, String> e : FORGE_NAMES.entrySet()) {
                if (name.compareTo(e.getValue()) > 0 && FORGE_PLACE_POSTED.add(e.getKey())) due.add(e.getKey());
            }
        }
        due.sort(Comparator.comparing(FORGE_NAMES::get));
        return due;
    }

    /** A legacy event out of NeoForge's order, whole: every phase, the after-dispatch hooks and the {@code @ObjectHolder} fill Forge did after it. */
    private static void postWhole(ResourceKey<? extends Registry<?>> key, Collection<String> modIds) {
        postLegacy(key, modIds, EARLY_PHASES);
        postLegacy(key, modIds, LATE_PHASES);
        afterDispatch(key);
        org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.inject();
        org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registered(forgeName(key));
    }

    /** The name Forge gave the registry ({@link #FORGE_NAMES}), else the registry's own. */
    private static net.minecraft.resources.ResourceLocation forgeName(ResourceKey<? extends Registry<?>> key) {
        String name = FORGE_NAMES.get(key);
        return name == null ? key.location() : net.minecraft.resources.ResourceLocation.parse(name);
    }

    private static volatile List<String> installedModIds;
    private static boolean worldTypesPosted;

    /**
     * After NeoForge's last registry event (registries still open): the {@code RegistryEvent.Register<ForgeWorldPreset>} Forge 40 posted last, which
     * libraries take as "every registry had its event". The registry behind it is the layer's own and empty; world types registered there are reported.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void afterRegisterEvents() {
        List<String> modIds = installedModIds;
        if (modIds == null) return;
        synchronized (HELD) {
            if (worldTypesPosted) return;
            worldTypesPosted = true;
        }
        postHeldForItems(modIds);
        postHeldProfessions(modIds);
        // no LOW phase of a registry event follows: the late part of what is still pending goes out now
        postLate(modIds);
        org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152.registerStructures();
        postBiomesOnce(modIds);
        postPaintingsOnce(modIds);
        ResourceKey key = WORLD_TYPES;
        net.minecraft.core.MappedRegistry<Object> own = new net.minecraft.core.MappedRegistry<>(key, com.mojang.serialization.Lifecycle.stable());
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(own);
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(key.location(), org.kylebeep.legacyconnector.v1_18_2.world.ForgeWorldPreset1182.class, registry),
                "RegistryEvent.Register<ForgeWorldPreset>");
        if (own.size() == 0) return;
        // each type becomes a data world preset in #minecraft:normal, its generator built by the type's factory per world seed
        java.util.Map<net.minecraft.resources.ResourceLocation, org.kylebeep.legacyconnector.v1_18_2.world.ForgeWorldPreset1182> types =
                new java.util.LinkedHashMap<>();
        for (Object id : own.keySet()) {
            if (own.get((net.minecraft.resources.ResourceLocation) id) instanceof org.kylebeep.legacyconnector.v1_18_2.world.ForgeWorldPreset1182 p) {
                types.put((net.minecraft.resources.ResourceLocation) id, p);
            }
        }
        org.kylebeep.legacyconnector.v1_18_2.world.WorldPresets1182.offer(types);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").info("1.18.2 world types offered as world presets: {}", types.keySet());
    }

    /** Whether the painting event's place in Forge's order (after the items, by its name then, {@code minecraft:motive}) comes before {@code key}'s. */
    static boolean paintingsDueBefore(ResourceKey<? extends Registry<?>> key, boolean afterItems) {
        return afterItems && !key.equals(Registries.ITEM) && key.location().toString().compareTo("minecraft:motive") > 0;
    }

    private static boolean paintingsPosted;

    /**
     * Forge 28 to 40's {@code RegistryEvent.Register<Motive>} (before 1.17 {@code PaintingType}), once: paintings are data in 1.21.1, so NeoForge posts no
     * event for them. What a handler registers becomes a data file ({@code BuiltinRegistries1192.registerData}).
     */
    private static void postPaintingsOnce(Collection<String> modIds) {
        synchronized (HELD) {
            if (paintingsPosted) return;
            paintingsPosted = true;
        }
        postWhole(Registries.PAINTING_VARIANT, modIds);
        int added = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recorded(Registries.PAINTING_VARIANT).size();
        if (added > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").info("Paintings registered at their registry event: {} (written as data)", added);
    }

    private static boolean biomesPosted;

    /**
     * The legacy biome event, once: before the first other worldgen registry event (Forge 36/40's order by name), or after the last register event
     * when no legacy worldgen registry has one.
     */
    private static void postBiomesOnce(Collection<String> modIds) {
        synchronized (HELD) {
            if (biomesPosted) return;
            biomesPosted = true;
        }
        // Forge 36's surface builders (no 1.21.1 registry): before the biomes that name them
        org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165.post(modIds);
        org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.inject();
        postBiomes(modIds);
        org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.afterBiomes();
    }

    /** Forge 40's {@code RegistryEvent.Register<Biome>}: the biomes become data pack files through the 1.19.2 built-in registry stand-in. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void postBiomes(Collection<String> modIds) {
        Registry standIn = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("BIOME");
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(standIn);
        int before = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registeredIds(Registries.BIOME).size();
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(Registries.BIOME.location(), net.minecraft.world.level.biome.Biome.class, registry),
                "RegistryEvent.Register<Biome>");
        int added = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registeredIds(Registries.BIOME).size() - before;
        if (added > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").info("1.18.2 biomes registered at their registry event: {} (written as data)", added);
    }

    private static final java.util.Set<String> UNTYPED_NOTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A 1.18.2 mod asked for the entry class of a registry the layer has no 1.18.2 event for ({@code getRegistrySuperType()}): what it keys by that
     * class (a library filing entries per registry, Cyclops Core) may never be registered, so it goes into the losses report, once per mod and registry.
     */
    public static void untyped(ResourceKey<?> key) {
        String mod;
        try {
            mod = net.neoforged.fml.ModLoadingContext.get().getActiveNamespace();
        } catch (RuntimeException | LinkageError e) {
            mod = "?";
        }
        if (mod == null || "minecraft".equals(mod) || !UNTYPED_NOTED.add(mod + " " + key.location())) return;
        String registry = key.location().toString();
        org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL, mod,
                "untyped registry " + registry, "registry " + registry + " has no 1.18.2 registry event in the layer: entries the mod files for it"
                        + " by its entry class (getRegistrySuperType answered Object) may never be registered");
    }

    /**
     * Forge 36 to 40's {@code DeferredRegister} registered its entries from a NORMAL listener of the same {@code RegistryEvent.Register}: a mod's LOW or
     * LOWEST handler of it read its deferred entries ({@code RegistryObject.get()}: a machine mod registering its screens in the menu event). Here the
     * deferred registers are NeoForge's, on each mod's bus, after the layer's listener: the legacy event goes out in two parts, the HIGHEST to NORMAL
     * handlers now and the LOW and LOWEST ones from the layer's LOW listener ({@link #postLate}), which NeoForge's phase-by-phase dispatch runs after
     * every mod's NORMAL listeners.
     */
    private static final net.neoforged.bus.api.EventPriority[] EARLY_PHASES = {
            net.neoforged.bus.api.EventPriority.HIGHEST, net.neoforged.bus.api.EventPriority.HIGH, net.neoforged.bus.api.EventPriority.NORMAL};
    private static final net.neoforged.bus.api.EventPriority[] LATE_PHASES = {net.neoforged.bus.api.EventPriority.LOW, net.neoforged.bus.api.EventPriority.LOWEST};
    private static final List<ResourceKey<? extends Registry<?>>> PENDING_LATE = new ArrayList<>();

    private static void postLegacy(ResourceKey<? extends Registry<?>> key, Collection<String> modIds) {
        postLegacy(key, modIds, EARLY_PHASES);
        synchronized (PENDING_LATE) {
            PENDING_LATE.add(key);
        }
    }

    /** The LOW and LOWEST part of the legacy events posted since the last call (and the hooks that run once every mod has had the whole event). */
    static void postLate(Collection<String> modIds) {
        postLate(modIds, null);
    }

    /** {@code running}: the registry whose {@code RegisterEvent} is being posted (its handlers run once that is over), or null. */
    static void postLate(Collection<String> modIds, ResourceKey<? extends Registry<?>> running) {
        List<ResourceKey<? extends Registry<?>>> late;
        synchronized (PENDING_LATE) {
            if (PENDING_LATE.isEmpty()) return;
            late = new ArrayList<>(PENDING_LATE);
            PENDING_LATE.clear();
        }
        for (ResourceKey<? extends Registry<?>> key : late) {
            postLegacy(key, modIds, LATE_PHASES);
            afterDispatch(key);
        }
        // Forge filled @ObjectHolder fields after each registry's event. A late part posted after the last RegisterEvent (a mod's own registry,
        // Common Capabilities' ingredient components) had no fill until load complete, after the mod's common setup read the field (null)
        org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.inject();
        for (ResourceKey<? extends Registry<?>> key : late) if (!key.equals(running)) org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registered(forgeName(key));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void postLegacy(ResourceKey<? extends Registry<?>> key, Collection<String> modIds, net.neoforged.bus.api.EventPriority[] phases) {
        Class<?> type = typeOf(key);
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(key);
        IN_LEGACY_EVENT.add(key.location());
        try {
            Buses1182.postEach(modIds, () -> new RegistryEvent.Register(key.location(), type, registry), "RegistryEvent.Register<" + type.getSimpleName() + ">", phases);
        } finally {
            IN_LEGACY_EVENT.remove(key.location());
        }
    }

    private static final java.util.Set<net.minecraft.resources.ResourceLocation> IN_LEGACY_EVENT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether the layer is posting the legacy {@code RegistryEvent.Register} of {@code registry} now (its deferred entries are made when read). */
    public static boolean inLegacyEvent(net.minecraft.resources.ResourceLocation registry) {
        return !IN_LEGACY_EVENT.isEmpty() && IN_LEGACY_EVENT.contains(registry);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void afterDispatch(ResourceKey<? extends Registry<?>> key) {
        Class<?> type = typeOf(key);
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(key);
        if (MOD_REGISTRIES.contains(key)) {
            // a registry a mod made fills only through its own event handler: an empty one after the event is the first thing a report needs
            Registry<?> built = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get((ResourceKey) key);
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").info("Legacy mod registry {} ({}): {} entries after its RegistryEvent.Register",
                    key.location(), type.getSimpleName(), built == null ? "no registry" : built.size());
        }
        if (!AFTER_DISPATCH.isEmpty()) {
            RegistryEvent.Register done = new RegistryEvent.Register(key.location(), type, registry);
            for (java.util.function.Consumer<Object> c : AFTER_DISPATCH) {
                try {
                    c.accept(done);
                } catch (RuntimeException | LinkageError ex) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").warn("After-dispatch hook failed for {}", key.location(), ex);
                }
            }
        }
    }

    private static final List<java.util.function.Consumer<Object>> AFTER_DISPATCH = new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * Runs {@code hook} with each 1.18.2 {@code RegistryEvent.Register} once every mod has had it: the point after Forge 40's
     * {@code GameData.postRegistryEventDispatch}, which libraries hooked with a mixin of their own (dropped here: NeoForge has no such method).
     * For compat classes only.
     */
    public static void afterDispatch(java.util.function.Consumer<Object> hook) {
        AFTER_DISPATCH.add(hook);
    }

    /**
     * A 1.18.2-or-older mod's {@code instanceof IForgeRegistryEntry} (Forge 41 removed the interface): whether {@code value} is an entry of a registry.
     * Blocks and items always are (Forge 40's classes implemented it). So is any instance of a class of a registry 1.18.2 had a Forge registry for, or of
     * a class that extended {@code ForgeRegistryEntry}, registered yet or not: Forge 40's {@code ForgeRegistryEntry} was their superclass, so a library
     * that filters its pending entries with the check before it registers them (an entity type or block entity type built and held until the event)
     * still registers them. Any other value is one when a built-in registry holds it.
     */
    public static boolean isRegistryEntry(Object value) {
        if (value == null) return false;
        if (value instanceof net.minecraft.world.level.block.Block || value instanceof net.minecraft.world.item.Item) return true;
        if (isEntryClass(value.getClass())) return true;
        if (value instanceof CharSequence || value instanceof Number || value instanceof net.minecraft.world.item.ItemStack
                || value instanceof net.minecraft.world.item.crafting.Ingredient || value.getClass().isArray()) return false;
        for (net.minecraft.core.Registry<?> registry : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
            if (contains(registry, value)) return true;
        }
        return false;
    }

    /**
     * Whether instances of a class were Forge 40 registry entries by class alone: a subtype of a 1.18.2 Forge registry's entry type (Forge 40's
     * {@code RecipeSerializer} interface extended {@code IForgeRegistryEntry} too; never Object), or a class the loader recorded as extending
     * {@code ForgeRegistryEntry}.
     */
    public static boolean isEntryClass(Class<?> type) {
        return ENTRY_CLASS.get(type);
    }

    private static final ClassValue<Boolean> ENTRY_CLASS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> entry : TYPES.values()) {
                if (entry != Object.class && entry.isAssignableFrom(type)) return true;
            }
            return org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.registryTypeOfRecorded(type);
        }
    };

    @SuppressWarnings("unchecked")
    private static <T> boolean contains(net.minecraft.core.Registry<T> registry, Object value) {
        try {
            return registry.getResourceKey((T) value).isPresent();
        } catch (ClassCastException e) {
            return false;
        }
    }
}
