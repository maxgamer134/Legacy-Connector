package org.kylebeep.legacyconnector.v1_20_1.migrate;

/**
 * 1.20.1's {@code net.minecraft.util.FrameTimer} (the client's frame times, the integrated server's tick times; 1.20.2 replaced it with the debug
 * chart sample loggers). A mod gets the client's or the server's timer and hands it to the debug overlay's {@code drawChart}, which draws the
 * matching 1.21.1 chart ({@code ClientInvokers1192.debugDrawChart}); the ring of 240 samples answers a mod that logs or reads it itself.
 */
public final class FrameTimer1201 {
    public static final FrameTimer1201 CLIENT = new FrameTimer1201(false);
    public static final FrameTimer1201 SERVER = new FrameTimer1201(true);

    private final boolean server;
    private final long[] loggedTimes = new long[240];
    private int logStart;
    private int logLength;
    private int logEnd;

    /** A mod's own timer ({@code new FrameTimer()}): it logs and reads its samples itself and draws as the client's does. */
    public FrameTimer1201() {
        this(false);
    }

    private FrameTimer1201(boolean server) {
        this.server = server;
    }

    /** True for the integrated server's tick timer. */
    public boolean server() {
        return server;
    }

    /** 1.20.1 {@code Minecraft.getFrameTimer()}. */
    public static FrameTimer1201 client(Object minecraft) {
        return CLIENT;
    }

    /** 1.20.1 {@code MinecraftServer.getFrameTimer()}. */
    public static FrameTimer1201 server(Object server) {
        return SERVER;
    }

    public synchronized void logFrameDuration(long time) {
        loggedTimes[logEnd] = time;
        logEnd++;
        if (logEnd == 240) logEnd = 0;
        if (logLength < 240) {
            logLength++;
        } else {
            logStart++;
            if (logStart == 240) logStart = 0;
        }
    }

    public synchronized long getAverageDuration(int count) {
        int i = (logStart + logLength - Math.min(count, logLength)) % 240;
        long sum = 0;
        int n = Math.min(count, logLength);
        for (int k = 0; k < n; k++) sum += loggedTimes[(i + k) % 240];
        return n == 0 ? 0 : sum / n;
    }

    public int scaleAverageDurationTo(int scale, int count) {
        return scaleSampleTo(getAverageDuration(count), scale, 60);
    }

    public int scaleSampleTo(long value, int scale, int fps) {
        double d = value / 1.0E9 * fps;
        return (int) (d * scale);
    }

    public int getLogStart() {
        return logStart;
    }

    public int getLogEnd() {
        return logEnd;
    }

    public int wrapIndex(int index) {
        return index % 240;
    }

    public long[] getLog() {
        return loggedTimes;
    }
}
