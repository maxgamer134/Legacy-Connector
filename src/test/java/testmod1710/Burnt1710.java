package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** Providers a mod puts in the Nether's place. */
public final class Burnt1710 {
    private Burnt1710() {}

    /** Land of its own. */
    public static class Land extends WorldProviderHell {
        @Override
        public IChunkProvider createChunkGenerator() {
            return null;
        }
    }

    /** Only another name; the land is the game's. */
    public static class Name extends WorldProviderHell {
        @Override
        public String getDimensionName() {
            return "Burnt";
        }
    }
}
