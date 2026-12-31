package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The blocks a 1.13.2 mod registers its entity's tracker with, in the chunks the game counts now. */
class TrackedRange1132Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int chunks(int blocks) throws ReflectiveOperationException {
        var builder = EntityType.Builder.createNothing(MobCategory.MISC);
        Entity1132.tracker(builder, blocks, 3, true);
        var field = EntityType.Builder.class.getDeclaredField("clientTrackingRange");
        field.setAccessible(true);
        return field.getInt(builder);
    }

    @Test
    void aRangeWithoutEndIsNotTheShortest() throws ReflectiveOperationException {
        assertEquals(1, chunks(0));
        assertEquals(1, chunks(16));
        assertEquals(5, chunks(65));
        assertTrue(chunks(Integer.MAX_VALUE) >= 1 << 16, "one chunk is what is left when the sum overflows");
    }
}
