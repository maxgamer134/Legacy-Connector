package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182;

/**
 * Forward stage A1 (1.16.5 to 1.17.1), chunk generators: 1.16's {@code ChunkGenerator} answered height questions for a world 256 blocks high starting at
 * y 0 and needed nothing else; 1.17 added the {@link LevelHeightAccessor} and 1.19 the {@link RandomState} to every such call. A 1.16 call gets the
 * height of the level the generator belongs to (else the generator's own noise settings, else the overworld's) and the random state the 1.18.2 calls
 * get ({@link Generators1182#randomState}). Also the 1.16 constructors of generators, dimensions and world settings.
 */
public final class Generators1165 {
    private Generators1165() {}

    /** The height range of the world {@code generator} makes. */
    public static LevelHeightAccessor heightOf(ChunkGenerator generator) {
        ServerLevel level = Generators1182.levelOf(generator);
        if (level != null) return level;
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            NoiseSettings s = noise.generatorSettings().value().noiseSettings();
            return LevelHeightAccessor.create(s.minY(), s.height());
        }
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.overworld() != null) return server.overworld();
        return LevelHeightAccessor.create(-64, 384);
    }

    /** 1.16 {@code generator.getBaseHeight(x, z, type)}. */
    public static int getBaseHeight(ChunkGenerator generator, int x, int z, Heightmap.Types type) {
        return generator.getBaseHeight(x, z, type, heightOf(generator), Generators1182.randomState(generator));
    }

    /** 1.16 {@code generator.getFirstFreeHeight(x, z, type)}. */
    public static int getFirstFreeHeight(ChunkGenerator generator, int x, int z, Heightmap.Types type) {
        return generator.getFirstFreeHeight(x, z, type, heightOf(generator), Generators1182.randomState(generator));
    }

    /** 1.16 {@code generator.getFirstOccupiedHeight(x, z, type)}. */
    public static int getFirstOccupiedHeight(ChunkGenerator generator, int x, int z, Heightmap.Types type) {
        return generator.getFirstOccupiedHeight(x, z, type, heightOf(generator), Generators1182.randomState(generator));
    }

    /** 1.16 {@code generator.getSpawnHeight()}. */
    public static int getSpawnHeight(ChunkGenerator generator) {
        return generator.getSpawnHeight(heightOf(generator));
    }

    /**
     * 1.16 {@code generator.getBaseColumn(x, z)}: the column the generator would make there, as the block getter 1.16 answered (1.17's column is a
     * {@code BlockColumn} that is not a block getter).
     */
    public static BlockGetter getBaseColumn(ChunkGenerator generator, int x, int z) {
        LevelHeightAccessor height = heightOf(generator);
        NoiseColumn column = generator.getBaseColumn(x, z, height, Generators1182.randomState(generator));
        return new ColumnGetter(column, height.getMinBuildHeight(), height.getHeight());
    }

    /** 1.16 {@code generator.getMobsAt(biome, structures, category, pos)} (a list; a weighted list since 1.18). */
    public static List<MobSpawnSettings.SpawnerData> getMobsAt(ChunkGenerator generator, Biome biome, StructureManager structures, MobCategory category,
            BlockPos pos) {
        return generator.getMobsAt(Biomes1165.holder(biome), structures, category, pos).unwrap();
    }

    /** 1.16 {@code new NoiseColumn(states)}: the column started at y 0. */
    public static int zero() {
        return 0;
    }

    /** 1.16's {@code super(biomeSource, runtimeBiomeSource, structureSettings, strongholdSeed)}: 1.21.1 takes the biome source only. */
    public static java.util.function.Function<Holder<Biome>, BiomeGenerationSettings> generationSettings() {
        return holder -> holder.value().getGenerationSettings();
    }

    /** The noise settings a 1.16 generator was given as a supplier, as the holder 1.18 takes (the registered holder when the settings are registered). */
    public static Holder<NoiseGeneratorSettings> noiseSettings(Supplier<NoiseGeneratorSettings> settings) {
        if (settings instanceof RegistrySuppliers1165.HolderSupplier<NoiseGeneratorSettings> h) return h.holder();
        NoiseGeneratorSettings value = settings == null ? null : settings.get();
        if (value == null) return defaultNoise();
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            Registry<NoiseGeneratorSettings> registry = server.registryAccess().registryOrThrow(Registries.NOISE_SETTINGS);
            var key = registry.getResourceKey(value);
            if (key.isPresent()) return registry.getHolderOrThrow(key.get());
        }
        return Holder.direct(NoiseSettings1165.rebind(value, worldRegistries()));
    }

    /**
     * The world generation registries of the running server, else of the world being loaded: its dimensions decode (and mods' generators are built)
     * before the server exists. Null when neither is known.
     */
    static net.minecraft.core.HolderLookup.Provider worldRegistries() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        return loadingRegistries;
    }

    private static volatile net.minecraft.core.RegistryAccess loadingRegistries;

    /** A registry load's base registries ({@code RegistryDataLoader.load}): kept when they hold the world's noise settings (the dimensions' pass). */
    public static void registriesLoading(net.minecraft.core.RegistryAccess base) {
        if (base != null && base.registry(Registries.NOISE_SETTINGS).isPresent()) loadingRegistries = base;
    }

    private static Holder<NoiseGeneratorSettings> defaultNoise() {
        net.minecraft.core.HolderLookup.Provider world = worldRegistries();
        if (world != null) {
            var own = world.lookup(Registries.NOISE_SETTINGS).flatMap(l -> l.get(NoiseGeneratorSettings.OVERWORLD));
            if (own.isPresent()) return own.get();
        }
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
    }

    /** The dimension type a 1.16 {@code LevelStem} was given as a supplier, as a holder. */
    public static Holder<DimensionType> dimensionType(Supplier<DimensionType> type) {
        if (type instanceof RegistrySuppliers1165.HolderSupplier<DimensionType> h) return h.holder();
        return DimensionTypes1165.holder(null, type.get());
    }

    /**
     * 1.16 {@code new WorldGenSettings(seed, generateFeatures, bonusChest, dimensions)}. The settings kept the registry they were given and answered it
     * from {@code dimensions()}, so what a mod changed in it afterwards counted: the map 1.21.1 holds is a view of that registry.
     */
    public static WorldGenSettings worldGenSettings(long seed, boolean generateFeatures, boolean bonusChest, net.minecraft.core.MappedRegistry<LevelStem> dimensions) {
        return new WorldGenSettings(new WorldOptions(seed, generateFeatures, bonusChest), new WorldDimensions(new Stems(dimensions)));
    }

    /** The dimensions of settings a mod built: a view of the mod's registry. */
    private static final class Stems extends java.util.AbstractMap<ResourceKey<LevelStem>, LevelStem> {
        private final net.minecraft.core.MappedRegistry<LevelStem> registry;

        Stems(net.minecraft.core.MappedRegistry<LevelStem> registry) {
            this.registry = registry;
        }

        @Override
        @SuppressWarnings("unchecked")
        public LevelStem get(Object key) {
            return key instanceof ResourceKey<?> k ? registry.get((ResourceKey<LevelStem>) k) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public java.util.Set<Map.Entry<ResourceKey<LevelStem>, LevelStem>> entrySet() {
            return registry.entrySet();
        }
    }

    /** 1.16 {@code WorldGenSettings.withOverworld(dimensionTypes, dimensions, generator)}: the dimensions with the overworld's generator replaced. */
    public static net.minecraft.core.MappedRegistry<LevelStem> withOverworld(Registry<DimensionType> types, net.minecraft.core.MappedRegistry<LevelStem> dimensions,
            ChunkGenerator generator) {
        // the default dimensions are the nether and the end: 1.21.1's WorldDimensions refuses a set without an overworld, so the map goes in as it is
        Map<ResourceKey<LevelStem>, LevelStem> held = new java.util.LinkedHashMap<>();
        for (var e : dimensions.entrySet()) held.put(e.getKey(), e.getValue());
        Map<ResourceKey<LevelStem>, LevelStem> map = WorldDimensions.withOverworld(types, held, generator);
        net.minecraft.core.MappedRegistry<LevelStem> out = new net.minecraft.core.MappedRegistry<>(Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        map.forEach((k, v) -> out.register(k, v, net.minecraft.core.RegistrationInfo.BUILT_IN));
        return out;
    }

    /**
     * 1.16 {@code settings.dimensions()} (a registry; a map of stems since 1.19.3): the registry itself for settings a mod built, else a copy (the
     * game's own settings cannot be changed in place).
     */
    public static net.minecraft.core.MappedRegistry<LevelStem> dimensions(WorldGenSettings settings) {
        if (settings.dimensions().dimensions() instanceof Stems stems) return stems.registry;
        net.minecraft.core.MappedRegistry<LevelStem> out = new net.minecraft.core.MappedRegistry<>(Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        settings.dimensions().dimensions().forEach((k, v) -> out.register(k, v, net.minecraft.core.RegistrationInfo.BUILT_IN));
        return out;
    }

    /** A generated column read as 1.16's block getter: states by height, no block entities. */
    static final class ColumnGetter implements BlockGetter {
        private final NoiseColumn column;
        private final int minY;
        private final int height;

        NoiseColumn column() {
            return column;
        }

        ColumnGetter(NoiseColumn column, int minY, int height) {
            this.column = column;
            this.minY = minY;
            this.height = height;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            int y = pos.getY();
            if (y < minY || y >= minY + height) return Blocks.AIR.defaultBlockState();
            return column.getBlock(y);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public int getMinBuildHeight() {
            return minY;
        }
    }

    /** 1.16 {@code registry.register(key, value, lifecycle)}: the value (1.21.1 answers its holder and takes registration info). */
    public static Object register(net.minecraft.core.MappedRegistry<Object> registry, ResourceKey<Object> key, Object value, com.mojang.serialization.Lifecycle lifecycle) {
        if (org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.replacedStem(registry, key, value)) return value;
        registry.register(key, legacyconnector.v1_20_1.ForgeApi1201.registryEntry(registry, value), new net.minecraft.core.RegistrationInfo(java.util.Optional.empty(), lifecycle));
        return value;
    }

    /** 1.16 {@code registries.dimensionTypes()}. */
    public static Registry<DimensionType> dimensionTypes(net.minecraft.core.RegistryAccess registries) {
        return registries.registryOrThrow(Registries.DIMENSION_TYPE);
    }

    /** 1.16 {@code Pools.register(pool)}: the pool (1.19 answers its holder). */
    public static net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool registerPool(
            net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool pool) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Pools1192.register(pool).value();
    }

    /**
     * 1.16 {@code RegistryAccess.builtin()}: the built-in data registries (the layer's stand-ins of 1.19.2's, which take registrations in code). While a
     * mod registers its dimensions ({@link ServerStartDimensions1165}), the ones that take its dimension types.
     */
    public static net.minecraft.core.RegistryAccess builtin() {
        net.minecraft.core.RegistryAccess collecting = ServerStartDimensions1165.collecting();
        if (collecting != null) return collecting;
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.access();
    }

    /** 1.16 {@code registries.registryOrThrow(key)} of a registry holder (a writable registry; every 1.21.1 registry is one). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.WritableRegistry registryOrThrow(net.minecraft.core.RegistryAccess registries, ResourceKey key) {
        return (net.minecraft.core.WritableRegistry) registries.registryOrThrow(key);
    }

    /** 1.16 {@code feature.place(level, generator, random, pos, config)} on a feature the mod does not declare (1.17: a place context). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean placeFeature(net.minecraft.world.level.levelgen.feature.Feature feature, net.minecraft.world.level.WorldGenLevel level,
            ChunkGenerator generator, java.util.Random random, BlockPos pos, net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration config) {
        return feature.place(config, level, generator, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random), pos);
    }

    /** 1.16 {@code registry.fieldOf(name)}: a registry was its own codec in 1.16 (by name); 1.21.1's {@code byNameCodec()}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.MapCodec registryFieldOf(Registry registry, String name) {
        return registry.byNameCodec().fieldOf(name);
    }

    /** 1.16 {@code registry.optionalFieldOf(name)} (a registry was its own codec; DFU 4's optional field read a bad value as absent: lenient). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.MapCodec registryOptionalFieldOf(Registry registry, String name) {
        return registry.byNameCodec().lenientOptionalFieldOf(name);
    }

    /** 1.16 {@code registry.optionalFieldOf(name, fallback)} (a registry was its own codec; a bad value reads as the fallback, as in DFU 4). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.MapCodec registryOptionalFieldOf(Registry registry, String name, Object fallback) {
        return registry.byNameCodec().lenientOptionalFieldOf(name, fallback);
    }

    /** 1.16 {@code registry.listOf()} (a registry was its own codec). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.Codec registryListOf(Registry registry) {
        return registry.byNameCodec().listOf();
    }

    /** 1.16 {@code BuiltinRegistries.register(registry, name, value)}: returns the value (1.18 returned a holder). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object builtinRegister(Registry registry, String name, Object value) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.register(registry, name, value);
        return value;
    }

    /** 1.16 {@code BuiltinRegistries.register(registry, id, value)}: returns the value. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object builtinRegister(Registry registry, net.minecraft.resources.ResourceLocation id, Object value) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.register(registry, id, value);
        return value;
    }

    /** 1.16 {@code BuiltinRegistries.registerMapping(registry, rawId, key, value)}: the raw id is not kept (1.21.1 numbers entries itself). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object builtinRegisterMapping(Registry registry, int rawId, ResourceKey key, Object value) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.register(registry, key, value);
        return value;
    }

    /** 1.17's {@code NoiseColumn.getBlockState(pos)}: only the height counts (1.18: {@code getBlock(y)}). */
    public static BlockState columnBlock(NoiseColumn column, BlockPos pos) {
        return column.getBlock(pos.getY());
    }

    static {
        // the closed world's registries
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            loadingRegistries = null;
        });
    }
}
