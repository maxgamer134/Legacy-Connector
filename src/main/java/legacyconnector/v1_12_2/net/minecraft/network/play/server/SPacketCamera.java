package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** Makes the client look through an entity's eyes (the spectator view). */
public class SPacketCamera implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private net.minecraft.world.entity.Entity target;

    public SPacketCamera() {
    }

    public SPacketCamera(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
        this.entityId = entityIn.getEntityId();
        this.target = entityIn.mcc$entity;
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (target != null) return new net.minecraft.network.protocol.game.ClientboundSetCameraPacket(target);
        // one that was read knows the number only
        return net.minecraft.network.protocol.game.ClientboundSetCameraPacket.STREAM_CODEC.decode(
                new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer()).writeVarInt(entityId));
    }

    /** The entity the client is to look from, null when the world does not have it. */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntity(legacyconnector.v1_12_2.net.minecraft.world.World worldIn) {
        return worldIn.getEntityByID(entityId);
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleCamera(this);
    }
}
