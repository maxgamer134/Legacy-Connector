package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Pair;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BiomeDefaultFeatures;
import net.minecraft.data.worldgen.Carvers;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/**
 * Forward stage A1 (1.16.5), biomes: the 1.16 members of {@code Biome}, {@code BiomeSource}, {@code BiomeManager}, {@code MobSpawnSettings},
 * {@code VanillaBiomes} and {@code BiomeDefaultFeatures} that 1.18's climate model and data-driven biomes removed or reshaped, as a mod's chunk
 * generator, biome source or biome code calls them. Each answers what 1.16 answered where 1.21.1 still knows it (the biome's own surface builder, the
 * world's climate sampler, the 1.21.1 placed feature that 1.16's feature became), and keeps what 1.21.1 no longer stores beside the object
 * (depth, scale, category, player spawn friendliness, a biome source's seed).
 */
public final class BiomeMembers1165 {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("net.minecraft.world.level.biome.Biome");
    /** 1.16 {@code MobSpawnSettings.Builder.setPlayerCanSpawn()} builders, and the settings they built. */
    private static final Set<Object> PLAYER_SPAWN_BUILDERS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<Object> PLAYER_SPAWN_FRIENDLY = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** The seed a 1.16 biome source was made with (a source has none since 1.18: the world's random state does). */
    private static final Map<BiomeSource, Long> SEEDS = Collections.synchronizedMap(new WeakHashMap<>());

    private BiomeMembers1165() {}

    private static MinecraftServer server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    // ---- Biome ----

    /**
     * 1.16 {@code biome.buildSurfaceAt(random, chunk, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed)}: the biome's surface builder
     * lays the column, seeded first, as 1.16 did. The builder is the one the biome was built with in code
     * ({@code BiomeGenerationSettings.Builder.surfaceBuilder}), else 1.16 vanilla's for a vanilla biome, else grass.
     */
    public static void buildSurfaceAt(Biome biome, Random random, ChunkAccess chunk, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed) {
        buildSurfaceAt(biome, random, chunk, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, 0, seed);
    }

    /** 1.17's {@code biome.buildSurfaceAt}, with the lowest surface level before the seed. */
    public static void buildSurfaceAt(Biome biome, Random random, ChunkAccess chunk, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, int minSurfaceLevel, long seed) {
        ConfiguredSurfaceBuilder1165 surface = BiomeTerrain1165.surfaceOf(biome);
        surface.initNoise(seed);
        surface.apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, minSurfaceLevel, seed);
    }

    /**
     * 1.16 {@code new Biome(climate, category, depth, scale, effects, generation, spawns)} (Forge opened it; mods copy biomes with it): the biome built
     * from the same parts, with its 1.16 terrain values and category remembered.
     */
    public static Biome newBiome(Biome.ClimateSettings climate, BiomeCategory1182 category, float depth, float scale, BiomeSpecialEffects effects,
            BiomeGenerationSettings generation, MobSpawnSettings spawns) {
        Biome.BiomeBuilder builder = new Biome.BiomeBuilder().hasPrecipitation(climate.hasPrecipitation()).temperature(climate.temperature())
                .temperatureAdjustment(climate.temperatureModifier()).downfall(climate.downfall()).specialEffects(effects).mobSpawnSettings(spawns)
                .generationSettings(generation);
        BiomeTerrain1165.depth(builder, depth);
        BiomeTerrain1165.scale(builder, scale);
        Biome biome = BiomeTerrain1165.build(builder);
        setBiomeCategory(biome, category);
        return biome;
    }

    /**
     * 1.16 {@code new BiomeGenerationSettings(surface, carvers, features, structureStarts)}: the carvers and feature steps as the settings take them
     * (what {@code getCarvers}/{@code features()} handed out), the surface remembered. Structure starts are not part of a biome since 1.18 (a
     * structure names its biomes by tag), so the list is not kept.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BiomeGenerationSettings newGenerationSettings(Supplier<?> surface, Map<?, ?> carvers, List<?> features, List<?> structureStarts) {
        Map<GenerationStep.Carving, net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver<?>>> carverSets =
                new java.util.EnumMap<>(GenerationStep.Carving.class);
        if (carvers != null) {
            carvers.forEach((step, set) -> {
                if (step instanceof GenerationStep.Carving carving && set instanceof net.minecraft.core.HolderSet holders) carverSets.put(carving, holders);
            });
        }
        List<net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.placement.PlacedFeature>> steps = new java.util.ArrayList<>();
        if (features != null) {
            for (Object step : features) steps.add(step instanceof net.minecraft.core.HolderSet holders ? holders : net.minecraft.core.HolderSet.direct());
        }
        BiomeGenerationSettings settings = new BiomeGenerationSettings(carverSets, steps);
        BiomeTerrain1165.settingsSurface(settings, surface);
        return settings;
    }

    /** 1.16 {@code biome.depth} (a field Forge opened). */
    public static float depth(Biome biome) {
        float[] own = BiomeTerrain1165.builtTerrain(biome);
        return own != null && !Float.isNaN(own[0]) ? own[0] : Biomes1165.getDepth(biome);
    }

    /** 1.16 {@code biome.depth = depth}: the terrain height the layer's 1.16 terrain reads for the biome. */
    public static void setDepth(Biome biome, float depth) {
        BiomeTerrain1165.setTerrain(biome, depth, Float.NaN);
    }

    /** 1.16 {@code biome.scale}. */
    public static float scale(Biome biome) {
        float[] own = BiomeTerrain1165.builtTerrain(biome);
        return own != null && !Float.isNaN(own[1]) ? own[1] : Biomes1165.getScale(biome);
    }

    /** 1.16 {@code biome.scale = scale}. */
    public static void setScale(Biome biome, float scale) {
        BiomeTerrain1165.setTerrain(biome, Float.NaN, scale);
    }

    /** 1.16 {@code biome.biomeCategory}, the same as {@code biome.getBiomeCategory()}. */
    public static BiomeCategory1182 biomeCategory(Biome biome) {
        return BiomeCategory1182.of(biome);
    }

    /** {@code biome.getBiomeCategory()} and the field for a mod of 1.16.5 and older, in its version's categories. */
    public static BiomeCategory1182 categoryOf1165(Biome biome) {
        return in1165(BiomeCategory1182.of(biome));
    }

    /** {@code BiomeLoadingEvent.getCategory()} for such a mod: the event is one for the mods of all versions, so the call is answered, not the event. */
    public static BiomeCategory1182 loadingCategory1165(org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182 event) {
        return in1165(event.getCategory());
    }

    /**
     * 1.16.5 had no {@code MOUNTAIN}: its mountains were {@code EXTREME_HILLS}, and a mod that asks for those means the peaks and meadows too. The cave
     * biomes stay {@code UNDERGROUND}, which it does not know either: with {@code NONE} a mod that leaves the void out would leave them out.
     */
    private static BiomeCategory1182 in1165(BiomeCategory1182 category) {
        return category == BiomeCategory1182.MOUNTAIN ? BiomeCategory1182.EXTREME_HILLS : category;
    }

    /**
     * 1.16 {@code biome.biomeCategory = category}: what the field and {@code getBiomeCategory()} answer from now on, for this object and, as the category
     * the mod gave it, for the biome's id (1.19 replaced categories by tags; the tags do not change).
     */
    public static void setBiomeCategory(Biome biome, BiomeCategory1182 category) {
        BiomeCategory1182.set(biome, category);
        BiomeTerrain1165.category(biome, category);
    }

    /** 1.16 {@code Biome.LOGGER}. */
    public static org.apache.logging.log4j.Logger logger(String field) {
        return LOGGER;
    }

    /** 1.16 {@code precipitation.getName()} (the serialized name since 1.18). */
    public static String precipitationName(Biome.Precipitation precipitation) {
        return precipitation.getSerializedName();
    }

    /**
     * 1.16 {@code climate.precipitation = precipitation} on the climate a {@code BiomeLoadingEvent} handed out ({@code getClimate()}): the biome being
     * loaded rains (or snows, by its temperature) unless it is set to none. 1.19.4 made the climate a record, so a climate from elsewhere stays as it is.
     */
    public static void setPrecipitation(Biome.ClimateSettings climate, Biome.Precipitation precipitation) {
        org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182.setPrecipitation(climate, precipitation != Biome.Precipitation.NONE);
    }

    // ---- MobSpawnSettings ----

    /** 1.16 {@code builder.setPlayerCanSpawn()}: the settings this builder makes count as friendly for a player's world spawn. */
    public static MobSpawnSettings.Builder setPlayerCanSpawn(MobSpawnSettings.Builder builder) {
        PLAYER_SPAWN_BUILDERS.add(builder);
        return builder;
    }

    /** 1.16's {@code MobSpawnSettings.Builder.playerCanSpawn} field (read through a mod's accessor): whether {@code setPlayerCanSpawn()} was called. */
    public static boolean builderPlayerCanSpawn(MobSpawnSettings.Builder builder) {
        return PLAYER_SPAWN_BUILDERS.contains(builder);
    }

    /** A write of 1.16's {@code MobSpawnSettings.Builder.playerCanSpawn} field (a mod's accessor): as {@code setPlayerCanSpawn()}, or undone. */
    public static void setBuilderPlayerCanSpawn(MobSpawnSettings.Builder builder, boolean value) {
        if (value) PLAYER_SPAWN_BUILDERS.add(builder);
        else PLAYER_SPAWN_BUILDERS.remove(builder);
    }

    /** {@code MobSpawnSettings.Builder.build()} of a 1.16 jar: the settings, remembering whether the builder was made player spawn friendly. */
    public static MobSpawnSettings buildSpawns(MobSpawnSettings.Builder builder) {
        MobSpawnSettings settings = builder.build();
        if (PLAYER_SPAWN_BUILDERS.contains(builder)) PLAYER_SPAWN_FRIENDLY.add(settings);
        return settings;
    }

    /**
     * 1.16 {@code settings.playerSpawnFriendly()}: whether the settings were built with {@code setPlayerCanSpawn()} (1.18 dropped the flag: the
     * world's spawn follows the climate's spawn target). 1.16 vanilla's own settings are the game's biome data now and answer false.
     */
    public static boolean playerSpawnFriendly(MobSpawnSettings settings) {
        return PLAYER_SPAWN_FRIENDLY.contains(settings);
    }

    // ---- BiomeSource ----

    /** 1.16 {@code source.findBiomeHorizontal(x, y, z, radius, biomes, random)}: every block of the radius, the first match found. */
    public static BlockPos findBiomeHorizontal(BiomeSource source, int x, int y, int z, int radius, Predicate<Biome> biomes, Random random) {
        return findBiomeHorizontal(source, x, y, z, radius, 1, biomes, random, false);
    }

    /**
     * 1.16 {@code source.findBiomeHorizontal(x, y, z, radius, step, biomes, random, findClosest)}: a position of a matching biome within the radius
     * (block coordinates), sampled with the climate of the level using the source; null when none is there.
     */
    public static BlockPos findBiomeHorizontal(BiomeSource source, int x, int y, int z, int radius, int step, Predicate<Biome> biomes, Random random,
            boolean findClosest) {
        Pair<BlockPos, Holder<Biome>> found = source.findBiomeHorizontal(x, y, z, radius, step, h -> biomes.test(h.value()) || biomes.test(org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.legacyValue(h)), Random1182.source(random),
                findClosest, Biomes1165.samplerFor(source));
        return found == null ? null : found.getFirst();
    }

    /** 1.16 {@code source.getSurfaceBlocks()}: the top blocks of the surface builders of the biomes the source can give. */
    public static Set<BlockState> getSurfaceBlocks(BiomeSource source) {
        Set<BlockState> blocks = new HashSet<>();
        for (Holder<Biome> biome : source.possibleBiomes()) {
            SurfaceBuilderConfiguration1165 config = BiomeTerrain1165.surfaceOf(biome.value()).config();
            if (config != null) blocks.add(config.getTopMaterial());
        }
        return blocks;
    }

    /** 1.16 {@code MultiNoiseBiomeSource.Preset.biomeSource(biomes, seed)}: the preset's source (its climate comes from the world's seed now). */
    public static MultiNoiseBiomeSource presetSource(MultiNoiseBiomeSourceParameterList.Preset preset, Registry<Biome> biomes, long seed) {
        MultiNoiseBiomeSource source = org.kylebeep.legacyconnector.v1_19_2.migrate.BiomePresets1192.biomeSource(preset, biomes);
        SEEDS.put(source, seed);
        return source;
    }

    /** 1.16 {@code source.seed} of a multi-noise or end source: the seed it was made with, else the world's (1.16 gave the game's sources that one). */
    public static long seed(BiomeSource source) {
        if (source instanceof MultiNoiseBiomeSource1165 own) return own.seed();
        Long seed = SEEDS.get(source);
        if (seed != null) return seed;
        MinecraftServer server = server();
        return server != null ? server.getWorldData().worldGenOptions().seed() : 0L;
    }

    /** 1.16 {@code TheEndBiomeSource.biomes}: the world's biome registry. */
    public static Registry<Biome> endBiomes(BiomeSource source) {
        MinecraftServer server = server();
        return server != null ? server.registryAccess().registryOrThrow(Registries.BIOME) : null;
    }

    // ---- BiomeManager ----

    /** 1.16 {@code manager.getBiome(pos)} (a holder since 1.18). */
    public static Biome getBiome(BiomeManager manager, BlockPos pos) {
        return manager.getBiome(pos).value();
    }

    /** 1.16 {@code manager.withDifferentSource(source)}: the same zoom over another biome source, sampled with its level's climate. */
    public static BiomeManager withDifferentSource(BiomeManager manager, BiomeSource source) {
        net.minecraft.world.level.biome.Climate.Sampler sampler = Biomes1165.samplerFor(source);
        return manager.withDifferentSource((x, y, z) -> source.getNoiseBiome(x, y, z, sampler));
    }

    // ---- VanillaBiomes ----

    /** 1.16 {@code VanillaBiomes.calculateSkyColor(temperature)}. */
    public static int calculateSkyColor(float temperature) {
        float t = Mth.clamp(temperature / 3.0F, -1.0F, 1.0F);
        return Mth.hsvToRgb(0.62222224F - t * 0.05F, 0.5F + t * 0.1F, 1.0F);
    }

    /**
     * 1.16 {@code VanillaBiomes.beachBiome(depth, scale, temperature, downfall, waterColor, isCold, isStony)}: a beach (or stone shore) as 1.16 made
     * it: turtles on warm sand, the common monsters, 1.16's structures and decoration (their 1.21.1 placed features), a sand or stone surface.
     */
    public static Biome beachBiome(float depth, float scale, float temperature, float downfall, int waterColor, boolean isCold, boolean isStony) {
        MobSpawnSettings.Builder spawns = new MobSpawnSettings.Builder();
        if (!isStony && !isCold) spawns.addSpawn(MobCategory.CREATURE, new MobSpawnSettings.SpawnerData(EntityType.TURTLE, 5, 2, 5));
        BiomeDefaultFeatures.commonSpawns(spawns);
        BiomeGenerationSettings.Builder generation = org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192.newGenerationBuilder();
        BiomeTerrain1165.surfaceBuilder(generation, ConfiguredSurfaceBuilder1165.named(isStony ? "STONE" : "DESERT"));
        if (!isStony) {
            structure(generation, "MINESHAFT");
            structure(generation, "BURIED_TREASURE");
            structure(generation, "SHIPWRECH_BEACHED");
        }
        structure(generation, isStony ? "RUINED_PORTAL_MOUNTAIN" : "RUINED_PORTAL_STANDARD");
        BiomeDefaultFeatures.addDefaultCarversAndLakes(generation);
        BiomeDefaultFeatures.addDefaultMonsterRoom(generation);
        BiomeDefaultFeatures.addDefaultUndergroundVariety(generation);
        BiomeDefaultFeatures.addDefaultOres(generation);
        BiomeDefaultFeatures.addDefaultSoftDisks(generation);
        BiomeDefaultFeatures.addDefaultFlowers(generation);
        BiomeDefaultFeatures.addDefaultGrass(generation);
        BiomeDefaultFeatures.addDefaultMushrooms(generation);
        BiomeDefaultFeatures.addDefaultExtraVegetation(generation);
        BiomeDefaultFeatures.addDefaultSprings(generation);
        BiomeDefaultFeatures.addSurfaceFreezing(generation);
        Biome.BiomeBuilder builder = new Biome.BiomeBuilder().hasPrecipitation(true).temperature(temperature).downfall(downfall)
                .specialEffects(new BiomeSpecialEffects.Builder().waterColor(waterColor).waterFogColor(329011).fogColor(12638463)
                        .skyColor(calculateSkyColor(temperature)).ambientMoodSound(AmbientMoodSettings.LEGACY_CAVE_SETTINGS).build())
                .mobSpawnSettings(spawns.build())
                .generationSettings(org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192.build(generation));
        BiomeTerrain1165.depth(builder, depth);
        BiomeTerrain1165.scale(builder, scale);
        Biome biome = BiomeTerrain1165.build(builder);
        setBiomeCategory(biome, isStony ? BiomeCategory1182.NONE : BiomeCategory1182.BEACH);
        return biome;
    }

    private static void structure(BiomeGenerationSettings.Builder builder, String name) {
        org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171.addStructureStart(builder, StructureFeatures1165.field(name));
    }

    // ---- BiomeDefaultFeatures ----

    /** 1.16 {@code BiomeDefaultFeatures.addDesertLakes(builder)}: the lava lakes (1.16's {@code LAKE_LAVA}; 1.18 split it underground and surface). */
    public static void addDesertLakes(BiomeGenerationSettings.Builder builder) {
        builder.addFeature(GenerationStep.Decoration.LAKES, MiscOverworldPlacements.LAKE_LAVA_UNDERGROUND);
        builder.addFeature(GenerationStep.Decoration.LAKES, MiscOverworldPlacements.LAKE_LAVA_SURFACE);
    }

    /** 1.16 {@code BiomeDefaultFeatures.addJungleExtraVegetation(builder)}: melons and vines. */
    public static void addJungleExtraVegetation(BiomeGenerationSettings.Builder builder) {
        builder.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, VegetationPlacements.PATCH_MELON);
        builder.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, VegetationPlacements.VINES);
    }

    /** 1.16 {@code BiomeDefaultFeatures.addMountainEdgeTrees(builder)}: 1.16's mountain edge trees, 1.18's windswept forest trees (the same count). */
    public static void addMountainEdgeTrees(BiomeGenerationSettings.Builder builder) {
        builder.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, VegetationPlacements.TREES_WINDSWEPT_FOREST);
    }

    /** 1.16 {@code BiomeDefaultFeatures.addJungleEdgeTrees(builder)}: 1.16's jungle edge trees, 1.18's sparse jungle trees. */
    public static void addJungleEdgeTrees(BiomeGenerationSettings.Builder builder) {
        builder.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, VegetationPlacements.TREES_SPARSE_JUNGLE);
    }

    /**
     * 1.16 {@code BiomeDefaultFeatures.addOceanCarvers(builder)}: 1.16's ocean cave and canyon, and the underwater canyon and cave that 1.18 removed
     * (aquifers flood caves under the sea now): the overworld carvers 1.21.1's oceans have.
     */
    public static void addOceanCarvers(BiomeGenerationSettings.Builder builder) {
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CAVE);
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CAVE_EXTRA_UNDERGROUND);
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CANYON);
    }

    /**
     * 1.16 {@code BiomeDefaultFeatures.addDefaultOverworldLandStructures(builder)}: mineshafts and strongholds (1.16.5 bytecode). Since 1.18 a
     * structure names its biomes, so the biome joins those structures' biome tags in the generated data pack ({@link StructureFeatures1165}).
     */
    public static void addDefaultOverworldLandStructures(BiomeGenerationSettings.Builder builder) {
        structure(builder, "MINESHAFT");
        structure(builder, "STRONGHOLD");
    }

    /** 1.16 {@code BiomeDefaultFeatures.addDefaultOverworldLandMesaStructures(builder)}: badlands mineshafts and strongholds (1.16.5 bytecode). */
    public static void addDefaultOverworldLandMesaStructures(BiomeGenerationSettings.Builder builder) {
        structure(builder, "MINESHAFT_MESA");
        structure(builder, "STRONGHOLD");
    }

    /** 1.16 {@code BiomeDefaultFeatures.addDefaultOverworldOceanStructures(builder)}: mineshafts and shipwrecks. */
    public static void addDefaultOverworldOceanStructures(BiomeGenerationSettings.Builder builder) {
        structure(builder, "MINESHAFT");
        structure(builder, "SHIPWRECK");
    }

    /** 1.16 {@code BiomeDefaultFeatures.ambientSpawns(builder)}: bats. */
    public static void ambientSpawns(MobSpawnSettings.Builder builder) {
        builder.addSpawn(MobCategory.AMBIENT, new MobSpawnSettings.SpawnerData(EntityType.BAT, 10, 8, 8));
    }

    /** 1.16 {@code BiomeDefaultFeatures.monsters(builder, zombieWeight, zombieVillagerWeight, skeletonWeight)} (1.18 added the drowned flag: off). */
    public static void monsters(MobSpawnSettings.Builder builder, int zombieWeight, int zombieVillagerWeight, int skeletonWeight) {
        BiomeDefaultFeatures.monsters(builder, zombieWeight, zombieVillagerWeight, skeletonWeight, false);
    }

    // ---- BiomeGenerationSettings surface builders ----

    /** 1.16 {@code builder.surfaceBuilder(() -> configured)}: remembered as the surface of the biome built from these settings. */
    public static BiomeGenerationSettings.Builder surfaceBuilder(BiomeGenerationSettings.Builder builder, Supplier<?> surface) {
        BiomeTerrain1165.surfaceBuilder(builder, surface);
        return builder;
    }

    private static final java.util.Map<Object, java.util.Map<Object, Object>> SUPPORTED = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final java.util.Map<Object, java.util.Set<Object>> SURFACES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** {@code BiomeSource.supportedStructures} of 1.14 to 1.17: the answers a source's {@code canGenerateStructure} remembers. A mod's own source fills it. */
    @SuppressWarnings("rawtypes")
    public static java.util.Map supportedStructures(net.minecraft.world.level.biome.BiomeSource source) {
        return SUPPORTED.computeIfAbsent(source, s -> new java.util.concurrent.ConcurrentHashMap<>());
    }

    /** {@code BiomeSource.surfaceBlocks} of 1.14 to 1.17: what a source's {@code getSurfaceBlocks} collected; empty until a mod's own source fills it. */
    @SuppressWarnings("rawtypes")
    public static java.util.Set surfaceBlocks(net.minecraft.world.level.biome.BiomeSource source) {
        return SURFACES.computeIfAbsent(source, s -> java.util.Collections.synchronizedSet(new HashSet<>()));
    }
}
