package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * The first reads of a storage's saved data: one thread at a time for each name, or two first reads make two objects of one file. Not one lock for the
 * whole storage: a mod's {@code readFromNBT} may ask the world for tile entities and wait for their chunks, and the workers that make those chunks read
 * other data of the same storage (the structures of the dimension). Each then waited for the other for good.
 */
public final class SavedDataTurns {
    private static final class Turn extends ReentrantLock {
        Thread holder() {
            return getOwner();
        }
    }

    private final Map<String, Turn> turns = new ConcurrentHashMap<>();

    /**
     * Runs {@code read} when no other thread reads the data {@code name}. While the thread that reads it waits for the workers, or for the turn in a mod that this thread has, a worker that asks for the
     * same data reads it itself: the old game made the chunk in the middle of the read, and there it was read once more too.
     */
    public <T> T one(String name, Supplier<T> read) {
        Turn turn = turns.computeIfAbsent(name, n -> new Turn());
        boolean mine = false, interrupted = false;
        try {
            while (true) {
                try {
                    if (mine = turn.tryLock(20, TimeUnit.MILLISECONDS)) break;
                } catch (InterruptedException e) {
                    interrupted = true; // the data is wanted all the same
                }
                Thread reader = turn.holder();
                if (LegacyModLocks.waitsForWorkers(reader) || LegacyModLocks.standsFor(reader, Thread.currentThread())) break;
            }
            return read.get();
        } finally {
            if (mine) turn.unlock();
            if (interrupted) Thread.currentThread().interrupt();
        }
    }
}
