package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.SmallFireball;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The plain fireballs a 1.7.10 mod makes are the game's of today, told and asked in 1.7.10's numbers. */
class PlainFireballs1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        world = World.mcc$wrap(level);
    }

    private EntityLivingBase pig() {
        return (EntityLivingBase) EntityBridge.wrap(EntityType.PIG.create(level));
    }

    /** Saved under the game's own name and read back. */
    private Entity again(Entity shot, String name) {
        var tag = new CompoundTag();
        assertTrue(shot.mcc$entity.saveAsPassenger(tag));
        assertEquals(name, tag.getString("id"));
        return EntityBridge.wrap(EntityType.create(tag, level).orElseThrow());
    }

    /** Shot at a place with a direction: pushed by 0.1 that way, as 1.7.10's constructor sets it. */
    @Test
    void theyFlyTheWayTheModShoots() {
        for (EntityFireball shot : new EntityFireball[] {new EntitySmallFireball(world, 1.5D, 70.0D, -2.5D, 0.0D, 3.0D, 4.0D),
                new EntityLargeFireball(world, 1.5D, 70.0D, -2.5D, 0.0D, 3.0D, 4.0D)}) {
            assertSame(shot instanceof EntityLargeFireball ? LargeFireball.class : SmallFireball.class, shot.mcc$entity.getClass());
            var games = (AbstractHurtingProjectile) shot.mcc$entity;
            assertEquals(1.5D, games.getX());
            assertEquals(70.0D, games.getY());
            assertEquals(-2.5D, games.getZ());
            assertEquals(0.1D, games.accelerationPower, 1.0E-9D);
            assertEquals(0.0D, EntityFireball.mcc$get$accelerationX(shot), 1.0E-9D);
            assertEquals(0.06D, EntityFireball.mcc$get$accelerationY(shot), 1.0E-9D);
            assertEquals(0.08D, EntityFireball.mcc$get$accelerationZ(shot), 1.0E-9D);
        }
    }

    /** Shot by a mob, then aimed by the mod itself, as most do: the shooter gets the credit, the spread of the constructor is gone. */
    @Test
    void theModAimsAfterwards() {
        var pig = pig();
        var shot = new EntitySmallFireball(world, pig, 1.0D, 0.0D, 0.0D);
        assertSame(pig.mcc$entity, ((SmallFireball) shot.mcc$entity).getOwner());
        assertSame(pig, EntityFireball.mcc$get$shootingEntity(shot));
        EntityFireball.mcc$set$accelerationX(shot, 0.0D);
        EntityFireball.mcc$set$accelerationY(shot, 0.0D);
        EntityFireball.mcc$set$accelerationZ(shot, 0.25D);
        var games = (SmallFireball) shot.mcc$entity;
        assertEquals(0.25D, games.accelerationPower, 1.0E-9D);
        assertEquals(0.0D, games.getDeltaMovement().x, 1.0E-9D);
        assertEquals(0.0D, games.getDeltaMovement().y, 1.0E-9D);
        assertTrue(games.getDeltaMovement().z >= 0.25D - 1.0E-9D);
    }

    /** Made without a direction and given a motion only: 1.7.10 pushed it by nothing. */
    @Test
    void oneWithoutAPushHasNone() {
        var shot = new EntityLargeFireball(world);
        Entity.mcc$set$motionX(shot, 0.5D);
        assertEquals(0.0D, EntityFireball.mcc$get$accelerationX(shot));
        assertEquals(0.0D, ((LargeFireball) shot.mcc$entity).accelerationPower);
        var games = EntityType.FIREBALL.create(level);
        EntityBridge.wrap(games);
        assertEquals(0.1D, games.accelerationPower, "looking at the game's own changes nothing");
    }

    /** The strength set before and after spawning; the mod keeps its object, and the world saves it. */
    @Test
    void theStrengthAndTheWorld() {
        var shot = new EntityLargeFireball(world, 0.5D, 70.0D, 0.5D, 0.0D, 0.0D, 1.0D);
        assertEquals(1, EntityLargeFireball.mcc$get$field_92057_e(shot));
        EntityLargeFireball.mcc$set$field_92057_e(shot, 3);
        assertTrue(world.spawnEntityInWorld(shot));
        assertEquals(java.util.List.of(shot.mcc$entity), level.entities);
        assertSame(shot, EntityBridge.wrap(shot.mcc$entity));
        assertEquals(3, EntityLargeFireball.mcc$get$field_92057_e((EntityLargeFireball) again(shot, "minecraft:fireball")));
        EntityLargeFireball.mcc$set$field_92057_e(shot, 5);
        assertEquals(5, EntityLargeFireball.mcc$get$field_92057_e((EntityLargeFireball) again(shot, "minecraft:fireball")));
        again(new EntitySmallFireball(world, 0.5D, 70.0D, 0.5D, 0.0D, 0.0D, 1.0D), "minecraft:small_fireball");
    }
}
