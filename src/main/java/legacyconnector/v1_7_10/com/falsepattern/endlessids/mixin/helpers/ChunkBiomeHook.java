package legacyconnector.v1_7_10.com.falsepattern.endlessids.mixin.helpers;

/** EndlessIDs: the biome ids of a chunk's columns (z << 4 | x) as shorts; -1 where none is set. */
public interface ChunkBiomeHook {
    short[] getBiomeShortArray();

    void setBiomeShortArray(short[] biomes);
}
