package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The right click a mod's client code sends itself ({@code C08PacketPlayerBlockPlacement}). */
class UsePacket1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onABlock() {
        var packet = assertInstanceOf(ServerboundUseItemOnPacket.class, ClientNetwork1710.useOf(-3, 70, 5, 3, 0.25F, 0.5F, 1, 7, 90, 10));
        assertEquals(InteractionHand.MAIN_HAND, packet.getHand());
        assertEquals(7, packet.getSequence(), "never below a break the client predicted");
        assertEquals(new BlockPos(-3, 70, 5), packet.getHitResult().getBlockPos());
        assertEquals(Direction.SOUTH, packet.getHitResult().getDirection());
        assertEquals(new Vec3(-2.75, 70.5, 6), packet.getHitResult().getLocation());
    }

    /** 1.7.10 named the air with side 255. */
    @Test
    void inTheAir() {
        var packet = assertInstanceOf(ServerboundUseItemPacket.class, ClientNetwork1710.useOf(-1, -1, -1, 255, 0, 0, 0, 7, 90, 10));
        assertEquals(7, packet.getSequence());
        assertEquals(90, packet.getYRot());
        assertEquals(10, packet.getXRot());
    }

    /** The game's packet that does nothing of its own when it is sent was lost without a word. */
    @Test
    void thePacketSendsItself() throws Exception {
        assertEquals(C08PacketPlayerBlockPlacement.class, C08PacketPlayerBlockPlacement.class.getMethod("mcc$sendToServer").getDeclaringClass());
        assertEquals(Packet.class, Packet.class.getMethod("mcc$sendToServer").getDeclaringClass());
    }
}
