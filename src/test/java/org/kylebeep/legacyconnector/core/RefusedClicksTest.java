package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the server does with a click whose item or tool a handler of an old mod refused. */
class RefusedClicksTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aRefusedToolIsRememberedForThatClickOnly() {
        Object click = new Object(), another = new Object();
        LeftClicks.refuseTool(click);
        assertTrue(LeftClicks.toolRefused(click));
        assertFalse(LeftClicks.toolRefused(another));
    }

    @Test
    void theClientIsToldWhatThePlayerStillHolds() {
        var inventory = new Inventory(null);
        inventory.selected = 3;
        inventory.items.set(3, new ItemStack(Items.STONE, 12));
        inventory.offhand.set(0, new ItemStack(Items.TORCH, 5));
        var main = BlockClickOnce.held(inventory, InteractionHand.MAIN_HAND);
        assertEquals(-2, main.getContainerId(), "the player's own inventory, whatever window is open");
        assertEquals(3, main.getSlot());
        assertEquals(12, main.getItem().getCount());
        var off = BlockClickOnce.held(inventory, InteractionHand.OFF_HAND);
        assertEquals(Inventory.SLOT_OFFHAND, off.getSlot());
        assertTrue(off.getItem().is(Items.TORCH));
    }
}
