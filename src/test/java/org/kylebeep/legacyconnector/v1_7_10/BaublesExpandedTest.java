package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import org.junit.jupiter.api.Test;

/** The Baubles Expanded slot table of the Curios-backed Baubles view. */
class BaublesExpandedTest {
    @Test
    void originalTypesKeepTheirOrdinals() {
        assertEquals(0, BaubleType.RING.ordinal());
        assertEquals(1, BaubleType.AMULET.ordinal());
        assertEquals(2, BaubleType.BELT.ordinal());
        assertEquals(3, BaubleType.UNIVERSAL.ordinal());
        assertEquals(4, BaubleType.values().length);
    }

    @Test
    void typesAndSlotsAgree() {
        assertArrayEquals(new int[] {1, 2}, BaubleExpandedSlots.getIndexesOfAssignedSlotsOfType("ring"));
        assertEquals(0, BaubleExpandedSlots.getIndexesOfAssignedSlotsOfType("universal").length); // no pack has a universal slot from the start
        assertEquals(4, BaubleType.UNIVERSAL.getValidSlots().length);
        for (BaubleType t : BaubleType.values()) {
            for (int slot : t.getValidSlots()) {
                if (t != BaubleType.UNIVERSAL) assertEquals(t.getTypeName(), BaubleExpandedSlots.getSlotType(slot));
            }
        }
        assertEquals("unknown", BaubleExpandedSlots.getSlotType(99));
    }

    /** The names are fixed once the mods have pre-initialized. */
    @Test
    void afterThePreInitializationNothingIsAdded() {
        assertTrue(BaubleExpandedSlots.tryRegisterType("charm"));
        assertTrue(BaubleExpandedSlots.tryRegisterType("quiver"));
        assertFalse(BaubleExpandedSlots.tryRegisterType("notAKindTest"));
        assertFalse(BaubleExpandedSlots.tryAssignSlotsUpToMinimum("ring", 3));
        assertFalse(BaubleExpandedSlots.tryAssignSlotOfType("quiver"));
    }
}
