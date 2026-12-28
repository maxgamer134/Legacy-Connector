package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.junit.jupiter.api.Test;

/** A switch over banner patterns: each vanilla pattern has its own index inside the table, another pattern one behind them. */
class BannerOrdinal1165Test {
    @Test
    void indicesAreDistinctAndFollowTheVanillaList() {
        BannerPattern[] vanilla = Banners1165.builtIn();
        assertTrue(vanilla.length >= 41);
        for (int i = 0; i < vanilla.length; i++) {
            assertEquals(i, Banners1165.ordinal(vanilla[i]));
            assertEquals(i, Banners1165.ordinal(new BannerPattern(vanilla[i].assetId(), "another key")));
        }
        int own = Banners1165.ordinal(new BannerPattern(Identifier.fromNamespaceAndPath("testmod", "own"), "x"));
        assertEquals(vanilla.length, own);
        int[] table = new int[vanilla.length];
        table[vanilla.length - 1] = 7;
        assertEquals(7, org.kylebeep.legacyconnector.v1_20_1.migrate.SwitchTables1201.at(table, vanilla.length - 1));
        assertEquals(0, org.kylebeep.legacyconnector.v1_20_1.migrate.SwitchTables1201.at(table, own), "not in the table: the default branch");
    }
}
