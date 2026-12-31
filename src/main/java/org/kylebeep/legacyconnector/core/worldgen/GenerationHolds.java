package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.IntConsumer;

/**
 * Tells a mod that decorates chunks in parallel when a thread takes or gives back an old mod's turn. Such a mod lets a decoration wait for the one that
 * writes a chunk it reads. With an old mod's turn in hand that wait is for a thread which may want the same turn: it must not wait then.
 */
public final class GenerationHolds {
    private GenerationHolds() {}

    private static volatile IntConsumer listener;

    /** {@code changed} gets +1 on the thread that takes a turn (before it stands in line for it) and -1 when that thread gives it back. */
    public static void listen(IntConsumer changed) {
        listener = changed;
    }

    /** This thread takes a turn: what to close when it is over. The one who was told of the turn is told of its end. */
    static GenerationTurns.Turn take() {
        IntConsumer told = listener;
        if (told == null) return GenerationTurns.NONE;
        told.accept(1);
        return () -> told.accept(-1);
    }

    /** Runs {@code body} as one turn. */
    public static void during(Runnable body) {
        try (var turn = take()) {
            body.run();
        }
    }
}
