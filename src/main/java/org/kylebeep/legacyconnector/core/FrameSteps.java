package org.kylebeep.legacyconnector.core;

/**
 * The step of a time that an old mod counts in drawn frames (the loader's {@code FrameCounters} puts the call into the mod's code). Such times were
 * made for about 60 frames a second. At 60 or fewer each frame counts, as ever; above that the frames that count are chosen so that they come to 60
 * a second. The answer is one for the whole frame: all that is counted before and after the hotbar, or for each of many entities, stays together.
 */
public final class FrameSteps {
    private static final FrameSteps GAME = new FrameSteps();
    /** Frames that are nearly 60 a second are 60: a display's 60.3 or a limit's 62 leaves none out. */
    private static final double SECOND = 1.0E9, RATE = 60, NEARLY = 63;
    /** No longer gap than this says anything of the frame rate: a stall is not a slow display. */
    private static final long STALL = 50_000_000L;
    /** One frame more than the present one may be saved up, for uneven frames. */
    private static final double SAVED = 2;

    private final long[] gaps = new long[30];
    private int gapsSeen;
    private long gapSum, last;
    private boolean started, counts = true;
    private double due = SAVED;
    /** The part of a sixtieth of a second this frame took, at most the whole. */
    private double share = 1;

    FrameSteps() {}

    /** {@code by} in a frame that counts, 0 in one that does not. */
    public static int step(int by) {
        return GAME.counts ? by : 0;
    }

    public static long step(long by) {
        return GAME.counts ? by : 0;
    }

    // The parts of a constant by which old mods move a value in each frame. At 60 frames a second and fewer it is the constant itself, bit for bit.

    /** {@code f += by}: the part of the way. */
    public static float part(float by) {
        return GAME.share == 1 ? by : (float) GAME.partOf(by);
    }

    public static double part(double by) {
        return GAME.partOf(by);
    }

    /** {@code f += (to - f) * k}: after a sixtieth of a second in several frames as much is left of the way as after one. */
    public static float ease(float k) {
        return GAME.share == 1 ? k : (float) GAME.easeOf(k);
    }

    public static double ease(double k) {
        return GAME.easeOf(k);
    }

    /** {@code f += (to - f) / n}. */
    public static float easeBy(float n) {
        return GAME.share == 1 ? n : (float) GAME.easeByOf(n);
    }

    public static double easeBy(double n) {
        return GAME.easeByOf(n);
    }

    /** {@code f *= k}, {@code f /= k}. */
    public static float fade(float k) {
        return GAME.share == 1 ? k : (float) GAME.fadeOf(k);
    }

    public static double fade(double k) {
        return GAME.fadeOf(k);
    }

    double partOf(double by) {
        return share == 1 ? by : by * share;
    }

    double easeOf(double k) {
        return share == 1 ? k : 1 - Math.pow(1 - k, share);
    }

    double easeByOf(double n) {
        return share == 1 ? n : 1 / easeOf(1 / n);
    }

    double fadeOf(double k) {
        return share == 1 ? k : Math.pow(k, share);
    }

    /** A frame begins (client, before anything of it is drawn). */
    public static void frame(long nanos, boolean on) {
        GAME.begin(nanos, on);
    }

    /** Whether the frame that begins at {@code nanos} counts. */
    boolean begin(long nanos, boolean on) {
        long gap = started ? Math.max(0, nanos - last) : STALL;
        last = nanos;
        started = true;
        long heard = Math.min(gap, STALL);
        int place = gapsSeen % gaps.length;
        gapSum += heard - gaps[place];
        gaps[place] = heard;
        if (++gapsSeen == 2 * gaps.length) gapsSeen = gaps.length;
        due = Math.min(SAVED, due + gap * RATE / SECOND);
        boolean slow = gapSum * NEARLY >= Math.min(gapsSeen, gaps.length) * SECOND;
        if (!on || slow) {
            due = SAVED;
            share = 1;
            return counts = true;
        }
        share = Math.min(1, gap * RATE / SECOND);
        counts = due >= 1;
        if (counts) due -= 1;
        return counts;
    }
}
