package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** The acceleration a 1.12.2 mod writes into the game's own fireball: the first of the three writes set the other two to 0. */
class Fireballs1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void writingOneLeavesTheOthers() throws ReflectiveOperationException {
        var ball = EntityType.FIREBALL.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
        ball.accelerationPower = 0.1;
        ball.setDeltaMovement(new Vec3(0.0, 0.0, 2.0));
        var old = (EntityFireball) EntityBridge1122.wrap(ball);
        EntityFireball.mcc$set$accelerationX(old, 0.1);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationX(old), 1.0E-9);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationZ(old), 1.0E-9);
        ball.setDeltaMovement(new Vec3(0.0, 2.0, 0.0)); // a player's hit
        ball.accelerationPower = 0.1;
        EntityFireball.mcc$set$accelerationX(old, 0.05);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationY(old), 1.0E-9);
        assertEquals(0.0, EntityFireball.mcc$get$accelerationZ(old), 1.0E-9);
    }
}
