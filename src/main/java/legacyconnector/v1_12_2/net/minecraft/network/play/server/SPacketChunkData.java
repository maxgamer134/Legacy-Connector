package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * A chunk's blocks and light, sent as the modern chunk packet (mods send it to make clients reload a chunk they changed). For mods that write the packet
 * themselves it has 1.12.2's bytes of the sections from height 0 to 255; one that was read only holds those and has nothing to send.
 */
public class SPacketChunkData implements Packet<INetHandlerPlayClient> {
    private int chunkX;
    private int chunkZ;
    private int availableSections;
    private boolean fullChunk;
    private Chunk chunk;
    private byte[] buffer;
    private List<NBTTagCompound> tileEntityTags;

    public SPacketChunkData() {
    }

    /** {@code changedSectionFilter} 65535 sends the whole chunk (the modern packet always does). */
    public SPacketChunkData(Chunk chunkIn, int changedSectionFilter) {
        this.chunk = chunkIn;
        this.chunkX = chunkIn.x;
        this.chunkZ = chunkIn.z;
        this.fullChunk = changedSectionFilter == 65535;
        this.availableSections = changedSectionFilter;
    }

    public int getChunkX() {
        return chunkX;
    }

    public int getChunkZ() {
        return chunkZ;
    }

    /** The bytes are taken out when first asked for: a packet that is only sent needs none. */
    private byte[] data() {
        if (buffer == null && chunk != null) {
            int wanted = availableSections;
            boolean sky = chunk.getWorld() != null && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(chunk.getWorld()).hasSkyLight();
            PacketBuffer out = new PacketBuffer(Unpooled.buffer());
            int sections = extractChunkData(out, chunk, sky, wanted);
            List<NBTTagCompound> tags = new ArrayList<>();
            for (var tile : chunk.getTileEntityMap().entrySet()) {
                int y = tile.getKey().getY() >> 4;
                if (y >= 0 && y < 16 && (fullChunk || (wanted & 1 << y) != 0)) tags.add(tile.getValue().getUpdateTag());
            }
            tileEntityTags = tags;
            availableSections = sections;
            buffer = new byte[out.readableBytes()];
            out.readBytes(buffer);
        }
        return buffer;
    }

    /** The sections' bytes, for {@code Chunk.read}. */
    public PacketBuffer getReadBuffer() {
        return new PacketBuffer(Unpooled.wrappedBuffer(data()));
    }

    /** What the tile entities of the chunk tell the client. */
    public List<NBTTagCompound> getTileEntityTags() {
        data();
        return tileEntityTags;
    }

    private boolean sent(ExtendedBlockStorage[] all, int i, int wanted) {
        return all[i] != Chunk.NULL_BLOCK_STORAGE && (!fullChunk || !all[i].isEmpty()) && (wanted & 1 << i) != 0;
    }

    /** Writes the wanted sections (their states, block light, and sky light where the world has any), and the biomes of a full chunk; returns which sections it wrote. */
    public int extractChunkData(PacketBuffer buf, Chunk chunkIn, boolean writeSkylight, int changedSectionFilter) {
        int written = 0;
        ExtendedBlockStorage[] all = chunkIn.getBlockStorageArray();
        byte[] light = new byte[2048];
        for (int i = 0; i < Math.min(16, all.length); i++) {
            if (!sent(all, i, changedSectionFilter)) continue;
            written |= 1 << i;
            all[i].getData().write(buf);
            S21PacketChunkData.light(all[i], false, light, 0);
            buf.writeBytes(light);
            if (writeSkylight) {
                S21PacketChunkData.light(all[i], true, light, 0);
                buf.writeBytes(light);
            }
        }
        if (fullChunk) buf.writeBytes(chunkIn.getBiomeArray());
        return written;
    }

    protected int calculateChunkSize(Chunk chunkIn, boolean hasSkyLight, int changedSectionFilter) {
        int size = 0;
        ExtendedBlockStorage[] all = chunkIn.getBlockStorageArray();
        for (int i = 0; i < Math.min(16, all.length); i++) {
            if (sent(all, i, changedSectionFilter)) size += all[i].getData().getSerializedSize() + 2048 + (hasSkyLight ? 2048 : 0);
        }
        return fullChunk ? size + chunkIn.getBiomeArray().length : size;
    }

    /** Which sections the packet has, a bit each. */
    public int getExtractedSize() {
        data();
        return availableSections;
    }

    public boolean isFullChunk() {
        return fullChunk;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        chunk = null;
        chunkX = buf.readInt();
        chunkZ = buf.readInt();
        fullChunk = buf.readBoolean();
        availableSections = buf.readVarInt();
        int length = buf.readVarInt();
        if (length > 2097152) throw new RuntimeException("Chunk Packet trying to allocate too much memory on read.");
        buffer = new byte[length];
        buf.readBytes(buffer);
        int tags = buf.readVarInt();
        tileEntityTags = new ArrayList<>();
        for (int i = 0; i < tags; i++) tileEntityTags.add(buf.readCompoundTag());
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        byte[] bytes = data();
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
        buf.writeBoolean(fullChunk);
        buf.writeVarInt(availableSections);
        buf.writeVarInt(bytes.length);
        buf.writeBytes(bytes);
        buf.writeVarInt(tileEntityTags.size());
        for (NBTTagCompound tag : tileEntityTags) buf.writeCompoundTag(tag);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleChunkData(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var access = chunk == null ? null : chunk.mcc$access();
        if (!(access instanceof net.minecraft.world.level.chunk.LevelChunk level)) return null;
        return new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(level, level.getLevel().getLightEngine(), null, null);
    }
}
