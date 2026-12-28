package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.IProjectile;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderPearl;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySnowball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.7.10 mod gets for the game's own thrown and burning things: it was an entity of no kind, so no {@code instanceof} held. */
class VanillaThings1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static <T extends net.minecraft.world.entity.Entity> T made(EntityType<T> type) throws ReflectiveOperationException {
        return type.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
    }

    @Test
    void theyAreOfTheirOldClass() throws ReflectiveOperationException {
        assertInstanceOf(EntitySnowball.class, VanillaThings1710.create(made(EntityType.SNOWBALL)));
        assertInstanceOf(EntityEnderPearl.class, VanillaThings1710.create(made(EntityType.ENDER_PEARL)));
        assertInstanceOf(IProjectile.class, VanillaThings1710.create(made(EntityType.EGG)));
        assertInstanceOf(EntityFireball.class, VanillaThings1710.create(made(EntityType.DRAGON_FIREBALL)), "one 1.7.10 did not have");
        var ball = made(EntityType.FIREBALL);
        Entity view = VanillaThings1710.create(ball);
        assertInstanceOf(EntityLargeFireball.class, view);
        assertSame(ball, view.mcc$entity);
    }

    @Test
    void tntHasTheFuseOfTheGames() throws ReflectiveOperationException {
        var tnt = made(EntityType.TNT);
        tnt.setFuse(33);
        var old = (EntityTNTPrimed) VanillaThings1710.create(tnt);
        assertEquals(33, tnt.getFuse(), "looking at it changes nothing");
        assertEquals(33, EntityTNTPrimed.mcc$get$fuse(old));
        EntityTNTPrimed.mcc$set$fuse(old, 7);
        assertEquals(7, tnt.getFuse());
        old.onUpdate();
        assertEquals(7, tnt.getFuse(), "the game counts it down, not the old class as well");
    }

    @Test
    void aFireballsPushIsAlongItsMotion() throws ReflectiveOperationException {
        LargeFireball ball = made(EntityType.FIREBALL);
        ball.accelerationPower = 0.1;
        ball.setDeltaMovement(new Vec3(0.0, 0.0, 2.0));
        var old = (EntityFireball) VanillaThings1710.create(ball);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationZ(old), 1.0E-9);
        assertEquals(0.0, EntityFireball.mcc$get$accelerationX(old), 1.0E-9);
        // sent back, as a shield does
        EntityFireball.mcc$set$accelerationX(old, 0.0);
        EntityFireball.mcc$set$accelerationY(old, 0.0);
        EntityFireball.mcc$set$accelerationZ(old, -0.1);
        assertEquals(-2.0, ball.getDeltaMovement().z, 1.0E-9);
        assertEquals(0.1, ball.accelerationPower, 1.0E-9);
    }

    /** Someone else turned it since the last write: the next write leaves what it has now, not what was written then. */
    @Test
    void aFireballTurnedInBetween() throws ReflectiveOperationException {
        LargeFireball ball = made(EntityType.FIREBALL);
        ball.accelerationPower = 0.1;
        ball.setDeltaMovement(new Vec3(0.0, 0.0, 2.0));
        var old = (EntityFireball) VanillaThings1710.create(ball);
        EntityFireball.mcc$set$accelerationX(old, 0.1);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationZ(old), 1.0E-9);
        ball.setDeltaMovement(new Vec3(0.0, 2.0, 0.0)); // a player's hit
        ball.accelerationPower = 0.1;
        EntityFireball.mcc$set$accelerationX(old, 0.05);
        assertEquals(0.05, EntityFireball.mcc$get$accelerationX(old), 1.0E-9);
        assertEquals(0.1, EntityFireball.mcc$get$accelerationY(old), 1.0E-9);
        assertEquals(0.0, EntityFireball.mcc$get$accelerationZ(old), 1.0E-9);
    }

    @Test
    void theBlueSkull() throws ReflectiveOperationException {
        var skull = made(EntityType.WITHER_SKULL);
        var old = (EntityWitherSkull) VanillaThings1710.create(skull);
        assertFalse(old.isInvulnerable());
        skull.setDangerous(true);
        assertTrue(old.isInvulnerable());
    }
}
