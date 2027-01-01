package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Vehicles1710;

/** The plain boat a 1.7.10 mod makes is the game's boat of today, told and asked in 1.7.10's numbers. */
class PlainBoat1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        world = World.mcc$wrap(level);
    }

    /** 1.7.10: the box starts at the y given to the constructor, posY lies 0.3 above it, and the boat stands still. */
    @Test
    void itIsTodaysBoatAtTheOldHeight() {
        var boat = new EntityBoat(world, 10.5D, 64.0D, -3.5D);
        assertSame(Boat.class, boat.mcc$entity.getClass());
        assertEquals(new Vec3(10.5D, 64.0D, -3.5D), boat.mcc$entity.position());
        assertEquals(64.3D, Entity.mcc$get$posY(boat), 1.0E-6D);
        assertEquals(Vec3.ZERO, boat.mcc$entity.getDeltaMovement());
        boat.setPosition(1.0D, 70.0D + boat.yOffset, 2.0D);
        assertEquals(70.0D, boat.mcc$entity.getY(), 1.0E-6D);
        boat.setLocationAndAngles(1.0D, 71.0D, 2.0D, 0.0F, 0.0F);
        assertEquals(71.0D, boat.mcc$entity.getY(), 1.0E-6D);
    }

    /** 1.7.10's boat heads 90 degrees to the right of its yaw: a mod writes the rider's yaw minus 90, and today's boat then points where the rider looks. */
    @Test
    void itPointsWhereTheOldBoatDid() {
        var boat = new EntityBoat(world, 0.0D, 64.0D, 0.0D);
        Entity.mcc$set$rotationYaw(boat, 30.0F - 90.0F);
        Entity.mcc$set$prevRotationYaw(boat, 20.0F - 90.0F);
        assertEquals(30.0F, boat.mcc$entity.getYRot());
        assertEquals(20.0F, boat.mcc$entity.yRotO);
        assertEquals(-60.0F, Entity.mcc$get$rotationYaw(boat));
        assertEquals(-70.0F, Entity.mcc$get$prevRotationYaw(boat));
        boat.setLocationAndAngles(0.0D, 64.0D, 0.0D, 90.0F, 0.0F);
        assertEquals(180.0F, boat.mcc$entity.getYRot());
        boat.setPositionAndRotation(0.0D, 64.3D, 0.0D, 0.0F, 0.0F);
        assertEquals(90.0F, boat.mcc$entity.getYRot());
        assertEquals(0.0F, Entity.mcc$get$rotationYaw(boat));
    }

    /** Spawned with what the mod set before, and boarded at once; the mod keeps its object and asks it afterwards. */
    @Test
    void theModKeepsItsBoat() {
        var boat = new EntityBoat(world, 0.5D, 64.0D, 0.5D);
        Entity.mcc$set$rotationYaw(boat, 45.0F);
        Entity.mcc$set$motionX(boat, 0.25D);
        assertTrue(world.spawnEntityInWorld(boat));
        assertEquals(java.util.List.of(boat.mcc$entity), level.entities);
        assertSame(boat, EntityBridge.wrap(boat.mcc$entity));
        assertEquals(135.0F, boat.mcc$entity.getYRot());
        assertEquals(new Vec3(0.25D, 0.0D, 0.0D), boat.mcc$entity.getDeltaMovement());

        var pig = EntityBridge.wrap(EntityType.PIG.create(level));
        pig.setPosition(0.5D, 64.0D, 0.5D);
        pig.mountEntity(boat);
        assertSame(boat.mcc$entity, pig.mcc$entity.getVehicle());
        assertSame(pig, Entity.mcc$get$riddenByEntity(boat));
        assertSame(boat, Entity.mcc$get$ridingEntity(pig));

        boat.mcc$entity.setPos(5.0D, 65.0D, 6.0D);
        assertEquals(5.0D, Entity.mcc$get$posX(boat));
        assertEquals(65.3D, Entity.mcc$get$posY(boat), 1.0E-6D);
        boat.setDamageTaken(12.0F);
        assertEquals(12.0F, ((Boat) boat.mcc$entity).getDamage());
        assertFalse(Entity.mcc$get$isDead(boat));
        boat.setDead();
        assertTrue(boat.mcc$entity.isRemoved());
        assertTrue(Entity.mcc$get$isDead(boat));
    }

    /** The boat of a player, or the same boat after the world was loaded again, answers in the same numbers as the one the mod made. */
    @Test
    void anyBoatOfTheGameAnswersTheSame() {
        var modern = EntityType.BOAT.create(level);
        modern.moveTo(3.0D, 64.0D, 4.0D, 120.0F, 0.0F);
        var boat = (EntityBoat) EntityBridge.wrap(modern);
        assertEquals(64.3D, Entity.mcc$get$posY(boat), 1.0E-6D);
        assertEquals(30.0F, Entity.mcc$get$rotationYaw(boat));
        assertEquals(64.0D, Entity.mcc$get$posY(boat) + boat.getMountedYOffset(), 1.0E-6D);
    }

    /** It is saved with the world now: the fallback type it had before never was. */
    @Test
    void itIsSaved() {
        assertTrue(new EntityBoat(world, 0.0D, 64.0D, 0.0D).mcc$entity.getType().canSerialize());
    }

    /** A mod's own boat stays the mod's: its host, its height, its yaw. */
    @Test
    void aModsOwnBoatStaysItsOwn() throws ReflectiveOperationException {
        var host = HostedThing1710.in(Vehicles1710.Raft.class, level, EntityType.BOAT);
        var raft = EntityBridge.wrap(host);
        assertNotSame(Boat.class, host.getClass());
        assertSame(Vehicles1710.Raft.class, raft.getClass());
        Entity.mcc$set$rotationYaw(raft, 30.0F);
        assertEquals(30.0F, host.getYRot());
        raft.setPosition(0.0D, 64.3D, 0.0D);
        assertEquals(64.0D, host.getY(), 1.0E-6D);
        assertEquals(-0.3D, raft.getMountedYOffset(), 1.0E-6D);
    }
}
