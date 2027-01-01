package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the constructor of EntityDragon sets in 1.7.10, for a mod's dragon built on it: drawn wherever the player looks, through walls, not burnt, at full health. */
class DragonOfAMod1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    public static class Boss extends EntityDragon {
        public Boss(World world) {
            super(world);
        }
    }

    @Test
    void itHasWhatTheGamesConstructorGaveIt() throws Exception {
        var boss = HostedMob1710.of(Boss.class);
        assertTrue(boss.mcc$entity.noCulling, "ignoreFrustumCheck");
        assertTrue(boss.mcc$entity.noPhysics, "noClip");
        assertTrue(boss.isImmuneToFire);
        assertEquals(boss.getMaxHealth(), boss.getHealth());
    }
}
