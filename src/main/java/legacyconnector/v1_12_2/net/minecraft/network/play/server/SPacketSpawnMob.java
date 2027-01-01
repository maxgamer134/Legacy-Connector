package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/**
 * Spawns a living entity on the client; sent as the modern add-entity packet of the entity's own type.
 * {@code type} is the game's own number of its entity (1.8 to 1.12: creeper 50, pig 90); a mod's entity has the registry's.
 */
public class SPacketSpawnMob implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private UUID uniqueId;
    private int type;
    private double x;
    private double y;
    private double z;
    private int velocityX;
    private int velocityY;
    private int velocityZ;
    private byte yaw;
    private byte pitch;
    private byte headPitch;
    private EntityLivingBase mcc$entity;
    private List<EntityDataManager.DataEntry<?>> dataManagerEntries;
    private List<?> mcc$watched;

    public SPacketSpawnMob() {
    }

    public SPacketSpawnMob(EntityLivingBase entityIn) {
        this.mcc$entity = entityIn;
        this.entityId = entityIn.getEntityId();
        this.uniqueId = entityIn.getUniqueID();
        this.type = org.kylebeep.legacyconnector.v1_8_9.bridge.EntityIds189.number(entityIn.getClass());
        this.x = Entity.mcc$get$posX(entityIn);
        this.y = Entity.mcc$get$posY(entityIn);
        this.z = Entity.mcc$get$posZ(entityIn);
        this.yaw = (byte) (int) (Entity.mcc$get$rotationYaw(entityIn) * 256.0F / 360.0F);
        this.pitch = (byte) (int) (Entity.mcc$get$rotationPitch(entityIn) * 256.0F / 360.0F);
        this.headPitch = (byte) (int) (EntityLivingBase.mcc$get$rotationYawHead(entityIn) * 256.0F / 360.0F);
        this.velocityX = velocity(Entity.mcc$get$motionX(entityIn));
        this.velocityY = velocity(Entity.mcc$get$motionY(entityIn));
        this.velocityZ = velocity(Entity.mcc$get$motionZ(entityIn));
    }

    /** 1/8000 of a block a tick, at most 3.9 blocks. */
    private static int velocity(double motion) {
        return (int) (Math.max(-3.9D, Math.min(3.9D, motion)) * 8000.0D);
    }

    /** The values of a packet that was read; null for one the server made. */
    public List<EntityDataManager.DataEntry<?>> getDataManagerEntries() {
        return dataManagerEntries;
    }

    /** 1.8's form of them: {@code DataWatcher.WatchableObject}s, also of a packet that was only made. */
    public List<?> mcc$watched() {
        if (mcc$watched == null && mcc$entity != null) mcc$watched = mcc$entity.getDataWatcher().getAllWatched();
        return mcc$watched;
    }

    public int getEntityID() {
        return entityId;
    }

    public UUID getUniqueId() {
        return uniqueId;
    }

    public int getEntityType() {
        return type;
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

    public int getVelocityX() {
        return velocityX;
    }

    public int getVelocityY() {
        return velocityY;
    }

    public int getVelocityZ() {
        return velocityZ;
    }

    public byte getYaw() {
        return yaw;
    }

    public byte getPitch() {
        return pitch;
    }

    public byte getHeadPitch() {
        return headPitch;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        uniqueId = buf.readUniqueId();
        type = buf.readVarInt();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
        yaw = buf.readByte();
        pitch = buf.readByte();
        headPitch = buf.readByte();
        velocityX = buf.readShort();
        velocityY = buf.readShort();
        velocityZ = buf.readShort();
        dataManagerEntries = EntityDataManager.readEntries(buf);
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeUniqueId(uniqueId);
        buf.writeVarInt(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeByte(yaw);
        buf.writeByte(pitch);
        buf.writeByte(headPitch);
        buf.writeShort(velocityX);
        buf.writeShort(velocityY);
        buf.writeShort(velocityZ);
        if (mcc$entity != null) mcc$entity.getDataManager().writeEntries(buf);
        else EntityDataManager.writeEntries(dataManagerEntries, buf);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var e = mcc$entity == null ? null : mcc$entity.mcc$modern();
        if (e == null) return null;
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(e.getId(), e.getUUID(), x, y, z, e.getXRot(), e.getYRot(), e.getType(), 0,
                e.getDeltaMovement(), e.getYHeadRot());
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleSpawnMob(this);
    }
}
