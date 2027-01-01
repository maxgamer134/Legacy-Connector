package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** An entity's absolute position and rotation. */
public class SPacketEntityTeleport implements Packet<INetHandlerPlayClient> {
    private int entityId;
    /** The entity a mod made the packet for (not part of what is sent). */
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity entity;
    private double posX;
    private double posY;
    private double posZ;
    private byte yaw;
    private byte pitch;
    private boolean onGround;

    public SPacketEntityTeleport() {
    }

    public SPacketEntityTeleport(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
        this.entityId = entityIn.getEntityId();
        this.entity = entityIn;
        this.posX = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(entityIn);
        this.posY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posY(entityIn);
        this.posZ = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posZ(entityIn);
        this.yaw = (byte) (int) (legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationYaw(entityIn) * 256.0F / 360.0F);
        this.pitch = (byte) (int) (legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationPitch(entityIn) * 256.0F / 360.0F);
        this.onGround = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$onGround(entityIn);
    }

    /** 1.8: the position in 1/32 of a block. */
    public SPacketEntityTeleport(int entityIdIn, int x, int y, int z, byte yawIn, byte pitchIn, boolean onGroundIn) {
        this.entityId = entityIdIn;
        this.posX = x / 32.0D;
        this.posY = y / 32.0D;
        this.posZ = z / 32.0D;
        this.yaw = yawIn;
        this.pitch = pitchIn;
        this.onGround = onGroundIn;
    }

    public int getEntityId() {
        return entityId;
    }

    public double getX() {
        return posX;
    }

    public double getY() {
        return posY;
    }

    public double getZ() {
        return posZ;
    }

    /** The turn in 256ths of a circle. */
    public byte getYaw() {
        return yaw;
    }

    public byte getPitch() {
        return pitch;
    }

    public boolean getOnGround() {
        return onGround;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        posX = buf.readDouble();
        posY = buf.readDouble();
        posZ = buf.readDouble();
        yaw = buf.readByte();
        pitch = buf.readByte();
        onGround = buf.readBoolean();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeDouble(posX);
        buf.writeDouble(posY);
        buf.writeDouble(posZ);
        buf.writeByte(yaw);
        buf.writeByte(pitch);
        buf.writeBoolean(onGround);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleEntityTeleport(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        // the modern packet has the same fields; its public constructor takes them from a live entity, which may have moved on since
        return org.kylebeep.legacyconnector.v1_12_2.bridge.PacketCodec1122.read(net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket.STREAM_CODEC, b -> {
            b.writeVarInt(entityId);
            b.writeDouble(posX);
            b.writeDouble(posY);
            b.writeDouble(posZ);
            b.writeByte(yaw);
            b.writeByte(pitch);
            b.writeBoolean(onGround);
        });
    }
}
