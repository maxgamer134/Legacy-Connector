package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;

/**
 * The calls of mods' own generators the thread is in, each with the position it was given ({@code WorldGenerator.generate(world, random, position)}; the loader's
 * {@code VeinMarks} writes {@link #enter} and {@link #exit} into them). A vein such a generator writes starts at that position, whatever stands there, as the
 * vein of the game's own generator does ({@link OreSpread#vein}): every pass of it, and every world of the same seed, gets the same answer.
 *
 * <p>Only ores near the position are the call's vein: a generator that is called once for a chunk and puts veins all over it says nothing about any of them.</p>
 */
public final class VeinCalls {
    /** A vein lies up to this far before the position on x and z ... */
    private static final int BEFORE = 16;
    /** ... and this far behind it: the game's generator and those made after it put the middle 8 blocks further on. */
    private static final int BEHIND = 24;
    /** How far above or below the position. */
    private static final int HIGH = 16;

    /** x, y, z, and the pass that keeps the vein (-1: not asked yet); null for a call without a position. */
    private static final ThreadLocal<ArrayList<int[]>> CALLS = new ThreadLocal<>();

    private VeinCalls() {}

    /** A mod's generator starts at a position in its own coordinates (called by translated mod code). */
    public static void enter(int x, int y, int z) {
        push(new int[] {x, y, z, -1});
    }

    /** It starts without a position. */
    public static void enterNowhere() {
        push(null);
    }

    private static void push(int[] call) {
        ArrayList<int[]> calls = CALLS.get();
        if (calls == null) CALLS.set(calls = new ArrayList<>(4));
        calls.add(call);
    }

    /** The innermost call ends, by return or by exception (called by translated mod code). */
    public static void exit() {
        ArrayList<int[]> calls = CALLS.get();
        if (calls == null || calls.isEmpty()) return;
        calls.remove(calls.size() - 1);
        if (calls.isEmpty()) CALLS.remove();
    }

    /** The innermost call when an ore at this place (the mod's coordinates) is part of its vein, else null. */
    static int[] of(int x, int y, int z) {
        ArrayList<int[]> calls = CALLS.get();
        int[] c = calls == null || calls.isEmpty() ? null : calls.get(calls.size() - 1);
        return c != null && along(x - c[0]) && along(z - c[2]) && Math.abs(y - c[1]) <= HIGH ? c : null;
    }

    private static boolean along(int d) {
        return d >= -BEFORE && d <= BEHIND;
    }
}
