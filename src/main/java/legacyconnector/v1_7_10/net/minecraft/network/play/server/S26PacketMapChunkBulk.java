package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/**
 * Several chunks for the client at once (sent as one modern chunk packet each). For mods that write the packet themselves it has 1.7.10's bytes; one that was
 * read only holds those and has nothing to send.
 */
public class S26PacketMapChunkBulk extends Packet {
    public int[] field_149266_a = new int[0];
    public int[] field_149264_b = new int[0];
    public int[] field_149265_c = new int[0];
    public int[] field_149262_d = new int[0];
    public boolean field_149267_h;
    private byte[] field_149263_e;
    private byte[][] field_149260_f = new byte[0][];
    private int field_149261_g;
    private final List<Chunk> mcc$chunks = new ArrayList<>();

    public S26PacketMapChunkBulk() {
    }

    public S26PacketMapChunkBulk(List<Chunk> chunks) {
        if (chunks != null) mcc$chunks.addAll(chunks);
        int n = mcc$chunks.size();
        field_149266_a = new int[n];
        field_149264_b = new int[n];
        field_149265_c = new int[n];
        field_149262_d = new int[n];
        field_149260_f = new byte[n][];
        for (int i = 0; i < n; i++) {
            Chunk c = mcc$chunks.get(i);
            field_149266_a[i] = c.xPosition;
            field_149264_b[i] = c.zPosition;
            field_149265_c[i] = 0xFFFF;
        }
        field_149267_h = n > 0 && mcc$chunks.get(0).worldObj != null
                && !legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(mcc$chunks.get(0).worldObj).hasNoSky;
    }

    /** The bytes are taken out when first asked for: a packet that is only sent needs none. */
    private byte[] mcc$data(int index) {
        if (field_149260_f[index] == null) {
            S21PacketChunkData.Extracted taken = S21PacketChunkData.func_149269_a(mcc$chunks.get(index), true, 65535);
            field_149265_c[index] = taken.field_150280_b;
            field_149262_d[index] = taken.field_150281_c;
            field_149260_f[index] = taken.field_150282_a;
        }
        return field_149260_f[index];
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        mcc$chunks.clear();
        int count = data.readShort();
        field_149261_g = data.readInt();
        field_149267_h = data.readBoolean();
        field_149266_a = new int[count];
        field_149264_b = new int[count];
        field_149265_c = new int[count];
        field_149262_d = new int[count];
        field_149260_f = new byte[count][];
        field_149263_e = new byte[field_149261_g];
        data.readBytes(field_149263_e);
        byte[] all = new byte[S21PacketChunkData.func_149275_c() * count];
        S21PacketChunkData.mcc$inflate(field_149263_e, all);
        int at = 0;
        for (int i = 0; i < count; i++) {
            field_149266_a[i] = data.readInt();
            field_149264_b[i] = data.readInt();
            field_149265_c[i] = data.readShort();
            field_149262_d[i] = data.readShort();
            int length = (field_149267_h ? 10240 : 8192) * Integer.bitCount(field_149265_c[i] & 65535) + 256 + 2048 * Integer.bitCount(field_149262_d[i] & 65535);
            field_149260_f[i] = java.util.Arrays.copyOfRange(all, at, at + length);
            at += length;
        }
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        int n = field_149266_a.length;
        if (field_149263_e == null) {
            var all = new java.io.ByteArrayOutputStream();
            for (int i = 0; i < n; i++) all.write(mcc$data(i));
            field_149263_e = S21PacketChunkData.mcc$deflate(all.toByteArray());
            field_149261_g = field_149263_e.length;
        }
        data.writeShort(n);
        data.writeInt(field_149261_g);
        data.writeBoolean(field_149267_h);
        data.writeBytes(field_149263_e, 0, field_149261_g);
        for (int i = 0; i < n; i++) {
            data.writeInt(field_149266_a[i]);
            data.writeInt(field_149264_b[i]);
            data.writeShort((short) (field_149265_c[i] & 65535));
            data.writeShort((short) (field_149262_d[i] & 65535));
        }
    }

    public static int func_149258_c() {
        return 5;
    }

    public int func_149255_a(int index) {
        return field_149266_a[index];
    }

    public int func_149253_b(int index) {
        return field_149264_b[index];
    }

    public int func_149254_d() {
        return field_149266_a.length;
    }

    public byte[] func_149256_c(int index) {
        return mcc$data(index);
    }

    public int[] func_149252_e() {
        for (int i = 0; i < field_149260_f.length; i++) mcc$data(i);
        return field_149265_c;
    }

    public int[] func_149257_f() {
        for (int i = 0; i < field_149260_f.length; i++) mcc$data(i);
        return field_149262_d;
    }

    @Override
    public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
        for (Chunk c : mcc$chunks) {
            var packet = S21PacketChunkData.mcc$modern(player, c);
            if (packet != null) player.connection.send(packet);
        }
    }
}
