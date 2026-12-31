package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;

/** A mod's chunk manager that works out each column itself: desert west of x=5, plains from there on, so that the border runs through a 4x4 cell. */
public class Border1710 extends WorldChunkManager {
    public int asked;

    @Override
    public BiomeGenBase getBiomeGenAt(int x, int z) {
        asked++;
        return x < 5 ? BiomeGenBase.desert : BiomeGenBase.plains;
    }
}
