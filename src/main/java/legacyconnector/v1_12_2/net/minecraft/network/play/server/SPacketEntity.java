package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/**
 * An entity's relative move and/or look: position deltas in 1/4096 blocks, angles in 1/256 turns (the same encoding the modern
 * packets use); sent as the modern move-entity packet.
 */
public class SPacketEntity implements Packet<INetHandlerPlayClient> {
    protected int entityId;
    protected int posX;
    protected int posY;
    protected int posZ;
    protected byte yaw;
    protected byte pitch;
    protected boolean onGround;
    protected boolean rotating;

    public SPacketEntity() {
    }

    public SPacketEntity(int entityIdIn) {
        this.entityId = entityIdIn;
    }

    public int mcc$entityId() {
        return entityId;
    }

    /** The entity the packet is about, null when the world does not have it. */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntity(legacyconnector.v1_12_2.net.minecraft.world.World worldIn) {
        return worldIn.getEntityByID(entityId);
    }

    public double getX() {
        return posX / 4096.0D;
    }

    public double getY() {
        return posY / 4096.0D;
    }

    public double getZ() {
        return posZ / 4096.0D;
    }

    public byte getYaw() {
        return yaw;
    }

    public byte getPitch() {
        return pitch;
    }

    public boolean isRotating() {
        return rotating;
    }

    public boolean getOnGround() {
        return onGround;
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
        handler.handleEntityMovement(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        // the base packet only marks the entity as still there (1.12 sent it as a keep-alive of the entity)
        return null;
    }

    public static class S15PacketEntityRelMove extends SPacketEntity {
        public S15PacketEntityRelMove() {
        }

        public S15PacketEntityRelMove(int entityIdIn, long xIn, long yIn, long zIn, boolean onGroundIn) {
            super(entityIdIn);
            this.posX = (int) xIn;
            this.posY = (int) yIn;
            this.posZ = (int) zIn;
            this.onGround = onGroundIn;
        }

        @Override
        public void readPacketData(PacketBuffer buf) throws IOException {
            super.readPacketData(buf);
            posX = buf.readShort();
            posY = buf.readShort();
            posZ = buf.readShort();
            onGround = buf.readBoolean();
        }

        @Override
        public void writePacketData(PacketBuffer buf) throws IOException {
            super.writePacketData(buf);
            buf.writeShort(posX);
            buf.writeShort(posY);
            buf.writeShort(posZ);
            buf.writeBoolean(onGround);
        }

        @Override
        public net.minecraft.network.protocol.Packet<?> mcc$modern() {
            return new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Pos(entityId, (short) posX, (short) posY, (short) posZ, onGround);
        }
    }

    public static class S16PacketEntityLook extends SPacketEntity {
        public S16PacketEntityLook() {
            this.rotating = true;
        }

        public S16PacketEntityLook(int entityIdIn, byte yawIn, byte pitchIn, boolean onGroundIn) {
            super(entityIdIn);
            this.yaw = yawIn;
            this.pitch = pitchIn;
            this.rotating = true;
            this.onGround = onGroundIn;
        }

        @Override
        public void readPacketData(PacketBuffer buf) throws IOException {
            super.readPacketData(buf);
            yaw = buf.readByte();
            pitch = buf.readByte();
            onGround = buf.readBoolean();
        }

        @Override
        public void writePacketData(PacketBuffer buf) throws IOException {
            super.writePacketData(buf);
            buf.writeByte(yaw);
            buf.writeByte(pitch);
            buf.writeBoolean(onGround);
        }

        @Override
        public net.minecraft.network.protocol.Packet<?> mcc$modern() {
            return new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Rot(entityId, yaw, pitch, onGround);
        }
    }

    public static class S17PacketEntityLookMove extends SPacketEntity {
        public S17PacketEntityLookMove() {
            this.rotating = true;
        }

        public S17PacketEntityLookMove(int entityIdIn, long xIn, long yIn, long zIn, byte yawIn, byte pitchIn, boolean onGroundIn) {
            super(entityIdIn);
            this.posX = (int) xIn;
            this.posY = (int) yIn;
            this.posZ = (int) zIn;
            this.yaw = yawIn;
            this.pitch = pitchIn;
            this.onGround = onGroundIn;
            this.rotating = true;
        }

        @Override
        public void readPacketData(PacketBuffer buf) throws IOException {
            super.readPacketData(buf);
            posX = buf.readShort();
            posY = buf.readShort();
            posZ = buf.readShort();
            yaw = buf.readByte();
            pitch = buf.readByte();
            onGround = buf.readBoolean();
        }

        @Override
        public void writePacketData(PacketBuffer buf) throws IOException {
            super.writePacketData(buf);
            buf.writeShort(posX);
            buf.writeShort(posY);
            buf.writeShort(posZ);
            buf.writeByte(yaw);
            buf.writeByte(pitch);
            buf.writeBoolean(onGround);
        }

        @Override
        public net.minecraft.network.protocol.Packet<?> mcc$modern() {
            return new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.PosRot(entityId, (short) posX, (short) posY, (short) posZ, yaw, pitch, onGround);
        }
    }
}
