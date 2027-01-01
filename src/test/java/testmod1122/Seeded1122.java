package testmod1122;

import java.util.function.LongSupplier;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;

/** A dimension with a seed of its own. */
public final class Seeded1122 extends WorldProviderSurface {
    private final LongSupplier seed;

    public Seeded1122(LongSupplier seed) {
        this.seed = seed;
    }

    @Override
    public DimensionType getDimensionType() {
        return DimensionType.OVERWORLD;
    }

    @Override
    public long getSeed() {
        return seed.getAsLong();
    }
}
