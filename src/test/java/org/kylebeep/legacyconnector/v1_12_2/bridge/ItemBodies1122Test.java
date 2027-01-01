package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_12_2.net.minecraft.init.Enchantments;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.EnumRarity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Answers of 1.12.2's items read from their bytecode: {@code Item.getRarity}, {@code EnchantmentHelper.getEnchantmentLevel}. */
class ItemBodies1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    private static ItemStack with(Item item, String list) {
        var stack = new ItemStack(item);
        var entry = new NBTTagCompound();
        entry.setShort("id", (short) 34);
        entry.setShort("lvl", (short) 3);
        var entries = new NBTTagList();
        entries.appendTag(entry);
        var tag = new NBTTagCompound();
        tag.setTag(list, entries);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void anEnchantedItemIsRare() {
        assertEquals(EnumRarity.COMMON, new Item().getRarity(new ItemStack(Items.IRON_SWORD)));
        assertEquals(EnumRarity.RARE, new Item().getRarity(with(Items.IRON_SWORD, "ench")));
    }

    @Test
    void whatABookStoresIsNotOnIt() {
        assertEquals(0, EnchantmentHelper.getEnchantmentLevel(Enchantments.UNBREAKING, with(Items.ENCHANTED_BOOK, "StoredEnchantments")));
        assertEquals(3, EnchantmentHelper.getEnchantmentLevel(Enchantments.UNBREAKING, with(Items.IRON_SWORD, "ench")));
        assertEquals(3, (int) EnchantmentHelper.getEnchantments(with(Items.ENCHANTED_BOOK, "StoredEnchantments")).get(Enchantments.UNBREAKING));
    }
}
