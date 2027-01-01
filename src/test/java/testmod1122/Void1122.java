package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;

/** Providers a mod puts in the End's place. */
public final class Void1122 {
    private Void1122() {}

    /** Land of its own. */
    public static class Land extends WorldProviderEnd {
        @Override
        public IChunkGenerator createChunkGenerator() {
            return null;
        }
    }

    /** Another scale and other clouds; the land is the game's. */
    public static class Scale extends WorldProviderEnd {
        @Override
        public double getMovementFactor() {
            return 3.0D;
        }

        @Override
        public float getCloudHeight() {
            return 77.0F;
        }

        @Override
        public boolean doesXZShowFog(int x, int z) {
            return x == 5;
        }
    }
}
