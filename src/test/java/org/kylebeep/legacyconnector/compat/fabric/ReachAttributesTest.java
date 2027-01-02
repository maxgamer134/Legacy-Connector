package org.kylebeep.legacyconnector.compat.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class ReachAttributesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theLibrarysBlocksAreAddedToTheGamesRange() {
        int[] writes = {0};
        AttributeInstance range = new AttributeInstance(Attributes.BLOCK_INTERACTION_RANGE, i -> writes[0]++);
        ReachAttributes.add(range, 2);
        ReachAttributes.add(range, 2);
        assertEquals(6.5, range.getValue());
        assertEquals(1, writes[0], "one modifier: an unchanged one is not written again");
        ReachAttributes.add(range, 0);
        assertEquals(4.5, range.getValue());
    }
}
