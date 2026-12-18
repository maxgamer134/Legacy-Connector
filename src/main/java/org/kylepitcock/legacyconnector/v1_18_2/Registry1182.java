package org.kylepitcock.legacyconnector.v1_18_2;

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
        TYPES.put(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, org.kylepitcock.legacyconnector.v1_18_2.loot.GlobalLootModifierSerializer1182.class);
        // Forge 40's world type registry: no registry in 1.21.1, only the last legacy event (afterRegisterEvents)
        // 1.18.2's structure features are structure types of 1.21.1 (ForgeRegistries.STRUCTURE_FEATURES, Structures1182)
        TYPES.put(Registries.STRUCTURE_TYPE, org.kylepitcock.legacyconnector.v1_18_2.world.structure.StructureFeature1182.class);
        // biomes: data in 1.21.1, no RegisterEvent; their legacy event goes out at the end, into the 1.19.2 built-in registry stand-in (data pack files)
        TYPES.put(Registries.BIOME, net.minecraft.world.level.biome.Biome.class);
        TYPES.put(WORLD_TYPES, org.kylepitcock.legacyconnector.v1_18_2.world.ForgeWorldPreset1182.class);
        // Forge 36's surface builder registry: no registry in 1.21.1, only its legacy event (SurfaceBuilders1165)
        TYPES.put(org.kylepitcock.legacyconnector.v1_16_5.world.SurfaceBuilders1165.KEY, org.kylepitcock.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.class);
        // Forge 36/37's decorator registry (Features1171.DECORATOR_KEY, spelled out so this class does not initialize Features1171): mods filed their
        // decorators in its legacy event, and data pack placements name them (Placements1171.ModDecorator)
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "decorator_1171")),
                org.kylepitcock.legacyconnector.v1_17_1.world.FeatureDecorator1171.class);
        // Keep this key independent of ForgeRegistries.Keys: initializing that nested class reaches
        // LegacyEnchantments.REGISTRY and creates its RegistryBuilder during this late registry
        // event, after NeoForge's NewRegistryEvent has already fired.
        TYPES.put(ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_enchantment")),
                org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantment.class);
    }

    private Registry1182() {}

    /** Hooks the event into the layer's mod bus; {@code modIds} are the hosted Forge mods (1.18.2 jars among them). */
    public static void install(IEventBus layerBus, Collection<String> modIds) {
        installedModIds = List.copyOf(modIds);
        layerBus.addListener((RegisterEvent e) -> post(e, modIds));
        // Forge 40 fluid attributes become fluid types, registered after the fluids
        layerBus.addListener(org.kylepitcock.legacyconnector.v1_18_2.fluids.Fluids1182::register);
        // BiomeLoadingEvent through a biome modifier of the layer
        org.kylepitcock.legacyconnector.v1_18_2.world.Biomes1182.install(layerBus);
        // ArgumentTypes.register: command argument types into their 1.19 registry
        org.kylepitcock.legacyconnector.v1_18_2.migrate.Arguments1182.install(layerBus);
        org.kylepitcock.legacyconnector.v1_19_2.migrate.DataRegisters1192.install(layerBus);
        // 1.19.2 command arguments that need the build context of the command registration (Commands1192)
        org.kylepitcock.legacyconnector.v1_19_2.migrate.Commands1192.install();
        // names block items without a block (a registry walk in a mod fails on them without an id)
        org.kylepitcock.legacyconnector.v1_20_1.migrate.BlockItemCheck1201.install(layerBus);
        org.kylepitcock.legacyconnector.v1_18_2.world.structure.Structures1182.install(layerBus);
        org.kylepitcock.legacyconnector.v1_18_2.compat.RegistryEntryAcceptorCompat1182.install();
    }

    /** The entry class the 1.18.2 event of {@code key} was typed with, or null (no Forge registry in 1.18.2). */
    public static Class<?> typeOf(ResourceKey<?> key) {
        return TYPES.get(key);
    }

    /**
     * A registry a legacy mod made with {@code RegistryBuilder.setType(type)} (Forge 36-40): its {@code RegistryEvent.Register<type>} is posted during
     * NeoForge's {@code RegisterEvent} of it like a built-in one's, so the mod's own handler fills it. A key already typed keeps its type.
     */
    public static void modRegistry(ResourceKey<?> key, Class<?> type) {
        if (key != null && type != null) TYPES.putIfAbsent(key, type);
    }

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
     * Registries NeoForge fires before blocks whose 1.18.2 event comes after the block event, in Forge 40's order (blocks, items, then the rest by name;
     * the held ones are released right after the block event, before items, which build buckets of the fluids). 1.18.2 code cannot rely on these
     * entries at block construction, since Forge 40 had none then, and libraries take the block event as the first one (Cyclops Core refuses entries
     * after "its registration event"). A liquid block built on a fluid supplier gets its fluid once that answers ({@code LiquidBlocks1201}).
     * Only the legacy event moves: deferred registers and native mods keep NeoForge's order, and the registries stay open until every event has been posted.
     */
    static final List<ResourceKey<? extends Registry<?>>> AFTER_BLOCKS_IN_FORGE_40 =
            List.of(Registries.ATTRIBUTE, Registries.FLUID, Registries.MOB_EFFECT, Registries.SOUND_EVENT);

    private static final List<ResourceKey<? extends Registry<?>>> HELD = new ArrayList<>();
    private static boolean blocksPosted;

    /**
     * Registries NeoForge fires between blocks and items whose 1.16.5/1.18.2 event came after the item event (Forge 36 and 40: blocks, items, then
     * the rest). A mod's entity type handler that reads one of its items ({@code RegistryObject.get()} of a deferred register: an entity's drop or
     * a projectile's item) found it registered on Forge and an unbound value here. The legacy event goes out with the first register event after
     * the item event, when every mod bus has had its items; deferred registers and native mods keep NeoForge's order.
     */
    static final List<ResourceKey<? extends Registry<?>>> AFTER_ITEMS_IN_FORGE_40 = List.of(Registries.ENTITY_TYPE);

    private static final List<ResourceKey<? extends Registry<?>>> HELD_FOR_ITEMS = new ArrayList<>();
    private static boolean itemsPosted;

    private static void post(RegisterEvent e, Collection<String> modIds) {
        // stairs whose base block and liquid blocks whose fluid was a supplier: written once what they wait for is registered
        if (!e.getRegistryKey().equals(Registries.BLOCK)) {
            org.kylepitcock.legacyconnector.v1_20_1.migrate.StairBases1201.resolvePending();
            org.kylepitcock.legacyconnector.v1_20_1.migrate.LiquidBlocks1201.resolvePending();
        }
        ResourceKey<? extends Registry<?>> key = e.getRegistryKey();
        if (typeOf(key) == null) return;
        List<ResourceKey<? extends Registry<?>>> release = null;
        List<ResourceKey<? extends Registry<?>>> releaseAfterItems = null;
        synchronized (HELD) {
            if (!blocksPosted && AFTER_BLOCKS_IN_FORGE_40.contains(key)) {
                HELD.add(key);
                return;
            }
            if (!itemsPosted && AFTER_ITEMS_IN_FORGE_40.contains(key)) {
                HELD_FOR_ITEMS.add(key);
                return;
            }
            if (itemsPosted && !key.equals(Registries.ITEM) && !HELD_FOR_ITEMS.isEmpty()) {
                releaseAfterItems = new ArrayList<>(HELD_FOR_ITEMS);
                HELD_FOR_ITEMS.clear();
            }
        }
        // the next event after the item event: every mod bus (deferred registers included) has had its items
        if (releaseAfterItems != null) for (ResourceKey<? extends Registry<?>> held : releaseAfterItems) postLegacy(held, modIds);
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
        List<ResourceKey<? extends Registry<?>>> stillHeld;
        synchronized (HELD) {
            stillHeld = new ArrayList<>(HELD_FOR_ITEMS);
            HELD_FOR_ITEMS.clear();
        }
        for (ResourceKey<? extends Registry<?>> held : stillHeld) postLegacy(held, modIds);
        // Forge 36's surface builders (no 1.21.1 registry): before the biomes that name them
        org.kylepitcock.legacyconnector.v1_16_5.world.SurfaceBuilders1165.post(modIds);
        postBiomes(modIds);
        ResourceKey key = WORLD_TYPES;
        net.minecraft.core.MappedRegistry<Object> own = new net.minecraft.core.MappedRegistry<>(key, com.mojang.serialization.Lifecycle.stable());
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(own);
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(key.location(), org.kylepitcock.legacyconnector.v1_18_2.world.ForgeWorldPreset1182.class, registry),
                "RegistryEvent.Register<ForgeWorldPreset>");
        if (own.size() == 0) return;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2")
                .warn("1.18.2 world types registered: {}; world presets are data pack entries in 1.21.1, these are not offered", own.keySet());
        // the losses report, per mod
        for (Object id : own.keySet()) {
            net.minecraft.resources.ResourceLocation rl = (net.minecraft.resources.ResourceLocation) id;
            org.kylepitcock.legacyconnector.core.degraded.Degraded.note(org.kylepitcock.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL,
                    rl.getNamespace(), "world_type " + rl,
                    "world type " + rl + " (Forge 40 world type registry): world presets are data pack entries in 1.21.1, it is not offered in world creation");
        }
    }

    /** Forge 40's {@code RegistryEvent.Register<Biome>}: the biomes become data pack files through the 1.19.2 built-in registry stand-in. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void postBiomes(Collection<String> modIds) {
        Registry standIn = org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("BIOME");
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(standIn);
        int before = standIn.size();
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(Registries.BIOME.location(), net.minecraft.world.level.biome.Biome.class, registry),
                "RegistryEvent.Register<Biome>");
        int added = standIn.size() - before;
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
        org.kylepitcock.legacyconnector.core.degraded.Degraded.note(org.kylepitcock.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL, mod,
                "untyped registry " + registry, "registry " + registry + " has no 1.18.2 registry event in the layer: entries the mod files for it"
                        + " by its entry class (getRegistrySuperType answered Object) may never be registered");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void postLegacy(ResourceKey<? extends Registry<?>> key, Collection<String> modIds) {
        Class<?> type = typeOf(key);
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(key);
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(key.location(), type, registry), "RegistryEvent.Register<" + type.getSimpleName() + ">");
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
     * Blocks and items always are (Forge 40's classes implemented it); any other value is one when a built-in registry holds it.
     */
    public static boolean isRegistryEntry(Object value) {
        if (value == null) return false;
        if (value instanceof net.minecraft.world.level.block.Block || value instanceof net.minecraft.world.item.Item) return true;
        if (value instanceof CharSequence || value instanceof Number || value instanceof net.minecraft.world.item.ItemStack
                || value instanceof net.minecraft.world.item.crafting.Ingredient || value.getClass().isArray()) return false;
        for (net.minecraft.core.Registry<?> registry : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
            if (contains(registry, value)) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static <T> boolean contains(net.minecraft.core.Registry<T> registry, Object value) {
        try {
            return registry.getResourceKey((T) value).isPresent();
        } catch (ClassCastException e) {
            return false;
        }
    }
}
