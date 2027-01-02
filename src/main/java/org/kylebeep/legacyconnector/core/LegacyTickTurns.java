package org.kylebeep.legacyconnector.core;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The turns of the mods' server and world tick callbacks, whatever way a mod registered them (events, 1.6.4 tick handlers, ModLoader hooks). The old
 * games ticked and generated chunks on one thread, so a mod's tick never ran while one of its generators was half way through a building. Here
 * generation runs on workers: a callback whose mod is generating a chunk is put off to a following tick (nothing is skipped, the calls keep their
 * order), at most a quarter of a second; then it waits for the chunk. Behind work the game can do without ({@link LegacyModLocks#inSpareTime}) it never
 * waits: that work is asked to end, and the callback stays put off until it has.
 */
public final class LegacyTickTurns {
    private LegacyTickTurns() {}

    /** The calls of one mod that were put off, and since when. Only the server thread touches it. */
    private static final class Waiting {
        final ArrayDeque<Runnable> calls = new ArrayDeque<>();
        long since;
    }

    /** So long a mod's tick callbacks wait for its world generator before the server thread stands in line for the lock. */
    private static final long WAIT_NANOS = 250_000_000L;
    private static final Map<LegacyModLocks.TickLock, Waiting> WAITING = new ConcurrentHashMap<>();

    /** Forgets put-off callbacks: the server they belong to is stopping. */
    public static void drop() {
        WAITING.clear();
        LateWrites.drop();
        FirstTickHold.drop();
        REFUSED_SINCE.clear();
    }

    /** The thread that runs a mod's tick callback now; written by the server thread only. */
    private static volatile Thread inCallback;

    /** Whether this thread is in a server or world tick callback of an old mod. */
    public static boolean running() {
        return inCallback == Thread.currentThread();
    }

    private static void call(Runnable call) {
        Thread before = inCallback;
        inCallback = Thread.currentThread();
        try {
            call.run();
        } finally {
            inCallback = before;
            if (before != Thread.currentThread()) LateWrites.over();
        }
    }

    /** The layer's own callbacks have no mod's state (the ones that hand a tick on to mods take each mod's turn then). */
    private static boolean ofLayer(Class<?> owner) {
        Module module = owner.getModule();
        return module.isNamed() && module == LegacyTickTurns.class.getModule();
    }

    /** Runs {@code call}, a tick callback of the mod that {@code owner} belongs to, now or in its turn. It must handle its own exceptions. */
    public static void run(Class<?> owner, Runnable call) {
        if (ofLayer(owner)) {
            call.run();
            return;
        }
        LegacyModLocks.TickLock lock = LegacyModLocks.ticks(owner);
        if (lock.tryLock()) {
            try {
                runWaiting(lock);
                call(call);
            } finally {
                lock.unlock();
            }
            return;
        }
        Waiting waiting = WAITING.computeIfAbsent(lock, k -> new Waiting());
        long now = System.nanoTime();
        if (waiting.calls.isEmpty()) waiting.since = now;
        waiting.calls.add(call);
        if (now - waiting.since < WAIT_NANOS || lock.askedBack()) return;
        boolean locked = lock.lockPatiently();
        try {
            runWaiting(lock);
        } finally {
            if (locked) lock.unlock();
        }
    }

    private static final Map<LegacyModLocks.TickLock, Long> REFUSED_SINCE = new ConcurrentHashMap<>();

    /**
     * {@link #run} for a callback that needs what surrounds it now (Beta's hooks: the player, the frame) and so cannot be kept: false when the mod is
     * generating a chunk and {@code call} did not run; the caller asks again on a following tick. The same quarter of a second applies.
     */
    public static boolean runNow(Class<?> owner, Runnable call) {
        if (ofLayer(owner)) {
            call.run();
            return true;
        }
        LegacyModLocks.TickLock lock = LegacyModLocks.ticks(owner);
        boolean locked = lock.tryLock();
        if (!locked) {
            long now = System.nanoTime();
            Long since = REFUSED_SINCE.putIfAbsent(lock, now);
            if (since == null || now - since < WAIT_NANOS || lock.askedBack()) return false;
            locked = lock.lockPatiently();
        }
        try {
            REFUSED_SINCE.remove(lock);
            call(call);
        } finally {
            if (locked) lock.unlock();
        }
        return true;
    }

    private static void runWaiting(LegacyModLocks.TickLock lock) {
        Waiting waiting = WAITING.get(lock);
        if (waiting == null) return;
        for (Runnable call; (call = waiting.calls.poll()) != null;) call(call);
    }
}
