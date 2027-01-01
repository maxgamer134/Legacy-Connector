package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.MobRules1122;
import testmod1122.Things1122;

/** What a mod's boat, crystal, frame, arrow, falling block and guardian inherit from 1.12.2's classes (read from their bytecode). */
class Things1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aBoatSeatsTwo() throws ReflectiveOperationException {
        var boat = HostedMob1122.of(Things1122.Boat.class);
        var rider = HostedMob1122.of(MobRules1122.Traveller.class);
        assertEquals(Boolean.TRUE, HostForwards1122.canFit(boat, HostedMob1122.host(rider)), "the host asks the game's class");
        assertNull(HostForwards1122.canFit(rider, HostedMob1122.host(boat)), "a mob has no rule of its own");
        assertNull(boat.getControllingPassenger());
    }

    @Test
    void aBoatRocksElevenfold() throws ReflectiveOperationException {
        var boat = HostedMob1122.of(Things1122.Boat.class);
        boat.setDamageTaken(2.0F);
        boat.setForwardDirection(1);
        boat.performHurtAnimation();
        assertEquals(-1, boat.getForwardDirection());
        assertEquals(10, boat.getTimeSinceHit());
        assertEquals(22.0F, boat.getDamageTaken());
    }

    @Test
    void aCrystalKeepsItsBeamAndItsFoot() throws ReflectiveOperationException {
        var crystal = HostedMob1122.of(Things1122.Crystal.class);
        assertNull(crystal.getBeamTarget());
        assertTrue(crystal.shouldShowBottom());
        crystal.setBeamTarget(new BlockPos(1, 2, 3));
        crystal.setShowBottom(false);
        assertEquals(new BlockPos(1, 2, 3), crystal.getBeamTarget());
        assertFalse(crystal.shouldShowBottom());
        assertTrue(crystal.isInRangeToRenderDist(1.0E12), "a beam is seen from anywhere");
        crystal.setBeamTarget(null);
        assertFalse(crystal.isInRangeToRenderDist(1.0E12));
        assertEquals(2, crystal.getDataManager().getAll().size(), "the clients are told");
    }

    @Test
    void anArrowTellsItsColour() throws ReflectiveOperationException {
        var arrow = HostedMob1122.of(Things1122.Arrow.class);
        assertEquals(-1, arrow.getColor());
        arrow.addEffect(new PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.POISON, 100));
        assertNotEquals(-1, arrow.getColor());
        int color = arrow.getColor();
        assertTrue(arrow.getDataManager().getAll().stream().anyMatch(e -> Integer.valueOf(color).equals(e.getValue())));
    }

    @Test
    void aFrameTellsWhatItShows() throws ReflectiveOperationException {
        // the item tells the comparators beside the frame, which asks whose thread this is
        var frame = HostedMob1122.in(Things1122.Frame.class, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withServer().withWorldData());
        frame.setDisplayedItem(new ItemStack(Items.STICK, 5));
        frame.setItemRotation(9);
        assertEquals(1, frame.getDisplayedItem().getCount());
        assertSame(frame, frame.getDisplayedItem().getItemFrame());
        assertEquals(1, frame.getRotation());
        assertTrue(frame.getDataManager().getAll().stream().anyMatch(e -> e.getValue() instanceof ItemStack s && s.getItem() == Items.STICK));
    }

    @Test
    void aTurnedFrameHangsOnTheTurnedSide() throws ReflectiveOperationException {
        var frame = HostedMob1122.of(Things1122.Frame.class);
        Things1122.Frame.mcc$set$facingDirection(frame, EnumFacing.NORTH);
        Things1122.Frame.mcc$set$rotationYaw(frame, 0.0F);
        assertEquals(270.0F, frame.getRotatedYaw(Rotation.CLOCKWISE_90));
        assertEquals(EnumFacing.EAST, Things1122.Frame.mcc$get$facingDirection(frame));
        assertEquals(90.0F, frame.getRotatedYaw(Rotation.COUNTERCLOCKWISE_90));
        assertEquals(EnumFacing.NORTH, Things1122.Frame.mcc$get$facingDirection(frame));
        frame.getMirroredYaw(Mirror.LEFT_RIGHT);
        assertEquals(EnumFacing.SOUTH, Things1122.Frame.mcc$get$facingDirection(frame));
    }

    @Test
    void aFallingBlockIsNoTarget() throws ReflectiveOperationException {
        var falling = HostedMob1122.of(Things1122.Falling.class);
        assertEquals(Boolean.FALSE, HostForwards1122.attackable(falling));
        assertFalse(falling.canRenderOnFire());
    }

    @Test
    void aGuardiansSmallRules() throws ReflectiveOperationException {
        var guardian = HostedMob1122.of(MobRules1122.Guardian.class);
        assertEquals(160, guardian.getTalkInterval());
        assertEquals(180, guardian.getVerticalFaceSpeed());
        assertFalse(guardian.mcc$canTriggerWalking());
    }
}
