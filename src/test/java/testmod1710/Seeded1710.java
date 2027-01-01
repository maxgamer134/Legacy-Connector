package testmod1710;

import java.util.function.LongSupplier;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;

/** A dimension with a seed of its own. */
public final class Seeded1710 extends WorldProviderSurface {
    private final LongSupplier seed;

    public Seeded1710(LongSupplier seed) {
        this.seed = seed;
    }

    @Override
    public long getSeed() {
        return seed.getAsLong();
    }
}
