package org.kylebeep.legacyconnector.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The order in which threads work with one mod generator: one of them alone ("write"), or several lanes beside each other ("read"), first come first served.
 * It knows who has it and {@link LegacyModLocks} knows who waits for it, so a ring through a mod's turn is seen and the thread that wants the turn gives way.
 * A wait ends by the clock, which lets the speed of the computer choose the land, only behind somebody who has waited for a chunk for five seconds: that
 * chunk may be the one the waiting thread makes.
 */
public final class GeneratorLock {
    /** How often a thread in line looks for a ring. */
    private static final long LOOK_MILLIS = 50;
    private static final ThreadLocal<int[]> HELD = ThreadLocal.withInitial(() -> new int[1]);
    /** What each thread in line waits for. */
    static final Map<Thread, GeneratorLock> WAITS = new java.util.concurrent.ConcurrentHashMap<>();

    private static final class Ticket {
        final boolean write;

        Ticket(boolean write) {
            this.write = write;
        }
    }

    private final ArrayDeque<Ticket> line = new ArrayDeque<>();
    private final Map<Thread, Integer> readers = new HashMap<>();
    private Thread writer;
    private int writes;

    /** Whether this thread has any generator. */
    static boolean heldHere() {
        return HELD.get()[0] > 0;
    }

    synchronized List<Thread> holders() {
        List<Thread> out = new ArrayList<>(readers.keySet());
        if (writer != null) out.add(writer);
        return out;
    }

    /** Whether this thread has a lane's side: it can never get the other one. */
    public synchronized boolean reading() {
        return readers.containsKey(Thread.currentThread());
    }

    public void lockWrite() {
        acquire(true, false, Long.MAX_VALUE);
    }

    public void lockRead() {
        acquire(false, false, Long.MAX_VALUE);
    }

    /**
     * As {@link #lockWrite}, for a thread that can do without: false when a holder waits for something only this thread can give (a monitor it has, a chunk it
     * may be making), or when this thread is interrupted or waited {@code nanos}.
     */
    public boolean lockWriteUnlessStuck(long nanos) {
        return acquire(true, true, nanos);
    }

    public synchronized boolean tryWrite() {
        if (again(true)) return true;
        if (writer != null || !readers.isEmpty()) return false;
        take(true);
        return true;
    }

    public synchronized void unlockWrite() {
        if (writer != Thread.currentThread()) throw new IllegalMonitorStateException();
        HELD.get()[0]--;
        if (--writes == 0) {
            writer = null;
            notifyAll();
        }
    }

    public synchronized void unlockRead() {
        Thread self = Thread.currentThread();
        if (writer == self) { // taken by the one that had it alone
            unlockWrite();
            return;
        }
        if (!readers.containsKey(self)) throw new IllegalMonitorStateException();
        HELD.get()[0]--;
        if (readers.merge(self, -1, Integer::sum) == 0) readers.remove(self);
        notifyAll();
    }

    /** Takes it once more when this thread has it already. */
    private synchronized boolean again(boolean write) {
        Thread self = Thread.currentThread();
        if (writer == self) writes++;
        else if (!write && readers.containsKey(self)) readers.merge(self, 1, Integer::sum);
        else return false;
        HELD.get()[0]++;
        return true;
    }

    private void take(boolean write) {
        if (write) {
            writer = Thread.currentThread();
            writes = 1;
        } else {
            readers.put(Thread.currentThread(), 1);
        }
        HELD.get()[0]++;
    }

    private boolean free(Ticket ticket) {
        if (writer != null) return false;
        if (ticket.write) return readers.isEmpty() && line.peekFirst() == ticket;
        for (Ticket other : line) {
            if (other == ticket) return true;
            if (other.write) return false;
        }
        return false;
    }

    private boolean acquire(boolean write, boolean optional, long nanos) {
        if (again(write)) return true;
        Thread self = Thread.currentThread();
        Ticket ticket = new Ticket(write);
        GeneratorLock before = WAITS.put(self, this);
        boolean interrupted = false;
        long start = System.nanoTime();
        long chunkWait = 0;
        synchronized (this) {
            line.add(ticket);
        }
        try {
            while (true) {
                synchronized (this) {
                    if (!free(ticket)) {
                        try {
                            wait(LOOK_MILLIS);
                        } catch (InterruptedException e) {
                            interrupted = true;
                            if (optional) return false;
                        }
                    }
                    if (free(ticket)) {
                        take(write);
                        return true;
                    }
                }
                // outside this monitor: the look asks other generators for their holders
                if (!optional) continue;
                if (System.nanoTime() - start >= nanos) return false;
                var behind = LegacyModLocks.behind(this::holders, self, false, null);
                if (behind == LegacyModLocks.Behind.SELF) return false;
                if (behind == LegacyModLocks.Behind.NOTHING) chunkWait = 0;
                else if (chunkWait == 0) chunkWait = System.nanoTime();
                else if (System.nanoTime() - chunkWait >= LegacyModLocks.CHUNK_WAIT_NANOS) return false;
            }
        } finally {
            synchronized (this) {
                line.remove(ticket);
                notifyAll();
            }
            if (before == null) WAITS.remove(self);
            else WAITS.put(self, before);
            if (interrupted) self.interrupt();
        }
    }
}
