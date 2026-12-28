package org.kylebeep.legacyconnector.v1_11_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.stats.Achievement;
import legacyconnector.v1_12_2.net.minecraft.stats.AchievementList;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AchievementEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710;

/** Forge 1.8 to 1.11.2 asked AchievementEvent before a server player got an achievement; a handler that cancelled it withheld it. */
class AchievementEvent1112Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Refusing {
        final List<Achievement> asked = new ArrayList<>();

        @SubscribeEvent
        public void achievement(AchievementEvent e) {
            assertSame(e.achievement, e.getAchievement());
            asked.add(e.getAchievement());
            e.setCanceled(true);
        }
    }

    @Test
    void aCancelledAchievementIsNotEarned() throws Exception {
        var modern = Allocated.of(ServerPlayer.class);
        var player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = modern;
        var achievement = new Achievement("achievement.testmod.first1112", "first", 0, 0, Items.BOOK, null);
        var listener = new Refusing();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            player.addStat(achievement);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(achievement), listener.asked);
        assertFalse(Achievements1710.recorded(modern, achievement.statId));
    }

    @Test
    void theGamesAdvancementsStandForItsOldAchievements() {
        assertEquals(List.of(AchievementList.DIAMONDS), Achievements1112.vanillaOf(Identifier.withDefaultNamespace("story/mine_diamond")));
        assertEquals(List.of(), Achievements1112.vanillaOf(Identifier.fromNamespaceAndPath("testmod", "story/mine_diamond")));
    }
}
