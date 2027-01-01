package org.kylebeep.legacyconnector.core.client;

/**
 * The tessellators old mods share, one for each old version that is in use. A mod's renderer moves one of them to its block and takes that back when it has
 * drawn; one that throws in between leaves the tessellator moved, and what is drawn next stands that far beside its place.
 */
public final class SharedTessellators {
    private SharedTessellators() {}

    /** One version's tessellator, as the calling thread draws with it. */
    public interface Shared {
        /** Whether it has no translation and no open draw, as between two renderers; also true on a thread it does not belong to. */
        boolean atRest();

        /** Its translation (x, y, z) and whether a draw is open (1) or not (0); null on a thread it does not belong to. */
        double[] now();

        /** The translation is again {@code x, y, z}. */
        void translation(double x, double y, double z);

        /** Drops a draw that was begun and never ended. */
        void drop();
    }

    private static volatile Shared[] all = {};

    /** Called once by each version's tessellator when its class loads. */
    public static synchronized void add(Shared shared) {
        Shared[] more = java.util.Arrays.copyOf(all, all.length + 1);
        more[all.length] = shared;
        all = more;
    }

    /** {@link #now} while all are at rest, which they nearly always are. */
    public static final double[][] AT_REST = {};

    /** How they stand now, for {@link #back}; an entry that is null or missing stands for one at rest. */
    public static double[][] now() {
        Shared[] shared = all;
        double[][] now = AT_REST;
        for (int i = 0; i < shared.length; i++) {
            if (shared[i].atRest()) continue;
            if (now == AT_REST) now = new double[shared.length][];
            now[i] = shared[i].now();
        }
        return now;
    }

    /**
     * A renderer threw: the translations are again what they were, and a draw that was not open then is dropped.
     */
    public static void back(double[][] was) {
        Shared[] shared = all;
        for (int i = 0; i < shared.length; i++) {
            double[] then = i < was.length && was[i] != null ? was[i] : NEW, now = shared[i].now();
            if (now == null) continue; // not this thread's
            if (now[0] != then[0] || now[1] != then[1] || now[2] != then[2]) shared[i].translation(then[0], then[1], then[2]);
            if (then[3] == 0.0D && now[3] != 0.0D) shared[i].drop();
        }
    }

    private static final double[] NEW = new double[4];
}
