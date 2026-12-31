package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One thread at a time for something that generation workers share, however long the one before takes: a time limit would let the speed of the computer choose
 * what is built. While the holder waits for a chunk the others take turns ({@link #lent}), as with the mods' locks; a thread the holder waits for in a ring goes
 * on without. By the clock a wait ends only for the server thread, after a few seconds, since the holder may want it for something no lock shows, and behind a
 * holder who has waited for a chunk for five seconds, since that chunk may be the one the waiting thread makes.
 */
public final class RingLock extends ReentrantLock {
    private static final long LOOK_MILLIS = 50;
    static long serverNanos = TimeUnit.SECONDS.toNanos(5); // the tests shorten it
    /** What this thread has. */
    private static final ThreadLocal<List<RingLock>> MINE = ThreadLocal.withInitial(ArrayList::new);

    /** The lock each thread stands at. */
    private static final java.util.Map<Thread, RingLock> AT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Who has the lock the thread stands at (its owner, and the worker it is lent to), or nobody: it goes on when they are through. */
    static List<Thread> standsBehind(Thread waiting) {
        RingLock at = AT.get(waiting);
        return at == null ? List.of() : at.holders();
    }

    /** Taken one at a time by the workers that go on while the holder waits for them. */
    private final transient Lent lent = new Lent();

    private static final class Lent extends ReentrantLock {
        Thread holder() {
            return getOwner();
        }
    }

    Thread holder() {
        return getOwner();
    }

    private List<Thread> holders() {
        List<Thread> out = new ArrayList<>(2);
        Thread owner = getOwner(), worker = lent.holder();
        if (owner != null) out.add(owner);
        if (worker != null) out.add(worker);
        return out;
    }

    /** What to unlock, or null when this thread goes on without. */
    public ReentrantLock enter() {
        return enter(LegacyModLocks.onServerThread() ? serverNanos : Long.MAX_VALUE);
    }

    /** The same with a limit of its own, for what decides nothing about the land. */
    public ReentrantLock enter(long nanos) {
        Thread self = Thread.currentThread();
        if (lent.isHeldByCurrentThread()) {
            lent.lock();
            return lent;
        }
        if (isHeldByCurrentThread()) {
            lock();
            return this;
        }
        long start = System.nanoTime();
        long chunkWait = 0;
        boolean interrupted = false;
        AT.put(self, this);
        try {
            while (true) {
                try {
                    if (tryLock(LOOK_MILLIS, TimeUnit.MILLISECONDS)) {
                        MINE.get().add(this);
                        return this;
                    }
                    Thread holder = getOwner();
                    if (holder != null && LegacyModLocks.lendsTo(holder) && lent.tryLock(LOOK_MILLIS, TimeUnit.MILLISECONDS)) {
                        if (getOwner() == holder && LegacyModLocks.lendsTo(holder)) return lent;
                        lent.unlock(); // the holder goes on: back into the main line
                    }
                } catch (InterruptedException e) {
                    interrupted = true; // the game stops its workers this way; what they are in the middle of is still built one after the other
                }
                if (System.nanoTime() - start >= nanos) return null;
                var behind = LegacyModLocks.behind(this::holders, self, true, getOwner());
                if (behind == LegacyModLocks.Behind.SELF) return null;
                // somebody behind whom the holder stands waits for a chunk, perhaps for the one this thread makes
                if (behind == LegacyModLocks.Behind.NOTHING) chunkWait = 0;
                else if (chunkWait == 0) chunkWait = System.nanoTime();
                else if (System.nanoTime() - chunkWait >= LegacyModLocks.CHUNK_WAIT_NANOS) return null;
            }
        } finally {
            AT.remove(self);
            if (interrupted) self.interrupt();
        }
    }

    @Override
    public void unlock() {
        if (getHoldCount() == 1) MINE.get().remove(this);
        super.unlock();
    }

    /** Whether a worker is in the middle of a turn this thread lent it. */
    static boolean lentOut() {
        for (RingLock lock : MINE.get()) if (lock.lent.isLocked()) return true;
        return false;
    }

    /** This thread has the chunk it waited for: it goes on when the workers it lent its turns to are through (five seconds at most, they may want something it has). */
    public static void takeBack() {
        long start = System.nanoTime();
        while (lentOut() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) LockSupport.parkNanos(100_000L);
    }
}
