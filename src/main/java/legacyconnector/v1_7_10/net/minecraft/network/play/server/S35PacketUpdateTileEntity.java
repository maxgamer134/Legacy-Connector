package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import org.kylebeep.legacyconnector.util.Declared;

/** Tile entity description packet; becomes a modern ClientboundBlockEntityDataPacket. */
public class S35PacketUpdateTileEntity extends Packet {
    // 1.7.10's field names; mods read them directly through access transformers (DragonAPI reads nbt)
    public int x;
    public int y;
    public int z;
    public int metadata;
    public NBTTagCompound nbt;

    public S35PacketUpdateTileEntity() {}

    public S35PacketUpdateTileEntity(int x, int y, int z, int metadata, NBTTagCompound tag) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.metadata = metadata;
        this.nbt = tag;
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        x = data.readInt();
        y = data.readShort();
        z = data.readInt();
        metadata = data.readUnsignedByte();
        nbt = data.readNBTTagCompoundFromBuffer();
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeInt(x);
        data.writeShort(y);
        data.writeInt(z);
        data.writeByte((byte) metadata);
        data.writeNBTTagCompoundToBuffer(nbt);
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getTileEntityType() {
        return metadata;
    }

    public NBTTagCompound getNbtCompound() {
        return nbt;
    }

    /**
     * A mod's own subclass that writes its own wire format and has no {@link #nbt} (DragonAPI's SyncPacket: only the keys that changed
     * since the last sync): the class name and the bytes its {@code writePacketData} writes, to be rebuilt on the client by
     * {@link #mcc$readSubclass}. Null for this class, a packet with NBT, or one that cannot be written.
     */
    public net.minecraft.nbt.CompoundTag mcc$subclassTag() {
        if (nbt != null || getClass().getName().startsWith("legacyconnector.")) return null;
        try {
            io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
            writePacketData(new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(raw));
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("mcc$s35Class", getClass().getName());
            tag.putByteArray("mcc$s35", bytes);
            tag.putInt("mcc$type", metadata);
            return tag;
        } catch (java.io.IOException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The packet {@link #mcc$subclassTag} described, read back with its own {@code readPacketData}; the class comes from the tile's loader. */
    public static S35PacketUpdateTileEntity mcc$readSubclass(net.minecraft.nbt.CompoundTag tag, ClassLoader loader, int x, int y, int z) throws java.io.IOException {
        String name = tag.getString("mcc$s35Class");
        S35PacketUpdateTileEntity packet;
        try {
            // the name is data: the class is only looked up here, and runs code once it is known to be such a packet (the class loader keeps the
            // classes it found, so there is no list of names to keep)
            Class<?> type = Class.forName(name, false, loader);
            if (!S35PacketUpdateTileEntity.class.isAssignableFrom(type)) return null;
            packet = Declared.constructor(type.asSubclass(S35PacketUpdateTileEntity.class)).newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
        packet.readPacketData(new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(io.netty.buffer.Unpooled.wrappedBuffer(tag.getByteArray("mcc$s35"))));
        packet.x = x;
        packet.y = y;
        packet.z = z;
        if (packet.metadata == 0) packet.metadata = tag.getInt("mcc$type");
        return packet;
    }
}
