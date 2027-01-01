package org.kylebeep.legacyconnector.core.network;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.function.LongConsumer;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Size limits for NBT that came in a packet. NBT files have none, as in the old versions. */
public final class PeerNbt {
    /** The size limit the old versions gave a packet's tag ({@code new NBTSizeTracker(2097152L)}). */
    public static final long PACKET_LIMIT = 2097152L;
    /**
     * 1.7.10 counted about the bytes of the uncompressed tag; today's reader counts the memory of the tag objects, several times as much for a tag of
     * many small entries. It gets this many times the limit, so a tag 1.7.10 took is not refused, and an array's stated length is still checked
     * before the array is made.
     */
    private static final int MEMORY_PER_BYTE = 16;

    private PeerNbt() {}

    /** A gzipped tag out of a packet: at most {@link #PACKET_LIMIT} bytes uncompressed. */
    public static CompoundTag readCompressed(byte[] data) throws IOException {
        long[] read = new long[1];
        return readCompressed(data, bytes -> {
            if ((read[0] += bytes) > PACKET_LIMIT) throw new TooLarge("The tag of a packet is larger than " + PACKET_LIMIT + " bytes");
        }, PACKET_LIMIT);
    }

    /** A gzipped tag; {@code count} gets the number of uncompressed bytes as they are read and may refuse by throwing. */
    public static CompoundTag readCompressed(byte[] data, LongConsumer count, long limit) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(data))))) {
            return read(in, count, limit);
        }
    }

    /** An uncompressed tag; {@code limit} 0 or less is none. */
    public static CompoundTag read(DataInput in, LongConsumer count, long limit) throws IOException {
        try {
            return NbtIo.read(new Counted(in, count), accounter(limit));
        } catch (TooLarge e) {
            throw new IOException(e.getMessage());
        }
    }

    /** A tag of any type: its id and, unless it is the end tag, a name and the payload; {@code limit} 0 or less is none. */
    public static net.minecraft.nbt.Tag readAny(DataInput in, LongConsumer count, long limit) throws IOException {
        Counted counted = new Counted(in, count);
        byte type = counted.readByte();
        if (type == 0) return net.minecraft.nbt.EndTag.INSTANCE;
        counted.readUTF();
        return net.minecraft.nbt.TagTypes.getType(type).load(counted, accounter(limit));
    }

    private static NbtAccounter accounter(long limit) {
        return limit <= 0 || limit > Long.MAX_VALUE / MEMORY_PER_BYTE ? NbtAccounter.unlimitedHeap() : NbtAccounter.create(limit * MEMORY_PER_BYTE);
    }

    /**
     * The accounter for a tag read straight from a packet's buffer where the old version set no limit: more than any tag of the bytes that are there can
     * need (an entry takes at least a byte and counts for at most 52), so only a stated length the packet does not hold is refused.
     */
    public static NbtAccounter accounterFor(io.netty.buffer.ByteBuf buf) {
        return NbtAccounter.create(PACKET_LIMIT + 128L * buf.readableBytes());
    }

    private static final class TooLarge extends RuntimeException {
        TooLarge(String message) {
            super(message, null, false, false);
        }
    }

    /** Reports the number of bytes read from a data input. */
    private record Counted(DataInput in, LongConsumer count) implements DataInput {
        @Override
        public void readFully(byte[] b) throws IOException {
            readFully(b, 0, b.length);
        }

        @Override
        public void readFully(byte[] b, int off, int len) throws IOException {
            count.accept(len);
            in.readFully(b, off, len);
        }

        @Override
        public int skipBytes(int n) throws IOException {
            count.accept(n);
            return in.skipBytes(n);
        }

        @Override
        public boolean readBoolean() throws IOException {
            count.accept(1);
            return in.readBoolean();
        }

        @Override
        public byte readByte() throws IOException {
            count.accept(1);
            return in.readByte();
        }

        @Override
        public int readUnsignedByte() throws IOException {
            count.accept(1);
            return in.readUnsignedByte();
        }

        @Override
        public short readShort() throws IOException {
            count.accept(2);
            return in.readShort();
        }

        @Override
        public int readUnsignedShort() throws IOException {
            count.accept(2);
            return in.readUnsignedShort();
        }

        @Override
        public char readChar() throws IOException {
            count.accept(2);
            return in.readChar();
        }

        @Override
        public int readInt() throws IOException {
            count.accept(4);
            return in.readInt();
        }

        @Override
        public long readLong() throws IOException {
            count.accept(8);
            return in.readLong();
        }

        @Override
        public float readFloat() throws IOException {
            count.accept(4);
            return in.readFloat();
        }

        @Override
        public double readDouble() throws IOException {
            count.accept(8);
            return in.readDouble();
        }

        @Override
        public String readLine() throws IOException {
            throw new UnsupportedOperationException();
        }

        @Override
        public String readUTF() throws IOException {
            String s = in.readUTF();
            count.accept(2L + s.length());
            return s;
        }
    }
}
