package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.util.Optional;
import net.minecraft.advancements.criterion.BlockPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.Test;

/** Helpers behind 1.20.1 call rows that touch private 1.21.1 state (reflection must keep finding it). */
class LinkHelpers1201Test {
    @Test
    void locationSetBlockStoresTheBuiltPredicate() throws ReflectiveOperationException {
        BlockPredicate predicate = BlockPredicate.Builder.block().build();
        LocationPredicate.Builder builder = LocationPredicate.Builder.location();
        assertSame(builder, MiscCompat.locationSetBlock(builder, predicate));
        Field block = LocationPredicate.Builder.class.getDeclaredField("block");
        block.setAccessible(true);
        assertEquals(Optional.of(predicate), block.get(builder));
    }

    @Test
    void packLocationKeepsNameAndBuiltinFlag() {
        PackLocationInfo builtin = MiscCompat.packLocation("modpack", true);
        assertEquals("modpack", builtin.id());
        assertSame(PackSource.BUILT_IN, builtin.source());
        assertSame(PackSource.DEFAULT, MiscCompat.packLocation("other", false).source());
    }
}
