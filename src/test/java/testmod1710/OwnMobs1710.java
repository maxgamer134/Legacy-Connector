package testmod1710;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** A mod's chunk generator that names the mobs of its dimension. */
public class OwnMobs1710 implements IChunkProvider {
    public List<?> mobs;

    @Override
    public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
        return mobs;
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        return null;
    }

    @Override
    public String makeString() {
        return "OwnMobs";
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }
}
