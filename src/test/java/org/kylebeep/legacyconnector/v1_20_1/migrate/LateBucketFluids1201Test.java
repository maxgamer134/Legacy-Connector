package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.function.Supplier;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A bucket built before its fluid is registered holds that fluid once the supplier answers; mixins do not run here, so the test ends the constructor. */
class LateBucketFluids1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aBucketBuiltBeforeItsFluidGetsItLater() {
        Fluid[] registered = new Fluid[1];
        Supplier<Fluid> late = () -> {
            if (registered[0] == null) throw new NullPointerException("Trying to access unbound value");
            return registered[0];
        };
        BucketItem bucket = (BucketItem) Items.WATER_BUCKET;
        try {
            assertSame(Fluids.WATER, EntityCompat.bucketFluid(late));
            LiquidBlocks1201.constructed(bucket);
            LiquidBlocks1201.resolvePending();
            assertSame(Fluids.WATER, bucket.content); // still not registered: it keeps waiting
            registered[0] = Fluids.LAVA;
            LiquidBlocks1201.resolvePending();
            assertSame(Fluids.LAVA, bucket.content);
        } finally {
            restore(bucket);
        }
    }

    @Test
    void aFluidThatIsThereIsUsedAtOnce() {
        assertSame(Fluids.LAVA, EntityCompat.bucketFluid(() -> Fluids.LAVA));
        assertNull(LiquidBlocks1201.takeUnresolved());
    }

    private static void restore(BucketItem bucket) {
        try {
            LiquidBlocks1201.setContent(bucket, Fluids.WATER);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
