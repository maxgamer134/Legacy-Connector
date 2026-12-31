package org.kylebeep.legacyconnector.core;

/**
 * Marks a thread doing the server's work off the server thread: world generation (legacy chunk providers, world generators, structure
 * pieces) runs on generation workers, where 1.7.10 and 1.12.2 ran it on the server thread. Legacy mods ask {@code getEffectiveSide()} and
 * pick server or client paths by it: on a client's generation worker it answered CLIENT, so DragonAPI sent every sound a populated block
 * played as a client packet to the server, which played it to every player in the dimension (ChromatiCraft crystals dinging hundreds of
 * times while a world was created, from chunks far out of earshot). The vanilla worker pool also runs client work (chunk meshing), so the
 * thread name cannot decide it: the generation entry points mark the thread while they run.
 */
public final class ServerWork {
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
    /** The threads in the middle of a legacy generator or a step of the game's generation. */
    private static final java.util.Set<Thread> THREADS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ServerWork() {}

    public static void enter() {
        if (DEPTH.get()[0]++ == 0 && STEP.get()[0] == 0) THREADS.add(Thread.currentThread());
    }

    public static void exit() {
        int[] d = DEPTH.get();
        if (d[0] > 0 && --d[0] == 0 && STEP.get()[0] == 0) THREADS.remove(Thread.currentThread());
    }

    /**
     * Asks a mod something as a server would, on any thread. Nothing is generated, so the thread is not put on the list of
     * {@link #threads}; nor is it for a chunk that is made inside the question, since {@link #enter} lists a thread only from outside.
     */
    static <T> T asServer(java.util.function.Supplier<T> question) {
        int[] d = DEPTH.get();
        d[0]++;
        try {
            return question.get();
        } finally {
            d[0]--;
        }
    }

    private static final ThreadLocal<int[]> STEP = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Runs one step of the game's own chunk generation. Its structures and features place mobs whose events reach the listeners of old mods, which asked for the
     * side on the server thread there. Kept apart from {@link #enter}: only {@link #serverSide} answers by it, the waiting for chunks does not.
     */
    public static <T> T step(java.util.function.Supplier<T> work) {
        int[] depth = STEP.get();
        if (depth[0]++ == 0 && !active()) THREADS.add(Thread.currentThread());
        try {
            return work.get();
        } finally {
            if (--depth[0] == 0 && !active()) THREADS.remove(Thread.currentThread());
        }
    }

    /** Whether old mods asking for the side on this thread are on the server's: a legacy generator or a step of the game's generation runs here. */
    public static boolean serverSide() {
        return active() || STEP.get()[0] > 0;
    }

    /** The threads that generate now: those for which {@link #serverSide} holds, without the ones that only ask ({@link #asServer}). */
    static java.util.List<Thread> threads() {
        return java.util.List.copyOf(THREADS);
    }

    /** Whether this thread is doing server work (a legacy generator) right now. */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }
}
