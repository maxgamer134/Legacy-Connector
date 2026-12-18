package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Forward stage C (1.19.2 -> 1.20.1): a structure placement asked {@code isStructureChunk(generator, randomState, seed, x, z)} and
 * {@code isPlacementChunk(...)} with the same arguments in 1.19.2; 1.19.3 bundled them into the generator's {@link ChunkGeneratorStructureState}. A mod's
 * placement (YUNG's API {@code EnhancedRandomSpread}) keeps its old override: the 1.21.1 method (a bridge, {@code mc-bridges.tsv}) hands it the generator,
 * random state and seed of the state, and the mod's own old calls (its {@code super.isStructureChunk(...)}) go to the 1.21.1 method with the state of
 * that generator ({@code =args} rows, {@code mc-calls.tsv}). Without them the server waited forever on a chunk whose structure starts failed.
 */
public final class Placements1192 {
    private Placements1192() {}

    /** The generator whose structure state {@code state} is (the level's chunk source holds both), or null when no loaded level has it. */
    public static ChunkGenerator generator(ChunkGeneratorStructureState state) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || state == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getChunkSource().getGeneratorState() == state) return level.getChunkSource().getGenerator();
        }
        return null;
    }

    public static RandomState randomState(ChunkGeneratorStructureState state) {
        return state.randomState();
    }

    public static long seed(ChunkGeneratorStructureState state) {
        return state.getLevelSeed();
    }

    /**
     * The structure state for a 1.19.2 call's generator, random state and seed: the level's own when a loaded level uses that generator, else a new one
     * made from the server's structure sets.
     */
    public static ChunkGeneratorStructureState state(ChunkGenerator generator, RandomState randomState, long seed) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new IllegalStateException("Legacy Connector: a 1.19.2 structure placement was asked outside a running server");
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getChunkSource().getGenerator() == generator) return level.getChunkSource().getGeneratorState();
        }
        return generator.createState(server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET), randomState, seed);
    }

    /**
     * 1.19.2 {@code ChunkGenerator.possibleStructureSets()}: the structure sets with a structure that can spawn in one of the generator's biomes. 1.19.3
     * moved it to the generator's structure state (a list): the level's own state when a loaded level uses the generator; otherwise the server's
     * structure sets filtered by the generator's biomes, as 1.19.2 computed them.
     */
    public static java.util.stream.Stream<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.StructureSet>> possibleStructureSets(ChunkGenerator generator) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return java.util.stream.Stream.empty();
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getChunkSource().getGenerator() == generator) return level.getChunkSource().getGeneratorState().possibleStructureSets().stream();
        }
        var biomes = generator.getBiomeSource().possibleBiomes();
        return server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).listElements()
                .filter(set -> set.value().structures().stream().anyMatch(entry -> entry.structure().value().biomes().stream().anyMatch(biomes::contains)))
                .map(set -> (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.StructureSet>) set);
    }

    /** 1.19.2 {@code ChunkGenerator.hasStructureChunkInRange(set, randomState, seed, x, z, range)}: 1.19.3 moved it to the generator's structure state. */
    public static boolean hasStructureChunkInRange(ChunkGenerator generator, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.StructureSet> set,
            RandomState randomState, long seed, int x, int z, int range) {
        return state(generator, randomState, seed).hasStructureChunkInRange(set, x, z, range);
    }
}
