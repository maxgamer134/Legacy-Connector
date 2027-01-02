package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Which 1.12.2 entities are drawn: those the view shows, as 1.12 chose them, not every one in range. */
class EntityView1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A view over everything in front of the camera (positive z). */
    private static final Predicate<AABB> IN_FRONT = box -> box.maxZ > 0;

    static class Mob extends Entity {
        final AxisAlignedBB box;

        Mob(double x, double z, double half) {
            super((World) null);
            box = new AxisAlignedBB(x - half, 64, z - half, x + half, 64 + 2 * half, z + half);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() {
            return box;
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}
    }

    @Test
    void aRenderersOwnTestIsTheOnlyQuestion() {
        var own = new somemod.entity.ModRenders.Always();
        assertFalse(drawn(new somemod.entity.HiddenEntity(), null));
        assertTrue(drawn(new somemod.entity.HiddenEntity(), own));
        assertTrue(EntityView1122.ownTest(own));
        assertFalse(EntityView1122.ownTest(null));
    }

    private static boolean drawn(Entity mob, Render<Entity> renderer) {
        return EntityView1122.inView(mob, renderer, IN_FRONT, 0, 64, 0);
    }

    @Test
    void entitiesBehindTheCameraAreNotDrawn() {
        int drawn = 0;
        for (int i = 0; i < 100; i++) {
            double angle = 2 * Math.PI * (i + 0.5) / 100;
            if (drawn(new Mob(30 * Math.cos(angle), 30 * Math.sin(angle), 0.3), null)) drawn++;
        }
        assertEquals(50, drawn, 2);
    }

    @Test
    void theBoxIsHalfABlockLargerAsIn1122() {
        assertTrue(drawn(new Mob(0, -0.7, 0.3), null));
        assertFalse(drawn(new Mob(0, -0.9, 0.3), null));
    }

    @Test
    void anEntityCanBeDrawnFromEverywhere() {
        var mob = new Mob(0, -30, 0.3);
        mob.ignoreFrustumCheck = true;
        assertTrue(drawn(mob, null));
        assertTrue(drawn(new Mob(0, -30, 40), null)); // a render box of its own
        assertTrue(drawn(new Mob(0, -30, 0.3), new somemod.entity.ModRenders.Always()));
    }
}
