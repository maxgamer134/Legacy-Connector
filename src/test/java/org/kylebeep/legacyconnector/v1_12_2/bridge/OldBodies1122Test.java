package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.SlotItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Answers read from the bytecode of 1.12.2 and its Forge, for methods that did less or something else here. */
class OldBodies1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void onlyTheTargetMayStandForEveryKind() {
        var any = new ItemStack(Items.DYE, 1, OreDictionary.WILDCARD_VALUE);
        var one = new ItemStack(Items.DYE, 1, 4);
        assertTrue(OreDictionary.itemMatches(any, one, false));
        assertFalse(OreDictionary.itemMatches(any, one, true));
        assertFalse(OreDictionary.itemMatches(one, any, false));
        assertTrue(OreDictionary.itemMatches(any, any, true));
    }

    @Test
    void aSlotAsksItsInventoryWhatFits() {
        var picky = new ItemStackHandler(2) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 1;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return ItemStack.EMPTY; // takes everything: only the question above refuses
            }
        };
        assertFalse(new SlotItemHandler(picky, 0, 0, 0).isItemValid(new ItemStack(Items.STICK)));
        assertTrue(new SlotItemHandler(picky, 1, 0, 0).isItemValid(new ItemStack(Items.STICK)));
    }

    @Test
    void aMissingFieldIsTheErrorModsCatch() {
        assertThrows(ReflectionHelper.UnableToAccessFieldException.class, () -> ReflectionHelper.getPrivateValue(Random.class, new Random(), "noSuchField"));
        assertThrows(ReflectionHelper.UnableToFindFieldException.class, () -> ReflectionHelper.findField(Random.class, "noSuchField"));
    }
}
