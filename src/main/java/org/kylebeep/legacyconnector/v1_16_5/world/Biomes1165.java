package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.Carvers;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182;

/**
 * Forward stage A1 (1.16.5 to 1.17.1) and A2 (1.17.1 to 1.18.2), biomes: the 1.16 biome API that 1.18's climate model removed or reshaped. A biome
 * object stands for its registered holder; a biome source is asked with the climate sampler of the generator that uses it (1.18 needs one); depth and
 * scale are the ones {@link BiomeTerrain1165} recorded (or inferred from the name); the 1.16 default carvers and lakes are the 1.21.1 ones of the same
 * name, added through the builder like a 1.21.1 biome would.
 */
public final class Biomes1165 {
    private Biomes1165() {}

    private static MinecraftServer server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    /** The registered holder of {@code biome} (a direct holder when it is not registered, or no server runs). */
    public static Holder<Biome> holder(Biome biome) {
        // a biome the mod built in code is found by the id it registered it under (BiomeSources1192.serverHolder)
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.serverHolder(biome);
    }

    /** The id of {@code biome}, or null. */
    static String idOf(Biome biome) {
        if (biome == null) return null;
        MinecraftServer server = server();
        var id = server == null ? null : server.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        // before a world: a game biome read by id is the layer's copy of its data (a mod copying a vanilla biome while registering its own)
        if (id == null) id = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(biome);
        // a mod's own object of a biome it registered: the world's registry holds the copy read from its data
        if (id == null) id = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.BIOME, biome);
        return id == null ? null : id.toString();
    }

    /** The id of the running world's biome whose generation settings (with or without the biome modifiers) are this object, or null. */
    static String idOfSettings(Object settings) {
        MinecraftServer server = server();
        if (server == null || settings == null) return null;
        for (var entry : server.registryAccess().registryOrThrow(Registries.BIOME).entrySet()) {
            Biome biome = entry.getValue();
            if (biome.getGenerationSettings() == settings || biome.modifiableBiomeInfo().getOriginalBiomeInfo().generationSettings() == settings)
                return entry.getKey().location().toString();
        }
        return null;
    }

    /** 1.16 {@code biome.getDepth()}: the depth the biome was built with (else the one its name suggests). */
    public static float getDepth(Biome biome) {
        long layered = layeredTerrain(biome);
        if (layered != NoiseTerrain1165.NONE) return NoiseTerrain1165.depth(layered);
        return BiomeTerrain1165.depth(idOf(biome));
    }

    /** 1.16 {@code biome.getScale()}. */
    public static float getScale(Biome biome) {
        long layered = layeredTerrain(biome);
        if (layered != NoiseTerrain1165.NONE) return NoiseTerrain1165.scale(layered);
        return BiomeTerrain1165.scale(idOf(biome));
    }

    /**
     * The biome this thread last read from 1.16's overworld layers and its 1.16 number. 1.18 folded several 1.16 biomes into one (mountain_edge and
     * mountains are both windswept_hills), but a 1.16 generator's column ({@code getNoiseBiome(...)} then {@code getDepth()}) needs the depth of the
     * biome the layer meant: the number answers it.
     */
    private static final org.kylebeep.legacyconnector.core.WorldLocal<Object[]> LAST_LAYERED = new org.kylebeep.legacyconnector.core.WorldLocal<>(() -> new Object[2]);

    /** The 1.16 depth and scale of {@code biome} when it is the one this thread just read from 1.16's layers, else {@link NoiseTerrain1165#NONE}. */
    static long layeredTerrain(Biome biome) {
        Object[] last = LAST_LAYERED.get();
        if (last[0] != biome || !(last[1] instanceof Integer number)) return NoiseTerrain1165.NONE;
        return NoiseGenerator1165.terrainOfNumber(number);
    }

    /** 1.16 Forge {@code BiomeLoadingEvent.getDepth()}: the depth the loading biome was built or set with (else the one its name suggests). */
    public static float loadingDepth(org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182 event) {
        if (event.madeTerrain() != null) return event.madeTerrain()[0];
        net.minecraft.resources.ResourceLocation id = event.getName();
        return BiomeTerrain1165.depth(id == null ? null : id.toString());
    }

    /** 1.16 Forge {@code BiomeLoadingEvent.getScale()}. */
    public static float loadingScale(org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182 event) {
        if (event.madeTerrain() != null) return event.madeTerrain()[1];
        net.minecraft.resources.ResourceLocation id = event.getName();
        return BiomeTerrain1165.scale(id == null ? null : id.toString());
    }

    /** 1.16 Forge {@code BiomeLoadingEvent.setDepth(depth)}: the terrain of the biome follows it (Terrain1165). */
    public static void setLoadingDepth(org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182 event, float depth) {
        if (event.madeTerrain() != null) {
            event.madeTerrain()[0] = depth;
            return;
        }
        net.minecraft.resources.ResourceLocation id = event.getName();
        BiomeTerrain1165.setTerrain(id == null ? null : id.toString(), depth, Float.NaN);
    }

    /** 1.16 Forge {@code BiomeLoadingEvent.setScale(scale)}. */
    public static void setLoadingScale(org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182 event, float scale) {
        if (event.madeTerrain() != null) {
            event.madeTerrain()[1] = scale;
            return;
        }
        net.minecraft.resources.ResourceLocation id = event.getName();
        BiomeTerrain1165.setTerrain(id == null ? null : id.toString(), Float.NaN, scale);
    }

    /** 1.16 {@code source.getNoiseBiome(x, y, z)} (quarter positions): the biome, sampled with the climate of the generator using the source. */
    public static Biome getNoiseBiome(BiomeSource source, int x, int y, int z) {
        if (source instanceof OverworldBiomeSource1165 overworld && overworld.layered()) {
            // 1.16's layers read no climate (and the sampler search below walks every level)
            int number = overworld.legacyNumber(x, z);
            Biome biome = overworld.biomeOf(number).value();
            Object[] last = LAST_LAYERED.get();
            last[0] = biome;
            last[1] = number;
            return biome;
        }
        return source.getNoiseBiome(x, y, z, samplerFor(source)).value();
    }

    /** The climate sampler of the level whose generator uses {@code source} (the overworld's when none does). */
    public static Climate.Sampler samplerFor(BiomeSource source) {
        MinecraftServer server = server();
        if (server != null) {
            ChunkGenerator fallback = null;
            for (ServerLevel level : server.getAllLevels()) {
                ChunkGenerator generator = level.getChunkSource().getGenerator();
                if (generator.getBiomeSource() == source) return level.getChunkSource().randomState().sampler();
                if (fallback == null) fallback = generator;
            }
            if (fallback != null) return Generators1182.climateSampler(fallback);
        }
        return Climate.empty();
    }

    /**
     * 1.16 {@code source.withSeed(seed)}: a mod's biome source that overrides it (its layers seeded for the world) answers with its override; the
     * game's own sources take no seed since 1.18 (the random state does), so the source itself.
     */
    public static BiomeSource withSeed(BiomeSource source, long seed) {
        java.lang.invoke.MethodHandle own = source == null ? null : SOURCE_WITH_SEED.get(source.getClass()).orElse(null);
        if (own == null) return source;
        try {
            BiomeSource seeded = (BiomeSource) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, source, seed);
            return seeded != null ? seeded : source;
        } catch (RuntimeException | LinkageError e) {
            if (SOURCE_WITH_SEED_FAILED.add(source.getClass()))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("Legacy Connector: {}.withSeed failed; the biome source keeps the seed it was made with",
                        source.getClass().getName(), e);
            return source;
        }
    }

    private static final java.util.Set<Class<?>> SOURCE_WITH_SEED_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> SOURCE_WITH_SEED = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            return java.util.Optional.ofNullable(Levels1165.ownWithSeed(type, BiomeSource.class));
        }
    };

    /** 1.16 {@code settings.getMobs(category)} (a list; a weighted list since 1.18). */
    public static List<MobSpawnSettings.SpawnerData> getMobs(MobSpawnSettings settings, MobCategory category) {
        return settings.getMobs(category).unwrap();
    }

    /** 1.16 {@code spawnerData.weight}. */
    public static int weight(MobSpawnSettings.SpawnerData data) {
        return data.getWeight().asInt();
    }

    /** 1.16 {@code builder.setPlayerCanSpawn()}: gone in 1.18 (players spawn where the climate's spawn target says); remembered for 1.16's question. */
    public static MobSpawnSettings.Builder setPlayerCanSpawn(MobSpawnSettings.Builder builder) {
        return BiomeMembers1165.setPlayerCanSpawn(builder);
    }

    /**
     * 1.16 and 1.17 {@code VillagerType.byBiome(Optional<key>)}: the clothes of villagers in the biome of that name, plains for none. 1.18.2 takes the biome's
     * holder, so the name is looked up in the loaded world (a biome the world does not have: plains, as the old map answered for a name it did not hold).
     */
    public static VillagerType villagerType(Optional<ResourceKey<Biome>> biome) {
        return villagerType(biome, Biomes1165::named);
    }

    /** 1.16 and 1.17 {@code Fox.Type.byBiome(Optional<key>)}: red for no biome, else what the game says of that biome. */
    public static net.minecraft.world.entity.animal.Fox.Type foxType(Optional<ResourceKey<Biome>> biome) {
        return biome.map(Biomes1165::named).map(net.minecraft.world.entity.animal.Fox.Type::byBiome)
                .orElse(net.minecraft.world.entity.animal.Fox.Type.RED);
    }

    /** The world's biome of a name a mod may have built itself: a renamed game biome is found by its old name too ({@code minecraft:snowy_tundra}). */
    private static Holder<Biome> named(ResourceKey<Biome> key) {
        return org.kylebeep.legacyconnector.v1_18_2.world.Biomes1182.holder(currentKey(key));
    }

    static ResourceKey<Biome> currentKey(ResourceKey<Biome> key) {
        var now = BiomeNames1165.currentName(key.location());
        return now == null ? key : ResourceKey.create(Registries.BIOME, now);
    }

    static VillagerType villagerType(Optional<ResourceKey<Biome>> biome, java.util.function.Function<ResourceKey<Biome>, Holder<Biome>> world) {
        return biome.map(world).map(VillagerType::byBiome).orElse(VillagerType.PLAINS);
    }

    /** 1.16 {@code level.getBiomeName(pos)}: the key of the biome there. */
    public static Optional<ResourceKey<Biome>> getBiomeName(LevelReader level, BlockPos pos) {
        return level.getBiome(pos).unwrapKey();
    }

    /**
     * 1.16 {@code level.findNearestBiome(biome, pos, radius, step)}: the nearest position of that biome at the position's height, or null. As 1.16, a
     * horizontal search of the level's biome source (1.21.1's 3D search samples every height step as well); the biome matches by object or by the id a
     * mod registered its code-built biome under ({@code BiomeSources1192.is}): matching the registry's object only, a mod's own biome was never found
     * and every search scanned its whole radius (a Quark pathfinder map trade held the ATM6 server's first tick until the watchdog stopped it).
     */
    public static BlockPos findNearestBiome(ServerLevel level, Biome biome, BlockPos pos, int radius, int step) {
        var chunks = level.getChunkSource();
        Pair<BlockPos, Holder<Biome>> found = chunks.getGenerator().getBiomeSource().findBiomeHorizontal(pos.getX(), pos.getY(), pos.getZ(), radius,
                Math.max(1, step), h -> org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.is(h, biome), level.random, true,
                chunks.randomState().sampler());
        return found == null ? null : found.getFirst();
    }

    /** 1.16 {@code BiomeDefaultFeatures.addDefaultCarvers(builder)}: the overworld cave, underground cave and canyon carvers. */
    public static void addDefaultCarvers(BiomeGenerationSettings.Builder builder) {
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CAVE);
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CAVE_EXTRA_UNDERGROUND);
        builder.addCarver(GenerationStep.Carving.AIR, Carvers.CANYON);
    }

    /** 1.16 {@code BiomeDefaultFeatures.addDefaultLakes(builder)}: the lava lakes (1.18 dropped the overworld water lakes). */
    public static void addDefaultLakes(BiomeGenerationSettings.Builder builder) {
        builder.addFeature(GenerationStep.Decoration.LAKES, MiscOverworldPlacements.LAKE_LAVA_UNDERGROUND);
        builder.addFeature(GenerationStep.Decoration.LAKES, MiscOverworldPlacements.LAKE_LAVA_SURFACE);
    }

    /** 1.16 {@code source.possibleBiomes()} (a list of biomes; a set of holders since 1.18). */
    public static List<Biome> possibleBiomes(BiomeSource source) {
        List<Biome> own = org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.ownList(source);
        if (own != null) return own;
        return source.possibleBiomes().stream().map(Holder::value).toList();
    }

    /** 1.16 {@code source.getBiomesWithin(x, y, z, radius)}. */
    public static java.util.Set<Biome> getBiomesWithin(BiomeSource source, int x, int y, int z, int radius) {
        java.util.Set<Biome> out = new java.util.HashSet<>();
        for (Holder<Biome> h : source.getBiomesWithin(x, y, z, radius, samplerFor(source))) out.add(h.value());
        return out;
    }

    /** A 1.16 biome source's own {@code getNoiseBiome(x, y, z)} answered as the holder 1.18 asks for. */
    public static Holder<Biome> holderOf(Biome biome) {
        return holder(biome);
    }
}
