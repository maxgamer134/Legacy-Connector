package org.kylebeep.legacyconnector.v1_10_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.EnumRarity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.10.2 a stack of size 0 went on asking its item; since 1.11 it answers as air. The mods of the older versions keep the first. */
class UsedUpStacks1102Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static final class Loud extends Item {
        int damage = -1;

        Loud() {
            setMaxStackSize(3);
        }

        @Override public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }
        @Override public int getMaxItemUseDuration(ItemStack stack) { return 55; }
        @Override public String getItemStackDisplayName(ItemStack stack) { return "Loud"; }
        @Override public void setDamage(ItemStack stack, int damage) { this.damage = damage; }
    }

    @Test
    void theItemIsStillAsked() {
        Loud item = new Loud();
        ItemStack stack = new ItemStack(item, 1, 4);
        stack.setTagCompound(new NBTTagCompound());
        Redirects1102.setStackSize(stack, 0);
        assertEquals(EnumRarity.EPIC, Redirects1102.getRarity(stack));
        assertEquals(55, Redirects1102.getMaxItemUseDuration(stack));
        assertEquals("Loud", Redirects1102.getDisplayName(stack));
        assertEquals(3, Redirects1102.getMaxStackSize(stack));
        assertTrue(Redirects1102.hasTagCompound(stack));
        assertEquals(stack.mcc$rawDamage(), Redirects1102.getMetadata(stack));
        Redirects1102.setItemDamage(stack, 7);
        assertEquals(7, item.damage);
        assertEquals(0, stack.getCount(), "asking does not change it");
    }

    @Test
    void savedDataGivesAllOfTheStack() {
        ItemStack stack = new ItemStack(Items.STICK, 5);
        Redirects1102.deserializeNBT(stack, new ItemStack(Items.APPLE, 2).serializeNBT());
        assertSame(Items.APPLE, stack.getItem());
        assertEquals(2, stack.getCount());
    }
}
