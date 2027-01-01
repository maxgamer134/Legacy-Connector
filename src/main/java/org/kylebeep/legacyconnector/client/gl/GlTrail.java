package org.kylebeep.legacyconnector.client.gl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The last OpenGL calls, in a file mapped into memory: what was written there is still in the file when the driver ends the whole game. A ring of
 * fixed records (number, call, whether the driver came back from it, the first arguments); {@link #read} gives them in order at the next start.
 */
final class GlTrail implements AutoCloseable {
    static final int RECORDS = 512, ARGS = 10;
    private static final int MAGIC = 0x4C43474C, HEAD = 32, RECORD = 16 + 8 * ARGS;
    private static final int OPEN = 1, CLOSED = 2;

    private final MappedByteBuffer map;
    private long number;
    private int place;

    private GlTrail(MappedByteBuffer map) {
        this.map = map;
    }

    static GlTrail open(Path file, long now) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (FileChannel c = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, HEAD + (long) RECORDS * RECORD);
            m.order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < m.capacity(); i += 8) m.putLong(i, 0);
            m.putLong(8, now);
            m.putInt(4, OPEN);
            m.putInt(0, MAGIC);
            return new GlTrail(m);
        }
    }

    /** {@code args}: the first {@code n} arguments, as numbers. */
    void entered(int call, long[] args, int n) {
        int at = HEAD + (int) (number % RECORDS) * RECORD;
        map.putLong(at, 0); // not valid while it is being written
        map.putInt(at + 8, call);
        map.putInt(at + 12, 0);
        for (int i = 0; i < n; i++) map.putLong(at + 16 + 8 * i, args[i]);
        map.putLong(at, ++number);
        place = at;
    }

    void returned() {
        map.putInt(place + 12, 1);
    }

    /** The log was switched off or the game ends in order: what the file holds is no trace of a crash. */
    @Override
    public void close() {
        map.putInt(4, CLOSED);
    }

    record Call(long number, int call, boolean returned, long[] args) {
        String text() {
            StringBuilder b = new StringBuilder(GlTable.name(call)).append('(');
            String types = call >= 0 && call < GlTable.CALLS.length ? GlTable.types(call) : "";
            for (int i = 0; i < Math.min(types.length(), ARGS); i++) {
                if (i > 0) b.append(", ");
                long v = args[i];
                // the driver's constants are read in hexadecimal; addresses of the computer's memory say nothing and are not written down
                if (types.charAt(i) == 'p') b.append(v < 0 || v > 0xFFFFFFFL ? "address" : Long.toString(v));
                else b.append(v >= 0x100 && v <= 0xFFFF ? "0x" + Long.toHexString(v) : Long.toString(v));
            }
            return b.append(')').append(returned ? "" : "   <- the driver did not come back from this call").toString();
        }
    }

    record Left(long started, List<Call> calls) {}

    /** What a start left that did not end in order, or null. */
    static Left read(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) != HEAD + (long) RECORDS * RECORD) return null;
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt(0) != MAGIC || b.getInt(4) != OPEN) return null;
        List<Call> out = new ArrayList<>();
        for (int i = 0; i < RECORDS; i++) {
            int at = HEAD + i * RECORD;
            long n = b.getLong(at);
            if (n == 0) continue;
            long[] args = new long[ARGS];
            for (int k = 0; k < ARGS; k++) args[k] = b.getLong(at + 16 + 8 * k);
            out.add(new Call(n, b.getInt(at + 8), b.getInt(at + 12) != 0, args));
        }
        out.sort((x, y) -> Long.compare(x.number(), y.number()));
        return new Left(b.getLong(8), out);
    }
}
