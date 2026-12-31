package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Entity.applyEntityCollision} of 1.7.10 and 1.12.2, worked out by hand from their bytecode. */
class OldPushTest {
    private Entity crate;
    private Entity cow;

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        crate = EntityType.MARKER.create(level); // like a mod's plain entity it is none the present game pushes
        cow = EntityType.COW.create(level);
        crate.setPos(0.0D, 64.0D, 0.0D);
        crate.noPhysics = false;
        cow.setPos(0.25D, 64.0D, 0.0D);
    }

    private void moved(double crateX, double cowX) {
        assertEquals(crateX, crate.getDeltaMovement().x, 1.0E-7D);
        assertEquals(cowX, cow.getDeltaMovement().x, 1.0E-7D);
        crate.setDeltaMovement(Vec3.ZERO);
        cow.setDeltaMovement(Vec3.ZERO);
    }

    @Test
    void bothMoveApart() {
        // a quarter of a block: its root is 0.5, 0.25 / 0.5 = 0.5, times 1 / 0.5 capped at 1, times 0.05
        for (boolean since19 : new boolean[] {false, true}) {
            LegacyMobRules.collide(crate, cow, 0.0F, since19);
            moved(-0.025D, 0.025D);
            LegacyMobRules.collide(crate, cow, 0.5F, since19);
            moved(-0.0125D, 0.0125D);
        }
        cow.setPos(4.0D, 64.0D, 0.0D);
        LegacyMobRules.collide(crate, cow, 0.0F, false);
        moved(-0.05D, 0.05D); // 4 / 2 = 2, times 1 / 2
        cow.setPos(0.005D, 64.0D, 0.0D);
        LegacyMobRules.collide(crate, cow, 0.0F, false);
        moved(0.0D, 0.0D);
    }

    @Test
    void passingThroughBlocksCountsSince19() {
        crate.noPhysics = true;
        LegacyMobRules.collide(crate, cow, 0.0F, true);
        moved(0.0D, 0.0D);
        LegacyMobRules.collide(crate, cow, 0.0F, false);
        moved(-0.025D, 0.025D);
    }
}
