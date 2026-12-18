package org.kylepitcock.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.Carvers;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.Generators1182;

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
        MinecraftServer server = server();
        if (server != null && biome != null) {
            Registry<Biome> registry = server.registryAccess().registryOrThrow(Registries.BIOME);
            Optional<ResourceKey<Biome>> key = registry.getResourceKey(biome);
            if (key.isPresent()) return registry.getHolderOrThrow(key.get());
        }
        return Holder.direct(biome);
    }

    /** The id of {@code biome}, or null. */
    static String idOf(Biome biome) {
        MinecraftServer server = server();
        if (server == null || biome == null) return null;
        var id = server.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        return id == null ? null : id.toString();
    }

    /** 1.16 {@code biome.getDepth()}: the depth the biome was built with (else the one its name suggests). */
    public static float getDepth(Biome biome) {
        return BiomeTerrain1165.depth(idOf(biome));
    }

    /** 1.16 {@code biome.getScale()}. */
    public static float getScale(Biome biome) {
        return BiomeTerrain1165.scale(idOf(biome));
    }

    /** 1.16 {@code biome.isHumid()}: downfall above 0.85. */
    public static boolean isHumid(Biome biome) {
        return biome.getModifiedClimateSettings().downfall() > 0.85F;
    }

    /** 1.16 {@code source.getNoiseBiome(x, y, z)} (quarter positions): the biome, sampled with the climate of the generator using the source. */
    public static Biome getNoiseBiome(BiomeSource source, int x, int y, int z) {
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

    /** 1.16 {@code source.withSeed(seed)}: 1.18 sources take no seed (the random state does); the source itself. */
    public static BiomeSource withSeed(BiomeSource source, long seed) {
        return source;
    }

    /** 1.16 {@code settings.getMobs(category)} (a list; a weighted list since 1.18). */
    public static List<MobSpawnSettings.SpawnerData> getMobs(MobSpawnSettings settings, MobCategory category) {
        return settings.getMobs(category).unwrap();
    }

    /** 1.16 {@code spawnerData.weight}. */
    public static int weight(MobSpawnSettings.SpawnerData data) {
        return data.getWeight().asInt();
    }

    /** 1.16 {@code builder.setPlayerCanSpawn()}: gone in 1.18 (players spawn anywhere suitable); the builder. */
    public static MobSpawnSettings.Builder setPlayerCanSpawn(MobSpawnSettings.Builder builder) {
        return builder;
    }

    /** 1.16 {@code level.getBiomeName(pos)}: the key of the biome there. */
    public static Optional<ResourceKey<Biome>> getBiomeName(LevelReader level, BlockPos pos) {
        return level.getBiome(pos).unwrapKey();
    }

    /** 1.16 {@code level.findNearestBiome(biome, pos, radius, step)}: the nearest position of that biome (at any height), or null. */
    public static BlockPos findNearestBiome(ServerLevel level, Biome biome, BlockPos pos, int radius, int step) {
        Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(h -> h.value() == biome, pos, radius, Math.max(1, step), 64);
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

    /**
     * 1.16 {@code BiomeDefaultFeatures.addDefaultOverworldLandStructures(builder)}: since 1.18 a structure names its biomes (tags), so a biome adds no
     * structure starts; nothing to do (a modded biome gets vanilla structures through the vanilla structure tags it is in).
     */
    public static void addDefaultOverworldLandStructures(BiomeGenerationSettings.Builder builder) {}

    /** 1.16 {@code source.possibleBiomes()} (a list of biomes; a set of holders since 1.18). */
    public static List<Biome> possibleBiomes(BiomeSource source) {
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
