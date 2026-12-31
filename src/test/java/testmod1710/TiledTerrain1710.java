package testmod1710;

import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** A mod's chunk generator that builds its chunk whole: blocks, their tile entities and its biomes. */
public class TiledTerrain1710 implements IChunkProvider {
    public World world;
    /** What it does with each chunk it makes. */
    public Consumer<Chunk> builds = chunk -> {};
    public Chunk last;

    /** A block that keeps something in a tile entity for metadata 1 and up. */
    public static class Safe extends Block {
        public Safe() {
            super(Material.rock);
        }

        @Override
        public boolean hasTileEntity(int meta) {
            return meta > 0;
        }

        @Override
        public TileEntity createTileEntity(World world, int meta) {
            return new Inside();
        }
    }

    public static class Inside extends TileEntity {
        /** Not saved: it is this very object that has to reach the world. */
        public String held;
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        last = new Chunk(world, x, z);
        builds.accept(last);
        return last;
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
        return null;
    }

    @Override
    public String makeString() {
        return "TiledTerrain";
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }
}
