package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/**
 * Spawns a non-living entity (boat, minecart, projectile, ...) on the client; 1.12's object {@code type} id is kept for mods that read it.
 * Sent as the modern add-entity packet of the entity's own type.
 */
public class SPacketSpawnObject implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private UUID uniqueId;
    private double x;
    private double y;
    private double z;
    private int type;
    private int data;
    private int pitch;
    private int yaw;
    private int speedX;
    private int speedY;
    private int speedZ;
    private net.minecraft.world.entity.Entity mcc$entity;

    public SPacketSpawnObject() {
    }

    public SPacketSpawnObject(Entity entityIn, int typeIn) {
        this(entityIn, typeIn, 0);
    }

    public SPacketSpawnObject(Entity entityIn, int typeIn, int dataIn) {
        this.mcc$entity = entityIn.mcc$modern();
        this.entityId = entityIn.getEntityId();
        this.uniqueId = entityIn.getUniqueID();
        this.type = typeIn;
        this.data = dataIn;
        if (mcc$entity != null) {
            this.x = mcc$entity.getX();
            this.y = mcc$entity.getY();
            this.z = mcc$entity.getZ();
            this.pitch = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$entity.getXRot() * 256.0F / 360.0F);
            this.yaw = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$entity.getYRot() * 256.0F / 360.0F);
            var motion = mcc$entity.getDeltaMovement();
            this.speedX = speed(motion.x);
            this.speedY = speed(motion.y);
            this.speedZ = speed(motion.z);
        }
    }

    public SPacketSpawnObject(Entity entityIn, int typeIn, int dataIn, BlockPos pos) {
        this(entityIn, typeIn, dataIn);
        this.x = pos.getX();
        this.y = pos.getY();
        this.z = pos.getZ();
    }

    /** 1/8000 of a block a tick, at most 3.9 blocks. */
    private static int speed(double motion) {
        return (int) (Math.max(-3.9D, Math.min(3.9D, motion)) * 8000.0D);
    }

    public int getEntityID() {
        return entityId;
    }

    public UUID getUniqueId() {
        return uniqueId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public int getType() {
        return type;
    }

    public int getData() {
        return data;
    }

    public void setData(int dataIn) {
        this.data = dataIn;
    }

    public int getSpeedX() {
        return speedX;
    }

    public int getSpeedY() {
        return speedY;
    }

    public int getSpeedZ() {
        return speedZ;
    }

    /** In 1/256 turns, like {@link #getYaw}. */
    public int getPitch() {
        return pitch;
    }

    public int getYaw() {
        return yaw;
    }

    public void setSpeedX(int speed) {
        this.speedX = speed;
    }

    public void setSpeedY(int speed) {
        this.speedY = speed;
    }

    public void setSpeedZ(int speed) {
        this.speedZ = speed;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        uniqueId = buf.readUniqueId();
        type = buf.readByte();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
        pitch = buf.readByte();
        yaw = buf.readByte();
        data = buf.readInt();
        speedX = buf.readShort();
        speedY = buf.readShort();
        speedZ = buf.readShort();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeUniqueId(uniqueId);
        buf.writeByte(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeByte(pitch);
        buf.writeByte(yaw);
        buf.writeInt(data);
        buf.writeShort(speedX);
        buf.writeShort(speedY);
        buf.writeShort(speedZ);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleSpawnObject(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var e = mcc$entity;
        if (e == null) return null;
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(e.getId(), e.getUUID(), x, y, z, e.getXRot(), e.getYRot(), e.getType(), data,
                new net.minecraft.world.phys.Vec3(speedX / 8000.0D, speedY / 8000.0D, speedZ / 8000.0D), e.getYHeadRot());
    }
}
