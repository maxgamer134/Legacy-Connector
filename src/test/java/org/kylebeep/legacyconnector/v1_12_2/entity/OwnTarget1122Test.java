package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnTarget1122;

/** onLivingUpdate walked to the place and yaw in the entity's fields, whoever wrote them (EntityLivingBase, read from its bytecode; #787). */
class OwnTarget1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void theGameWalksToWhatTheFieldsSay() throws ReflectiveOperationException {
        for (var type : List.of(OwnTarget1122.Noting.class, OwnTarget1122.Plain.class)) {
            var legacy = HostedMob1122.of(type);
            var host = HostedMob1122.host(legacy);
            host.still = true;
            host.lerpTo(10, 64, 5, 90, 0, 3);
            legacy.onLivingUpdate();
            assertEquals(10, host.lerpTargetX(), 1.0E-6, type.getSimpleName());
            assertEquals(64, host.lerpTargetY(), 1.0E-6, type.getSimpleName());
            assertEquals(5, host.lerpTargetZ(), 1.0E-6, type.getSimpleName());
            assertEquals(90, host.lerpTargetYRot(), 1.0E-6, type.getSimpleName());
            // the modern step, left out here, is what counts for a mob that leaves the method to the game
            if (type == OwnTarget1122.Plain.class) continue;
            assertEquals(2, EntityLivingBase.mcc$get$newPosRotationIncrements(legacy), type.getSimpleName());
        }
    }

    /** A yaw that came in a packet of the mod's own. */
    @Test
    void aYawWrittenLaterCounts() throws ReflectiveOperationException {
        var legacy = HostedMob1122.of(OwnTarget1122.Noting.class);
        var host = HostedMob1122.host(legacy);
        host.still = true;
        host.lerpTo(10, 64, 5, 90, 0, 3);
        EntityLivingBase.mcc$set$interpTargetYaw(legacy, 45);
        EntityLivingBase.mcc$set$newPosRotationIncrements(legacy, 3);
        legacy.onLivingUpdate();
        assertEquals(45, host.lerpTargetYRot(), 1.0E-6);
        assertEquals(10, host.lerpTargetX(), 1.0E-6);
    }

    /** A packet that only turns an entity: the old client went on to the server's last place, wherever the entity was drawn. */
    @Test
    void aTurnGoesOnToTheServersPlace() throws ReflectiveOperationException {
        var host = HostedMob1122.host(HostedMob1122.of(OwnTarget1122.Noting.class));
        org.kylebeep.legacyconnector.Allocated.set(host, net.minecraft.world.entity.Entity.class, "packetPositionCodec",
                new net.minecraft.network.protocol.game.VecDeltaCodec());
        host.syncPacketPositionCodec(12, 65, 7);
        for (var axis : net.minecraft.core.Direction.Axis.values()) {
            assertEquals(axis.choose(12, 65, 7), org.kylebeep.legacyconnector.core.ToldPlaces.told(host, axis, 3), 1.0E-6, axis.getName());
        }
        // steered by the player here: the packet moves nothing, but the next one counts from the place it told
        org.kylebeep.legacyconnector.core.ToldPlaces.whileSteered(host, new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Pos(
                1, (short) 4096, (short) 0, (short) -2048, false));
        assertEquals(new net.minecraft.world.phys.Vec3(13, 65, 6.5), host.getPositionCodec().getBase());
        assertEquals(3, org.kylebeep.legacyconnector.core.ToldPlaces.told(
                org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.animal.Pig.class), net.minecraft.core.Direction.Axis.X, 3), "the game's own keep theirs");
    }
}
