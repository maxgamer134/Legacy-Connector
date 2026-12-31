package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The slot numbers items were ticked with up to 1.20.1: each list of the inventory from 0. */
class CompartmentSlotsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void armourAndOffhandCountFromNought() throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()));
        var inventory = player.getInventory();
        inventory.selected = 2;
        for (int slot = 0; slot < 41; slot++) {
            var stack = new ItemStack(Items.STICK);
            inventory.setItem(slot, stack);
            int old = slot < 36 ? slot : slot < 40 ? slot - 36 : 0;
            assertEquals(old, CompartmentSlots.slot(stack, player, slot));
            // the leggings' slot is number 2 as well: the old game called them selected then
            assertEquals(slot < 36 ? slot == 2 : old == 2, CompartmentSlots.selected(stack, player, slot, slot == 2));
            // a super call passes the old number on
            if (slot >= 36) {
                assertEquals(old, CompartmentSlots.slot(stack, player, old));
                assertTrue(CompartmentSlots.selected(stack, player, old, true));
                assertFalse(CompartmentSlots.selected(stack, player, old, false));
            }
        }
        // a number of another list (a bag's, an accessory's) is not touched
        assertEquals(37, CompartmentSlots.slot(new ItemStack(Items.STICK), player, 37));
        assertEquals(90, CompartmentSlots.slot(new ItemStack(Items.STICK), player, 90));
        assertEquals(37, CompartmentSlots.slot(new ItemStack(Items.STICK), null, 37));
    }
}
