package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderHell;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;

/** Providers a mod puts in the Nether's place. */
public final class Burnt1122 {
    private Burnt1122() {}

    /** Land of its own. */
    public static class Land extends WorldProviderHell {
        @Override
        public IChunkGenerator createChunkGenerator() {
            return null;
        }
    }

    /** Only another fog; the land is the game's. */
    public static class Fog extends WorldProviderHell {
        @Override
        public boolean doesXZShowFog(int x, int z) {
            return false;
        }
    }
}
