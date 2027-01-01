package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** OreDictionary.itemMatches: only the target's wildcard counts, and only when the match is not strict (read from Forge 1.12.2). */
class WildcardMatch1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemStack sword(int damage) {
        return new ItemStack(Items.IRON_SWORD, 1, damage);
    }

    @Test
    void onlyTheTargetsWildcardCounts() {
        ItemStack any = sword(OreDictionary.WILDCARD_VALUE);
        assertTrue(OreDictionary.itemMatches(any, sword(3), false));
        assertTrue(OreDictionary.itemMatches(any, any, true));
        assertTrue(OreDictionary.itemMatches(sword(3), sword(3), true));
        assertFalse(OreDictionary.itemMatches(sword(3), sword(4), false));
        assertFalse(OreDictionary.itemMatches(any, sword(3), true), "strict: a wildcard target takes only itself");
        assertFalse(OreDictionary.itemMatches(sword(3), any, false), "a wildcard input is no concrete one");
    }
}
