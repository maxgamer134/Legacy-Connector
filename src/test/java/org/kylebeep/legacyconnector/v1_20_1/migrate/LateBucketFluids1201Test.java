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

    /** While the fluid event of old mods has not gone out, a supplier that remembers its first answer is not asked by the bucket's constructor. */
    @Test
    void aBucketBuiltBeforeTheFluidEventDoesNotAskYet() throws ReflectiveOperationException {
        Fluid[] registered = new Fluid[1];
        int[] asked = new int[1];
        Supplier<java.util.Optional<Fluid>> remembers = com.google.common.base.Suppliers.memoize(() -> {
            asked[0]++;
            return java.util.Optional.ofNullable(registered[0]);
        });
        Supplier<Fluid> late = () -> remembers.get().orElse(null);
        BucketItem bucket = (BucketItem) Items.WATER_BUCKET;
        Object before = set("installedModIds", java.util.List.of()), posted = set("afterItemsPosted", false);
        try {
            assertSame(Fluids.WATER, EntityCompat.bucketFluid(late));
            LiquidBlocks1201.constructed(bucket);
            LiquidBlocks1201.resolvePending();
            org.junit.jupiter.api.Assertions.assertEquals(0, asked[0], "asked before the fluid event");
            registered[0] = Fluids.LAVA;
            assertSame(Fluids.LAVA, MiscCompat.bucketFluid(bucket), "the mod's own question");
            set("afterItemsPosted", true);
            LiquidBlocks1201.resolvePending();
            assertSame(Fluids.LAVA, bucket.content);
        } finally {
            set("installedModIds", before);
            set("afterItemsPosted", posted);
            LiquidBlocks1201.resolvePending();
            restore(bucket);
        }
    }

    private static Object set(String field, Object value) throws ReflectiveOperationException {
        var f = org.kylebeep.legacyconnector.v1_18_2.Registry1182.class.getDeclaredField(field);
        f.setAccessible(true);
        Object was = f.get(null);
        f.set(null, value);
        return was;
    }

    private static void restore(BucketItem bucket) {
        try {
            LiquidBlocks1201.setContent(bucket, Fluids.WATER);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
