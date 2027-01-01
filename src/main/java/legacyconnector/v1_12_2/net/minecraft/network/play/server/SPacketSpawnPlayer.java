package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** Spawns another player's entity on the client; sent as the modern add-entity packet. */
public class SPacketSpawnPlayer implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private UUID uniqueId;
    private double x;
    private double y;
    private double z;
    private byte yaw;
    private byte pitch;
    private net.minecraft.world.entity.Entity mcc$entity;
    private EntityPlayer mcc$player;
    private int currentItem;
    private java.util.List<?> mcc$watched;
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager.DataEntry<?>> dataManagerEntries;

    public SPacketSpawnPlayer() {
    }

    public SPacketSpawnPlayer(EntityPlayer player) {
        var p = player.mcc$player();
        this.mcc$entity = p;
        this.mcc$player = player;
        this.entityId = player.getEntityId();
        this.uniqueId = player.getUniqueID();
        var held = player.getHeldItemMainhand();
        this.currentItem = held == null || held.isEmpty() ? 0 : legacyconnector.v1_12_2.net.minecraft.item.Item.getIdFromItem(held.getItem());
        if (p != null) {
            this.x = p.getX();
            this.y = p.getY();
            this.z = p.getZ();
            this.yaw = (byte) (int) (p.getYRot() * 256.0F / 360.0F);
            this.pitch = (byte) (int) (p.getXRot() * 256.0F / 360.0F);
        }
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

    public byte getYaw() {
        return yaw;
    }

    public byte getPitch() {
        return pitch;
    }

    /** 1.8: the id of the item the player held, 0 for none. */
    public int getCurrentItemID() {
        return currentItem;
    }

    /** The values of a packet that was read; null for one the server made. */
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager.DataEntry<?>> getDataManagerEntries() {
        return dataManagerEntries;
    }

    /** 1.8's form of them: {@code DataWatcher.WatchableObject}s, also of a packet that was only made. */
    public java.util.List<?> mcc$watched() {
        if (mcc$watched == null && mcc$player != null) mcc$watched = mcc$player.getDataWatcher().getAllWatched();
        return mcc$watched;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        uniqueId = buf.readUniqueId();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
        yaw = buf.readByte();
        pitch = buf.readByte();
        dataManagerEntries = legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager.readEntries(buf);
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeUniqueId(uniqueId);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeByte(yaw);
        buf.writeByte(pitch);
        if (mcc$player != null) mcc$player.getDataManager().writeEntries(buf);
        else legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager.writeEntries(dataManagerEntries, buf);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleSpawnPlayer(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var e = mcc$entity;
        if (e == null) {
            if (uniqueId == null) return null;
            // one that was read
            float turn = yaw * 360.0F / 256.0F;
            return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(entityId, uniqueId, x, y, z, pitch * 360.0F / 256.0F, turn,
                    net.minecraft.world.entity.EntityType.PLAYER, 0, net.minecraft.world.phys.Vec3.ZERO, turn);
        }
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(e.getId(), e.getUUID(), x, y, z, e.getXRot(), e.getYRot(), e.getType(), 0,
                e.getDeltaMovement(), e.getYHeadRot());
    }
}
