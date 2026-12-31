package org.kylebeep.legacyconnector.v1_10_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Stacks of size 0 a 1.10 mod keeps as templates: the drawer that is being filled holds one, sets its size to 0 and compares with it. */
class KeptStacks1102Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static ItemStack stick(int size) {
        return new ItemStack(Item.getByNameOrId("minecraft:stick"), size, 0);
    }

    @Test
    void aDrawerIsFilledThroughItsTemplate() {
        ItemStack held = stick(5);
        ItemStack template = Redirects1102.copy(held);
        Redirects1102.setStackSize(template, 0);
        template = Redirects1102.own(template);
        assertSame(held.getItem(), Redirects1102.getItem(template));
        assertTrue(Redirects1102.isItemEqual(template, held));
        assertTrue(Redirects1102.isItemEqual(held, template));
        assertTrue(Redirects1102.areItemsEqual(held, template));
        assertFalse(Redirects1102.areItemsEqual(null, template));
        assertFalse(Redirects1102.areItemStacksEqual(held, template));
        assertTrue(Redirects1102.areItemStacksEqual(stick(0), template));
        Redirects1102.setStackSize(template, Redirects1102.getStackSize(template) + 5);
        assertEquals(5, template.getCount());
        assertTrue(Redirects1102.areItemStacksEqual(held, template));
    }

    /** Mods asked the list for null to see whether a stack is enchanted; the shim's own callers keep 1.12.2's empty list. */
    @Test
    void aStackWithoutATagHasNoEnchantmentList() {
        ItemStack plain = stick(1);
        assertNull(Redirects1102.getEnchantmentTagList(plain));
        assertEquals(0, plain.getEnchantmentTagList().tagCount());
        plain.setTagCompound(new NBTTagCompound());
        plain.getTagCompound().setInteger("a", 1);
        assertEquals(0, Redirects1102.getEnchantmentTagList(plain).tagCount());
    }

    /** 1.12.2 copies the fields as they are, whatever the size. */
    @Test
    void aUsedUpStackIsCopiedWithItsItem() {
        ItemStack used = stick(1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("a", 1);
        used.setTagCompound(tag);
        used.shrink(1);
        ItemStack copy = used.copy();
        assertNotSame(ItemStack.EMPTY, copy);
        assertTrue(copy.isEmpty());
        copy.setCount(2);
        assertEquals(2, copy.getCount());
        assertSame(stick(1).getItem(), copy.getItem());
        assertEquals(1, copy.getTagCompound().getInteger("a"));
        assertSame(ItemStack.EMPTY, ItemStack.EMPTY.copy());
    }

    @Test
    void aSizeBelowZeroIsRemembered() {
        ItemStack stack = stick(2);
        Redirects1102.setStackSize(stack, Redirects1102.getStackSize(stack) - 3);
        assertEquals(-1, Redirects1102.getStackSize(stack));
        Redirects1102.setStackSize(stack, Redirects1102.getStackSize(stack) + 3);
        assertEquals(2, stack.getCount());
    }

    @Test
    void noItemIsNull() {
        assertNull(Redirects1102.noAir(new ItemStack((Item) null).getItem()));
        assertNull(Redirects1102.noAir(Item.getItemById(0)));
        assertNull(Redirects1102.own(ItemStack.EMPTY));
        assertFalse(Redirects1102.isItemEqual(stick(1), null));
        assertTrue(Redirects1102.areItemsEqual(null, null));
    }

    /** 1.11 and later say air for a used-up stack; 1.10.2 and before named the item whatever the size. */
    @Test
    void aUsedUpStackNamesItsItemOnlyUpTo1102() {
        ItemStack used = stick(0);
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Items.AIR, used.getItem());
        assertSame(stick(1).getItem(), Redirects1102.getItem(used));
        assertNull(Redirects1102.getItem(ItemStack.EMPTY));
    }

    @Test
    void aStackOfSizeZeroIsReadFromItsTag() {
        NBTTagCompound tag = Redirects1102.own(stick(0)).writeToNBT(new NBTTagCompound());
        ItemStack read = Redirects1102.loadItemStackFromNBT(tag);
        assertSame(stick(1).getItem(), Redirects1102.getItem(read));
        assertEquals(0, Redirects1102.getStackSize(read));
        assertSame(stick(1).getItem(), Redirects1102.getItem(Redirects1102.loadItemStackFromNBT(tag)));
        assertNull(Redirects1102.loadItemStackFromNBT(new NBTTagCompound()));
        assertNull(Redirects1102.loadItemStackFromNBT(new NBTTagCompound()));
    }

    @Test
    void wearIsIgnoredBetweenKeptStacks() {
        Item sword = Item.getByNameOrId("minecraft:iron_sword");
        ItemStack kept = new ItemStack(sword, 0, 0);
        assertTrue(Redirects1102.isItemEqualIgnoreDurability(kept, new ItemStack(sword, 1, 7)));
        assertFalse(Redirects1102.isItemEqualIgnoreDurability(kept, stick(1)));
        assertTrue(Redirects1102.areItemsEqualIgnoreDurability(null, null));
        assertFalse(Redirects1102.areItemsEqualIgnoreDurability(kept, null));
    }

    /** Up to 1.10.2 the item alone says whether a stack wears; 1.12.2 asks for the size first. */
    @Test
    void aUsedUpStackStillWearsOnlyUpTo1102() {
        Item sword = Item.getByNameOrId("minecraft:iron_sword");
        ItemStack used = new ItemStack(sword, 0, 7);
        assertFalse(used.isItemStackDamageable());
        assertTrue(Redirects1102.isItemStackDamageable(used));
        assertTrue(Redirects1102.isItemDamaged(used));
        assertFalse(Redirects1102.isItemDamaged(new ItemStack(sword, 0, 0)));
        assertTrue(Redirects1102.isItemDamaged(new ItemStack(sword, 1, 7)));
        assertFalse(Redirects1102.isItemStackDamageable(stick(0)));
        assertFalse(Redirects1102.isItemStackDamageable(ItemStack.EMPTY));
        used.setTagCompound(new NBTTagCompound());
        used.getTagCompound().setBoolean("Unbreakable", true);
        assertFalse(Redirects1102.isItemStackDamageable(used));
    }
}
