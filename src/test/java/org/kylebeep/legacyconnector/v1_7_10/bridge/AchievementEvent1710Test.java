package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.stats.Achievement;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AchievementEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge asked AchievementEvent before a server player got an achievement; a handler that cancelled it withheld it. */
class AchievementEvent1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Refusing {
        final List<Achievement> asked = new ArrayList<>();

        @SubscribeEvent
        public void achievement(AchievementEvent e) {
            asked.add(e.achievement);
            e.setCanceled(true);
        }
    }

    @Test
    void aCancelledAchievementIsNotEarned() throws Exception {
        var modern = Allocated.of(ServerPlayer.class);
        var player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = modern;
        var achievement = new Achievement("achievement.testmod.first", "first", 0, 0, Items.book, null);
        var listener = new Refusing();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            player.triggerAchievement(achievement);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(achievement), listener.asked);
        assertFalse(Achievements1710.recorded(modern, achievement.statId));
    }

    @Test
    void theGamesAdvancementsStandForItsOldAchievements() {
        assertEquals(List.of(AchievementList.diamonds), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("story/mine_diamond")));
        assertEquals(List.of(), Achievements1710.vanillaOf(ResourceLocation.withDefaultNamespace("husbandry/root")));
        assertEquals(List.of(), Achievements1710.vanillaOf(ResourceLocation.fromNamespaceAndPath("testmod", "story/mine_diamond")));
    }

    /** A field the shim leaves out is declared by the build without a value: mods that read it, or walk the list's fields, got null. */
    @Test
    void theListHasEveryAchievementOfTheGame() throws Exception {
        for (var f : AchievementList.class.getFields()) {
            if (f.getType() == Achievement.class) assertNotNull(f.get(null), f.getName());
        }
        assertEquals("achievement.diamondsToYou", AchievementList.field_150966_x.statId);
        assertEquals(AchievementList.diamonds, AchievementList.field_150966_x.parentAchievement);
    }
}
