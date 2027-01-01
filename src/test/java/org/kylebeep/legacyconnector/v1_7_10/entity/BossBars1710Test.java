package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.IBossDisplayData;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import org.junit.jupiter.api.Test;

/** 1.7.10 has one boss bar, set by a boss's renderer (its only callers are RenderDragon and RenderWither); IBossDisplayData alone shows nothing. */
class BossBars1710Test {
    @Test
    void theServerMakesNoBarForAMob() {
        for (Class<?> c = LegacyMobHost.class; c != net.minecraft.world.entity.Entity.class; c = c.getSuperclass()) {
            assertTrue(Arrays.stream(c.getDeclaredFields()).noneMatch(f -> net.minecraft.world.BossEvent.class.isAssignableFrom(f.getType())), c.getName());
        }
    }

    @Test
    void aRendererThatAsksSetsTheBar() {
        var boss = new IBossDisplayData() {
            @Override
            public float getMaxHealth() {
                return 80;
            }

            @Override
            public float getHealth() {
                return 20;
            }

            @Override
            public IChatComponent getFormattedCommandSenderName() {
                return new ChatComponentText("Colossus");
            }
        };
        BossStatus.statusBarTime = 0;
        try {
            BossStatus.setBossStatus(boss, false);
            assertEquals(100, BossStatus.statusBarTime);
            assertEquals(0.25F, BossStatus.healthScale);
            assertTrue(BossStatus.bossName.contains("Colossus"));
        } finally {
            BossStatus.statusBarTime = 0;
        }
    }
}
