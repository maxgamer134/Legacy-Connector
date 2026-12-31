package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.kylebeep.legacyconnector.core.RingLock;

/**
 * What an old mod's block does when a generator places it ({@code onBlockAdded}, its tile entity), judged by the block that is placed and not by who places it:
 * code that keeps something outside its place, or is not known yet, runs one call at a time over all mods. The generator that places it goes on beside others.
 * One lock for all of them, so that two blocks that place each other never wait for each other; it is taken last, after a mod's turn. A wait for it ends
 * without it only in a ring, as {@link RingLock} says.
 */
public final class PlacedCode {
    private static final RingLock ONE = new RingLock();
    /** By class: whether its code shares nothing. Only what is known for good. */
    private static final Map<Class<?>, Boolean> HARMLESS = new ConcurrentHashMap<>();
    /** By class name: the answer of {@link GenerationReader} for the class's own code. */
    private static final Map<String, Boolean> JUDGED = new ConcurrentHashMap<>();
    /** Set when the first generator may run beside others: until then the mods' turns do, as they always did. */
    private static volatile boolean on;
    private static volatile boolean settled;
    /** Calls that began before that. */
    private static final AtomicInteger WITHOUT = new AtomicInteger();

    private PlacedCode() {}

    static void judged(String type, boolean harmless) {
        JUDGED.put(type, harmless);
    }

    /** Whether generators may run beside each other: from now on every call here is guarded, and those from before are through. */
    static boolean ready() {
        if (settled) return true;
        on = true;
        return settled = WITHOUT.get() == 0;
    }

    static boolean harmless(Class<?> type) {
        Boolean known = HARMLESS.get(type);
        if (known != null) return known;
        for (Class<?> c = type; c != null && c != Object.class && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            Boolean own = JUDGED.get(c.getName());
            if (own == null) return false; // may still come
            if (own) continue;
            HARMLESS.put(type, false);
            return false;
        }
        HARMLESS.put(type, true);
        return true;
    }

    /** Runs code of {@code owner}, a block or a tile entity. */
    public static <T> T get(Object owner, Supplier<T> body) {
        return ofClass(owner.getClass(), body);
    }

    /** The same for the constructor of a class: there is no object to ask yet. */
    public static <T> T ofClass(Class<?> owner, Supplier<T> body) {
        if (!GenerationCall.running()) return body.get();
        if (!on) {
            WITHOUT.incrementAndGet(); // written before the switch is read again: one of the two sees the other
            try {
                if (!on) return body.get();
            } finally {
                WITHOUT.decrementAndGet();
            }
        }
        if (harmless(owner)) return body.get();
        ReentrantLock turn = ONE.enter();
        try {
            return body.get();
        } finally {
            if (turn != null) turn.unlock();
        }
    }

    public static void run(Object owner, Runnable body) {
        get(owner, () -> {
            body.run();
            return null;
        });
    }
}
