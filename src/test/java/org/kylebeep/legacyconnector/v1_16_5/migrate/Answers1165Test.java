package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of 1.16.5 that later versions changed; the original gave these to the same calls. */
class Answers1165Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void anEmptyNamespaceIsTheGames() {
        assertEquals("minecraft", Misc1165.namespace(""));
        assertEquals("minecraft", Misc1165.namespace(null));
        assertEquals("some", Misc1165.namespace("some"));
    }

    @Test
    void theLowerBoundIsAskedFirst() {
        assertEquals(64, Misc1165.clamp(3, 64, 4));
        assertEquals(4, Misc1165.clamp(70, 64, 4));
        assertEquals(3, Misc1165.clamp(3, 1, 4));
        assertEquals(1, Misc1165.clamp(-3, 1, 4));
    }

    @Test
    void aBoxOfNumbersStaysAsGiven() {
        var box = Misc1165.boxAsGiven(Integer.MAX_VALUE, 5, 3, Integer.MIN_VALUE, 2, 9);
        assertEquals(java.util.List.of(Integer.MAX_VALUE, 5, 3, Integer.MIN_VALUE, 2, 9), java.util.List.of(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
    }

    @Test
    void aSelectorSaysItsPattern() {
        assertEquals("@a", org.kylebeep.legacyconnector.v1_18_2.migrate.Chat1182.contents(net.minecraft.network.chat.Component.selector("@a", java.util.Optional.empty())));
        assertEquals("b", org.kylebeep.legacyconnector.v1_18_2.migrate.Chat1182.contents(net.minecraft.network.chat.Component.literal("b")));
        assertEquals("", org.kylebeep.legacyconnector.v1_18_2.migrate.Chat1182.contents(net.minecraft.network.chat.Component.translatable("c")));
    }

    @Test
    void aFlatBoxIsAShape() {
        assertFalse(Misc1165.box(0, 1, 0, 16, 1, 16).isEmpty());
        assertEquals(0.0625, Misc1165.box(0, 1, 0, 16, 1, 16).bounds().maxY, 2.0E-6);
        assertFalse(Misc1165.shapesBox(0.25, 10, -0.5, 2, 10, 0.1).isEmpty());
        // on eighths of a block it never was one
        assertTrue(Misc1165.box(0, 2, 0, 16, 2, 16).isEmpty());
        assertTrue(Misc1165.shape(new AABB(0, 0, 0, 1, 0, 1)).isEmpty());
        assertEquals(new AABB(0, 0, 0, 1, 0.1, 1), Misc1165.shape(new AABB(0, 0, 0, 1, 0.1, 1)).bounds());
    }
}
