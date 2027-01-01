package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What mods changed in a chest's list is worked out in the order of the list: by the objects' hashes the same seed gave another chest after a restart. */
class OldChestOrderTest {
    private static final String CATEGORY = "villageBlacksmith";

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void of1710() {
        var expected = new ArrayList<String>();
        for (var c : org.kylebeep.legacyconnector.v1_7_10.bridge.GameChests1710.of(CATEGORY)) expected.add(c.theItemId + " " + c.itemWeight);
        var game = new ArrayList<String>();
        for (var c : legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.getInfo(CATEGORY).mcc$game()) game.add(c.theItemId + " " + c.itemWeight);
        assertEquals(expected, game);
    }

    @Test
    void of189() {
        var expected = new ArrayList<String>();
        for (var c : org.kylebeep.legacyconnector.v1_8_9.bridge.GameChests189.of(CATEGORY)) expected.add(c.theItemId + " " + c.itemWeight);
        var game = new ArrayList<String>();
        for (var c : legacyconnector.v1_12_2.net.minecraftforge.common.ChestGenHooks.getInfo(CATEGORY).mcc$game()) game.add(c.theItemId + " " + c.itemWeight);
        assertEquals(expected, game);
    }
}
