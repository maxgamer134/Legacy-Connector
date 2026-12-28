package legacyconnector.v1_12_2.net.minecraft.util;

/**
 * 1.12.2's game timer: ticks to run this frame and the partial tick. A timer a mod makes counts real time itself ({@link #updateTimer});
 * the client's ({@code Minecraft.timer}) answers from the game's delta tracker. The fields are phantoms read through their accessors.
 *
 * <p>Mods change how fast the client ticks by writing the timer: {@code tickLength} (1.12), {@code timerSpeed} or {@code ticksPerSecond} (until 1.11). The
 * three make one factor on the length of a tick ({@link #mcc$tickFactor()}), which the game's timer applies ({@code MinecraftTickLength1122Mixin}).</p>
 */
public class Timer {
    @Deprecated
    public int elapsedTicks;
    @Deprecated
    public float renderPartialTicks;
    @Deprecated
    public float elapsedPartialTicks;
    @Deprecated
    private long lastSyncSysClock;
    @Deprecated
    private float tickLength;
    /** Until 1.11: how fast the timer runs (1 normal, 0 stands still). */
    @Deprecated
    public float timerSpeed;
    /** Until 1.11: the ticks of a second at speed 1. */
    @Deprecated
    private float ticksPerSecond;

    private final boolean mcc$client;
    private int mcc$elapsedTicks;
    private float mcc$renderPartialTicks;
    private float mcc$elapsedPartialTicks;
    private long mcc$lastSyncSysClock;
    private float mcc$tickLength;
    private final float mcc$baseRate;
    private float mcc$timerSpeed = 1.0F;
    private float mcc$ticksPerSecond;

    public Timer(float tps) {
        this(tps, false);
    }

    private Timer(float tps, boolean client) {
        this.mcc$client = client;
        this.mcc$tickLength = 1000.0F / tps;
        this.mcc$baseRate = tps;
        this.mcc$ticksPerSecond = tps;
        this.mcc$lastSyncSysClock = System.currentTimeMillis();
    }

    private static volatile Timer client;

    /** The client's timer (a view of the game's delta tracker). */
    public static synchronized Timer mcc$client() {
        if (client == null) client = new Timer(20.0F, true);
        return client;
    }

    private static boolean live(Timer t) {
        return t.mcc$client && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient();
    }

    /**
     * How much longer than usual a tick is with what mods wrote into the timer's fields: 1 when nothing was written, 2 at half speed, infinite when the
     * timer stands still (speed or rate 0).
     */
    public float mcc$tickFactor() {
        float speed = mcc$timerSpeed * (mcc$ticksPerSecond / mcc$baseRate);
        if (!(speed > 0.0F)) return Float.POSITIVE_INFINITY;
        float length = mcc$tickLength * mcc$baseRate / 1000.0F;
        return length > 0.0F ? length / speed : 1.0F;
    }

    /** The game's milliseconds of a client tick with the factor of the client's timer; the value given while no mod wrote to it. */
    public static float mcc$clientTickLength(float millis) {
        Timer t = client;
        if (t == null) return millis;
        float factor = t.mcc$tickFactor();
        // a factor within rounding of 1 (1000 / 20 written back) keeps the game's own value
        return Math.abs(factor - 1.0F) < 1.0E-5F ? millis : millis * factor;
    }

    public void updateTimer() {
        if (live(this)) return;
        long i = System.currentTimeMillis();
        mcc$elapsedPartialTicks = (float) (i - mcc$lastSyncSysClock) / (1000.0F / mcc$baseRate * mcc$tickFactor());
        mcc$lastSyncSysClock = i;
        mcc$renderPartialTicks += mcc$elapsedPartialTicks;
        mcc$elapsedTicks = (int) mcc$renderPartialTicks;
        mcc$renderPartialTicks -= (float) mcc$elapsedTicks;
    }

    public static int mcc$get$elapsedTicks(Timer t) {
        return t.mcc$elapsedTicks;
    }

    public static void mcc$set$elapsedTicks(Timer t, int v) {
        t.mcc$elapsedTicks = v;
    }

    public static float mcc$get$renderPartialTicks(Timer t) {
        return live(t) ? ClientAccess.partialTick() : t.mcc$renderPartialTicks;
    }

    public static void mcc$set$renderPartialTicks(Timer t, float v) {
        t.mcc$renderPartialTicks = v;
    }

    public static float mcc$get$elapsedPartialTicks(Timer t) {
        return live(t) ? ClientAccess.elapsed() : t.mcc$elapsedPartialTicks;
    }

    public static void mcc$set$elapsedPartialTicks(Timer t, float v) {
        t.mcc$elapsedPartialTicks = v;
    }

    public static long mcc$get$lastSyncSysClock(Timer t) {
        return t.mcc$lastSyncSysClock;
    }

    public static void mcc$set$lastSyncSysClock(Timer t, long v) {
        t.mcc$lastSyncSysClock = v;
    }

    public static float mcc$get$tickLength(Timer t) {
        return t.mcc$tickLength;
    }

    public static void mcc$set$tickLength(Timer t, float v) {
        t.mcc$tickLength = v;
    }

    public static float mcc$get$timerSpeed(Timer t) {
        return t.mcc$timerSpeed;
    }

    public static void mcc$set$timerSpeed(Timer t, float v) {
        t.mcc$timerSpeed = v;
    }

    public static float mcc$get$ticksPerSecond(Timer t) {
        return t.mcc$ticksPerSecond;
    }

    public static void mcc$set$ticksPerSecond(Timer t, float v) {
        t.mcc$ticksPerSecond = v;
    }

    /** The game's delta tracker, kept apart so this class verifies on a dedicated server. */
    private static final class ClientAccess {
        static float partialTick() {
            return net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        }

        static float elapsed() {
            return net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
        }
    }
}
