package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** Sand that drops at once belongs to the chunk being populated: neither another worker's chunk nor the running world sees it. */
class FallInstantlyTest {
    private static void check(BooleanSupplier get, Consumer<Boolean> set) throws Exception {
        assertFalse(get.getAsBoolean());
        set.accept(true);
        try {
            assertTrue(get.getAsBoolean());
            boolean other = CompletableFuture.supplyAsync(() -> {
                boolean seen = get.getAsBoolean();
                set.accept(false); // the end of the other chunk
                return seen;
            }).get(20, TimeUnit.SECONDS);
            assertFalse(other);
            assertTrue(get.getAsBoolean(), "another chunk's end is not this one's");
        } finally {
            set.accept(false);
        }
        assertEquals(false, get.getAsBoolean());
    }

    @Test
    void of1710() throws Exception {
        check(legacyconnector.v1_7_10.net.minecraft.block.BlockFalling::mcc$get$fallInstantly, legacyconnector.v1_7_10.net.minecraft.block.BlockFalling::mcc$set$fallInstantly);
    }

    @Test
    void of1122() throws Exception {
        check(legacyconnector.v1_12_2.net.minecraft.block.BlockFalling::mcc$get$fallInstantly, legacyconnector.v1_12_2.net.minecraft.block.BlockFalling::mcc$set$fallInstantly);
    }
}
