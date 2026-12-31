package org.kylebeep.legacyconnector.v1_12_2.item;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemDoor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** 1.12.2's ItemDoor.placeDoor and EntityLiving.getSlotForItemStack. */
class DoorsAndShields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void theHingeFollowsTheNeighbours() {
        assertTrue(ItemDoor.mcc$rightHinge(false, 0, 0, true, false), "a door on the left");
        assertFalse(ItemDoor.mcc$rightHinge(true, 0, 0, false, true), "a door on the right");
        assertTrue(ItemDoor.mcc$rightHinge(false, 0, 1, false, false));
        assertFalse(ItemDoor.mcc$rightHinge(true, 1, 0, false, false));
        assertTrue(ItemDoor.mcc$rightHinge(false, 0, 2, false, true), "solid blocks on the right are asked first");
        assertTrue(ItemDoor.mcc$rightHinge(true, 1, 1, true, true));
        assertFalse(ItemDoor.mcc$rightHinge(false, 1, 1, true, true));
    }

    public static class Buckler extends Item {
        @Override
        public boolean isShield(ItemStack stack, EntityLivingBase entity) {
            return true;
        }
    }

    @Test
    void aModsShieldGoesIntoTheOffHand() {
        assertSame(EntityEquipmentSlot.OFFHAND, EntityLiving.getSlotForItemStack(new ItemStack(new Buckler())));
    }
}
