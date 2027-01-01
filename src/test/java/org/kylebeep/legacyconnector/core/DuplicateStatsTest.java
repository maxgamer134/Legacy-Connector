package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Both games threw for a statistic whose id is taken, and kept the first. */
class DuplicateStatsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void of1122() {
        var name = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("x");
        var first = new legacyconnector.v1_12_2.net.minecraft.stats.StatBase("stat.lctest.twice", name);
        assertSame(first, first.registerStat());
        var second = new legacyconnector.v1_12_2.net.minecraft.stats.StatBase("stat.lctest.twice", name);
        var thrown = assertThrows(RuntimeException.class, second::registerStat);
        assertTrue(thrown.getMessage().startsWith("Duplicate stat id: \"") && thrown.getMessage().endsWith("at id stat.lctest.twice"), thrown.getMessage());
        assertSame(first, legacyconnector.v1_12_2.net.minecraft.stats.StatList.getOneShotStat("stat.lctest.twice"));
        assertEquals(1, legacyconnector.v1_12_2.net.minecraft.stats.StatList.ALL_STATS.stream().filter(s -> s.statId.equals("stat.lctest.twice")).count());
    }

    /** The layer makes an entity's egg entry anew when it is asked for. */
    @Test
    void anEntitysStatisticsAreTheSameEachTime() {
        var pig = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "pig");
        var one = new legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo(pig, 0, 0);
        var two = new legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo(pig, 0, 0);
        assertSame(one.killEntityStat, two.killEntityStat);
        assertSame(one.entityKilledByStat, two.entityKilledByStat);
    }

    @Test
    void of1710() {
        var name = new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText("x");
        var first = new legacyconnector.v1_7_10.net.minecraft.stats.StatBase("stat.lctest.twice", name);
        assertSame(first, first.registerStat());
        var second = new legacyconnector.v1_7_10.net.minecraft.stats.StatBase("stat.lctest.twice", name);
        var thrown = assertThrows(RuntimeException.class, second::registerStat);
        assertTrue(thrown.getMessage().endsWith("at id stat.lctest.twice"), thrown.getMessage());
        assertEquals(1, legacyconnector.v1_7_10.net.minecraft.stats.StatList.allStats.stream()
                .filter(s -> ((legacyconnector.v1_7_10.net.minecraft.stats.StatBase) s).statId.equals("stat.lctest.twice")).count());
    }
}
