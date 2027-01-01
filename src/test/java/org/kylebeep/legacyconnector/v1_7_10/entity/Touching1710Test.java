package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Two mobs of mods that touch, and what a mob sees. */
class Touching1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    public static class Light extends EntityLiving {
        public Light(World world) {
            super(world);
        }
    }

    /** A statue: nothing moves it. */
    public static class Heavy extends EntityLiving {
        double asked;

        public Heavy(World world) {
            super(world);
        }

        @Override
        public void addVelocity(double x, double y, double z) {
            asked += x;
        }
    }

    /** It sees nothing, and counts how often it is asked. */
    public static class Blind extends EntityLiving {
        int looks;

        public Blind(World world) {
            super(world);
        }

        @Override
        public boolean canEntityBeSeen(Entity other) {
            looks++;
            return false;
        }
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of()).withWorldData();
    }

    @Test
    void aMobThatTakesNoPushStays() throws ReflectiveOperationException {
        var level = level();
        var heavy = HostedMob1710.in(Heavy.class, level);
        var light = HostedMob1710.in(Light.class, level);
        heavy.mcc$entity.setPos(0.0D, 64.0D, 0.0D);
        light.mcc$entity.setPos(0.25D, 64.0D, 0.0D);
        heavy.applyEntityCollision(light);
        light.applyEntityCollision(heavy);
        assertEquals(-0.05D, heavy.asked, 1.0E-7D, "asked both times");
        assertEquals(0.0D, heavy.mcc$entity.getDeltaMovement().x, 1.0E-7D);
        assertEquals(0.05D, light.mcc$entity.getDeltaMovement().x, 1.0E-7D);
    }

    @Test
    void aMobsOwnEyesAreAskedOnceATick() throws ReflectiveOperationException {
        var level = level();
        var blind = HostedMob1710.in(Blind.class, level);
        var light = HostedMob1710.in(Light.class, level);
        assertEquals(false, blind.getEntitySenses().canSee(light));
        assertEquals(false, blind.getEntitySenses().canSee(light));
        assertEquals(1, blind.looks);
        blind.mcc$entity.tickCount++;
        blind.getEntitySenses().canSee(light);
        assertEquals(2, blind.looks);
    }
}
