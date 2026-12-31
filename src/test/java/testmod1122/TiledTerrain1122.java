package testmod1122;

import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;

/** A mod's chunk generator that also puts tile entities into the chunk it makes. */
public class TiledTerrain1122 implements IChunkGenerator {
    public World world;
    /** The blocks. */
    public Consumer<ChunkPrimer> blocks = primer -> {};
    /** What it does with the chunk made of them. */
    public Consumer<Chunk> builds = chunk -> {};

    @Override
    public Chunk generateChunk(int x, int z) {
        ChunkPrimer primer = new ChunkPrimer();
        blocks.accept(primer);
        Chunk chunk = new Chunk(world, primer, x, z);
        builds.accept(chunk);
        return chunk;
    }

    @Override
    public void populate(int x, int z) {}

    @Override
    public boolean generateStructures(Chunk chunk, int x, int z) {
        return false;
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
        return List.of();
    }

    @Override
    public BlockPos getNearestStructurePos(World world, String name, BlockPos pos, boolean unexplored) {
        return null;
    }

    @Override
    public void recreateStructures(Chunk chunk, int x, int z) {}

    @Override
    public boolean isInsideStructure(World world, String name, BlockPos pos) {
        return false;
    }
}
