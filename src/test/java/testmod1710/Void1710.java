package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderEnd;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** Providers a mod puts in the End's place. */
public final class Void1710 {
    private Void1710() {}

    /** Land of its own. */
    public static class Land extends WorldProviderEnd {
        @Override
        public IChunkProvider createChunkGenerator() {
            return null;
        }
    }

    /** Another name and other clouds; the land is the game's. */
    public static class Name extends WorldProviderEnd {
        @Override
        public String getDimensionName() {
            return "Void";
        }

        @Override
        public float getCloudHeight() {
            return 66.0F;
        }

        @Override
        public boolean doesXZShowFog(int x, int z) {
            return x == 5;
        }
    }
}
