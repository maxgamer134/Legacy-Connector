package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;

/** Biomes that set nothing, loaded as the classes of an old mod by OldBiomeDefaultsTest. */
public final class OldBiomes {
    private OldBiomes() {}

    public static class Plain extends BiomeGenBase {
        public Plain() {
            super(238, false);
        }
    }

    public static class Hilly extends BiomeGenBase {
        public Hilly() {
            super(239, false);
            heightVariation = 0.7F;
        }
    }
}
