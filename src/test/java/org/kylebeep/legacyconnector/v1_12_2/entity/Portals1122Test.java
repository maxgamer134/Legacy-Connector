package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.Teleporter;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.PortalsForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import testmod1122.Portals1122;

/** The game's own teleporter of 1.12.2 and what an entity remembers of the portal it entered, read from their bytecode. */
class Portals1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Portals1122.Walker arrived(BlocksLevel level) throws ReflectiveOperationException {
        var mob = HostedMob1122.in(Portals1122.Walker.class, level);
        mob.setLocationAndAngles(0.5, 64.0, 0.5, 30.0F, 0.0F);
        Entity.mcc$set$motionX(mob, 0.25);
        Entity.mcc$set$motionZ(mob, 0.5);
        return mob;
    }

    private static WorldServer world(BlocksLevel level) {
        return assertInstanceOf(WorldServer.class, WorldBridge1122.wrap(level));
    }

    private static void at(Entity mob, double x, double y, double z, float yaw, double motionX, double motionZ) {
        assertArrayEquals(new double[] {x, y, z}, new double[] {Entity.mcc$get$posX(mob), Entity.mcc$get$posY(mob), Entity.mcc$get$posZ(mob)}, 1.0E-6);
        assertEquals(0.0F, net.minecraft.util.Mth.degreesDifference(yaw, Entity.mcc$get$rotationYaw(mob)), 1.0E-3F);
        assertEquals(motionX, Entity.mcc$get$motionX(mob), 1.0E-6);
        assertEquals(motionZ, Entity.mcc$get$motionZ(mob), 1.0E-6);
    }

    private static BlocksLevel withPortal() throws ReflectiveOperationException {
        var level = PortalsForTests.nether();
        PortalsForTests.portal(level, new net.minecraft.core.BlockPos(10, 64, 5), Direction.Axis.X);
        return level;
    }

    @Test
    void aPortalAsAPattern() throws ReflectiveOperationException {
        var level = withPortal();
        var pattern = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PORTAL.createPatternHelper(world(level), new BlockPos(10, 65, 5));
        assertEquals(new BlockPos(11, 66, 5), pattern.getFrontTopLeft());
        assertEquals(EnumFacing.SOUTH, pattern.getForwards());
        assertEquals(2, pattern.getWidth());
        assertEquals(3, pattern.getHeight());
        level.put(new net.minecraft.core.BlockPos(10, 64, 6), Blocks.STONE.defaultBlockState());
        pattern = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PORTAL.createPatternHelper(world(level), new BlockPos(10, 65, 5));
        assertEquals(EnumFacing.NORTH, pattern.getForwards(), "the side with more air");
        assertEquals(new BlockPos(10, 66, 5), pattern.getFrontTopLeft());
        pattern = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PORTAL.createPatternHelper(world(level), new BlockPos(0, 65, 0));
        assertEquals(EnumFacing.NORTH, pattern.getForwards());
        assertEquals(1, pattern.getWidth());
    }

    @Test
    void whoEnteredNoneComesOutOfTheMiddle() throws ReflectiveOperationException {
        var level = withPortal();
        var mob = arrived(level);
        var teleporter = new Teleporter(world(level));
        teleporter.placeInPortal(mob, 30.0F);
        at(mob, 11.0, 64.0, 5.5, 30.0F, 0.25, 0.5);
        assertEquals(0, PortalsForTests.builder(level).built);
        teleporter.placeInPortal(arrived(level), 30.0F);
        assertEquals(1, PortalsForTests.places(level).searches, "the second one from there goes where the first went");
    }

    @Test
    void itIsTurnedWithThePortal() throws ReflectiveOperationException {
        var level = withPortal();
        var mob = arrived(level).facing(EnumFacing.EAST);
        assertTrue(new Teleporter(world(level)).placeInExistingPortal(mob, 30.0F));
        at(mob, 11.0, 64.0, 5.5, -60.0F, 0.5, -0.25);
    }

    @Test
    void whereItEnteredIsKeptForTheOtherSide() throws ReflectiveOperationException {
        var level = withPortal();
        var mob = arrived(level);
        mob.setLocationAndAngles(10.25, 64.0, 5.5, 30.0F, 0.0F);
        mob.setPortal(new BlockPos(10, 64, 5));
        assertEquals(0.875, mob.getLastPortalVec().x, 1.0E-6);
        assertEquals(1.0, mob.getLastPortalVec().y, 1.0E-6);
        assertEquals(EnumFacing.SOUTH, mob.getTeleportDirection());
        assertNotNull(HostedMob1122.host(mob).portalProcess, "the game's own journey has begun");
        assertTrue(new Teleporter(world(level)).placeInExistingPortal(mob, 30.0F));
        at(mob, 11.75, 64.0, 5.5, -150.0F, -0.25, -0.5);
    }

    @Test
    void whereThereIsNoneOneIsBuilt() throws ReflectiveOperationException {
        var level = PortalsForTests.nether();
        var mob = arrived(level);
        new Teleporter(world(level)).placeInPortal(mob, 30.0F);
        assertEquals(1, PortalsForTests.builder(level).built);
        assertEquals(70.0, Entity.mcc$get$posY(mob), 1.0E-6);
        PortalsForTests.builder(level).next = null;
        var other = arrived(level);
        new Teleporter(world(level)).placeInPortal(other, 30.0F);
        at(other, 0.5, 64.0, 0.5, 30.0F, 0.25, 0.5);
    }
}
