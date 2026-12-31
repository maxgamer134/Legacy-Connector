package org.kylebeep.legacyconnector.core.worldgen;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * One running call of an old mod's generation code, on the thread that runs it. It is opened right around the mod's code, inside whatever moves a step to
 * another thread, so nothing has to carry it there: whose worker it is (the game's, another mod's) does not matter. A call within a call (a generator that
 * makes the game generate another chunk on the same thread) is one of its own, and the outer one goes on after it.
 */
public final class GenerationCall {
    /** What is called. */
    public enum Kind {
        /** Decoration: generators, a dimension's population, biome decoration, structure pieces. */ DECORATION,
        /** A chunk provider making bare terrain. */ TERRAIN;

        private final AtomicInteger now = new AtomicInteger(), most = new AtomicInteger();
        private final LongAdder calls = new LongAdder();
    }

    private static final ThreadLocal<GenerationCall> CURRENT = new ThreadLocal<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(GenerationCall::report);
    }

    private final Kind kind;
    private final GenerationCall outer;

    private GenerationCall(Kind kind, GenerationCall outer) {
        this.kind = kind;
        this.outer = outer;
    }

    /**
     * Whether this thread is in the middle of an old mod's decoration, with a lock in hand or without. Such code reads the land as it is while it is
     * made: the heights the game's noise gives, and the chunks its step holds.
     */
    public static boolean running() {
        for (GenerationCall c = CURRENT.get(); c != null; c = c.outer) if (c.kind == Kind.DECORATION) return true;
        return false;
    }

    /** Runs a mod's generation code. */
    public static void run(Kind kind, Runnable body) {
        get(kind, () -> {
            body.run();
            return null;
        });
    }

    /** Runs a mod's generation code that answers something. */
    public static <T> T get(Kind kind, Supplier<T> body) {
        GenerationCall outer = CURRENT.get();
        boolean first = outer == null || outer.kind != kind; // a call within one of its kind is no second thread at work
        CURRENT.set(new GenerationCall(kind, outer));
        if (first) {
            kind.calls.increment();
            int now = kind.now.incrementAndGet();
            if (now > kind.most.get()) kind.most.accumulateAndGet(now, Math::max);
        }
        try {
            return body.get();
        } finally {
            if (first) kind.now.decrementAndGet();
            if (outer == null) CURRENT.remove();
            else CURRENT.set(outer);
        }
    }

    /** The most calls of a kind that ran at the same time since the server started. */
    public static int most(Kind kind) {
        return kind.most.get();
    }

    private static void report() {
        for (Kind kind : Kind.values()) {
            long calls = kind.calls.sumThenReset();
            int most = kind.most.getAndSet(kind.now.get());
            if (calls > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").info("Old mods' {}: {} calls, at most {} at the same time",
                    kind == Kind.TERRAIN ? "terrain" : "decoration", calls, most);
        }
    }
}
