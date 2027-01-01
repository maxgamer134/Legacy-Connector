package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/**
 * A chunk's blocks for the client. Mods send it after changing many blocks at once (regenerating a chunk, moving
 * blocks) so clients redraw it; it is sent as the modern chunk-with-light packet of the chunk as it now is. For mods that write
 * the packet themselves it has 1.7.10's bytes; one that was read only holds those and has nothing to send.
 */
public class S21PacketChunkData extends Packet {
    public int field_149284_a;
    public int field_149282_b;
    public int field_149283_c;
    public int field_149280_d;
    public boolean field_149279_g;
    private byte[] field_149281_e;
    private byte[] field_149278_f;
    private int field_149285_h;
    private Chunk mcc$chunk;

    public S21PacketChunkData() {
        this.mcc$chunk = null;
    }

    public S21PacketChunkData(Chunk chunk, boolean fullChunk, int sectionMask) {
        this.mcc$chunk = chunk;
        this.field_149284_a = chunk == null ? 0 : chunk.xPosition;
        this.field_149282_b = chunk == null ? 0 : chunk.zPosition;
        this.field_149279_g = fullChunk;
        this.field_149283_c = sectionMask;
        if (chunk == null) return;
        // 1.7.10 takes the blocks out here (and compresses them on the network thread): what happens to the chunk afterwards is not in the packet
        Extracted taken = func_149269_a(chunk, fullChunk, sectionMask);
        this.field_149280_d = taken.field_150281_c;
        this.field_149283_c = taken.field_150280_b;
        this.field_149278_f = taken.field_150282_a;
    }

    /** Nothing makes nothing: 1.7.10 compressed into an array as long as the data. */
    static byte[] mcc$deflate(byte[] data) {
        if (data.length == 0) return data;
        var out = new java.io.ByteArrayOutputStream();
        try (var deflated = new java.util.zip.DeflaterOutputStream(out)) {
            deflated.write(data);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Fills {@code into} as far as the compressed bytes go. */
    static void mcc$inflate(byte[] compressed, byte[] into) throws IOException {
        var inflater = new java.util.zip.Inflater();
        try {
            inflater.setInput(compressed);
            inflater.inflate(into);
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException("Bad compressed data format");
        } finally {
            inflater.end();
        }
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        mcc$chunk = null;
        field_149284_a = data.readInt();
        field_149282_b = data.readInt();
        field_149279_g = data.readBoolean();
        field_149283_c = data.readShort();
        field_149280_d = data.readShort();
        field_149285_h = data.readInt();
        field_149281_e = new byte[field_149285_h];
        data.readBytes(field_149281_e);
        // room for sky light whether the world has any or not: the packet does not say
        field_149278_f = new byte[12288 * Integer.bitCount(field_149283_c & 65535) + 2048 * Integer.bitCount(field_149280_d & 65535) + (field_149279_g ? 256 : 0)];
        mcc$inflate(field_149281_e, field_149278_f);
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        if (field_149281_e == null) {
            field_149281_e = mcc$deflate(field_149278_f);
            field_149285_h = field_149281_e.length;
        }
        data.writeInt(field_149284_a);
        data.writeInt(field_149282_b);
        data.writeBoolean(field_149279_g);
        data.writeShort((short) (field_149283_c & 65535));
        data.writeShort((short) (field_149280_d & 65535));
        data.writeInt(field_149285_h);
        data.writeBytes(field_149281_e, 0, field_149285_h);
    }

    /** The uncompressed 1.7.10 chunk payload: which sections it has, which of them have an add (id high bits) array, and the data. */
    public static class Extracted {
        public byte[] field_150282_a;
        public int field_150280_b;
        public int field_150281_c;

        public Extracted() {
        }
    }

    /**
     * 1.7.10's {@code func_149269_a}: the wire payload of the sections of {@code mask} (empty sections of a full chunk are left out): all block
     * LSB arrays, then metadata, block light, sky light (not in dimensions without sky), the add arrays of the sections that have one, and for
     * a full chunk the 256 biome ids.
     */
    public static Extracted func_149269_a(Chunk chunk, boolean full, int mask) {
        legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        Extracted result = new Extracted();
        java.util.List<byte[]> parts = new java.util.ArrayList<>();
        java.util.List<legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage> used = new java.util.ArrayList<>();
        int adds = 0;
        for (int i = 0; i < sections.length; i++) {
            if (sections[i] != null && (!full || !sections[i].isEmpty()) && (mask & 1 << i) != 0) {
                result.field_150280_b |= 1 << i;
                used.add(sections[i]);
                if (sections[i].getBlockMSBArray() != null) {
                    result.field_150281_c |= 1 << i;
                    adds++;
                }
            }
        }
        boolean hasSky = chunk.worldObj != null && !legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(chunk.worldObj).hasNoSky;
        for (var s : used) parts.add(s.getBlockLSBArray());
        for (var s : used) parts.add(s.getMetadataArray().data);
        for (var s : used) parts.add(s.getBlocklightArray().data);
        if (hasSky) for (var s : used) parts.add(s.getSkylightArray().data);
        if (adds > 0) for (var s : used) if (s.getBlockMSBArray() != null) parts.add(s.getBlockMSBArray().data);
        if (full) parts.add(chunk.getBiomeArray());
        int size = 0;
        for (byte[] p : parts) size += p.length;
        byte[] data = new byte[size];
        int at = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, data, at, p.length);
            at += p.length;
        }
        result.field_150282_a = data;
        return result;
    }

    /** The size of the buffer the legacy packet compressed into. */
    public static int func_149275_c() {
        return 196864;
    }

    public int func_149273_e() {
        return field_149284_a;
    }

    public int func_149271_f() {
        return field_149282_b;
    }

    public int func_149276_g() {
        return field_149283_c;
    }

    public int func_149270_h() {
        return field_149280_d;
    }

    public boolean func_149274_i() {
        return field_149279_g;
    }

    public byte[] func_149272_d() {
        return field_149278_f;
    }

    /** The modern packet for a chunk the client should reload, or null for chunks not in a live world. */
    static net.minecraft.network.protocol.Packet<?> mcc$modern(net.minecraft.server.level.ServerPlayer player, Chunk chunk) {
        if (chunk == null) return null;
        var level = player.serverLevel();
        net.minecraft.world.level.chunk.LevelChunk live = chunk.mcc$modern() instanceof net.minecraft.world.level.chunk.LevelChunk lc ? lc
                : level.getChunkSource().getChunkNow(chunk.xPosition, chunk.zPosition);
        if (live == null || live.getLevel() != level) return null;
        return new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(live, level.getLightEngine(), null, null);
    }

    @Override
    public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
        var packet = mcc$modern(player, mcc$chunk);
        if (packet != null) player.connection.send(packet);
    }
}
