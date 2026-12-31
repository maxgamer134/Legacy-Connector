package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One lock per legacy mod. 1.7.10 ran world generation, packet handlers and commands on the server thread, so mods keep
 * the state they share between them in plain fields (CustomOreGen's per-world caches and wireframe buffers). Modern
 * generation runs on worker threads: a mod's generators, its server-side packet handlers and its commands hold its lock
 * so they do not run at the same time.
 *
 * <p>The server thread may hold a mod's lock while it waits for a chunk that a worker generates with that mod's generator
 * (a command reading a far block, a spawner in a tick handler asking for the height of a new chunk). The old game generated that chunk in the middle
 * of the call. So a thread that waits for a chunk lends the locks it holds ({@link #lending}): the workers run that mod's code meanwhile, one at a
 * time, and the thread goes on when the last of them is through. A worker that finds the lock held by a server thread that waits for anything else runs
 * unlocked instead of waiting for ever.
 */
public final class LegacyModLocks {
    private static final Map<Object, OwnedLock> LOCKS = new ConcurrentHashMap<>();

    /** Every lock made: one or two for each mod. */
    private static final List<OwnedLock> ALL = new CopyOnWriteArrayList<>();
    /** So long the lender, or a thread that holds another turn, waits for a lent one: two threads that want each other's must not stop the game. */
    static long lentNanos = TimeUnit.SECONDS.toNanos(5); // the tests shorten it

    private LegacyModLocks() {}

    /** A mod's turn, given back with {@link #unlock}. */
    @FunctionalInterface
    public interface Turn {
        void unlock();
    }

    private static final class LentLock extends ReentrantLock {
        LentLock() {
            super(true);
        }

        Thread holder() {
            return getOwner();
        }
    }

    private static final class OwnedLock extends ReentrantLock {
        /** A generator found the server thread waiting with the lock in hand: until that thread lets go, the others need not find it out again. */
        volatile boolean keptByServer;
        /** The worker the holder waited its full time for: until the holder lets go it does not wait for the same one again. */
        volatile Thread spent;
        /** The workers' turns while the holder waits for a chunk: without it they would all run the mod's code at once. */
        final LentLock lent = new LentLock();

        /** Fair: one generator after the other would keep the server thread waiting for a tick or chunk event. */
        OwnedLock() {
            super(true);
            ALL.add(this);
        }

        Thread holder() {
            return getOwner();
        }

        boolean serverInLine() {
            if (hasQueuedThreads()) for (Thread t : getQueuedThreads()) if (isServerThread(t)) return true;
            return false;
        }

        /** Whether a worker has a lent turn that the holder still waits for. */
        boolean lentOut() {
            Thread worker = lent.holder();
            return worker != null && worker != spent;
        }

        @Override
        public void unlock() {
            if (getHoldCount() == 1) {
                if (keptByServer) keptByServer = false;
                if (spent != null) spent = null;
            }
            super.unlock();
        }
    }

    /** The lock of the mod that {@code type} belongs to: its module (each legacy mod jar is a module of its own). */
    public static ReentrantLock of(Class<?> type) {
        return LOCKS.computeIfAbsent(key(type), k -> new OwnedLock());
    }

    private static Object key(Class<?> type) {
        Module module = type.getModule();
        return module.isNamed() ? module : type.getClassLoader() != null ? type.getClassLoader() : LegacyModLocks.class;
    }

    private static final Map<Object, TickLock> TICKS = new ConcurrentHashMap<>();

    /**
     * What a mod's server and world tick handlers hold: its world generators' lock and one that the {@code populate} of its own dimensions holds. That one is
     * apart because chunk events take the first on the server thread, which would stand still for a whole populated chunk each time.
     */
    public static final class TickLock {
        private final ReentrantLock population = new OwnedLock();
        private final ReentrantLock generators;

        private TickLock(ReentrantLock generators) {
            this.generators = generators;
        }

        public boolean tryLock() {
            if (!population.tryLock()) return false;
            if (generators.tryLock()) return true;
            population.unlock();
            return false;
        }

        /**
         * Whether a thread that works in its spare time ({@link LegacyModLocks#inSpareTime}) has the mod's turn: it is asked to give it back, and the caller
         * does not stand in line for it.
         */
        public boolean askedBack() {
            Thread working = spare;
            if (working == null || ((OwnedLock) generators).holder() != working) return false;
            spareAsked = true;
            return true;
        }

        /** Stands in line for both, a few seconds at most (a generator that waits for the server thread must not stop the game). */
        public boolean lockPatiently() {
            try {
                if (!population.tryLock(5, TimeUnit.SECONDS)) return false;
                if (generators.tryLock(5, TimeUnit.SECONDS)) return true;
                population.unlock();
            } catch (InterruptedException e) {
                if (population.isHeldByCurrentThread()) population.unlock();
                Thread.currentThread().interrupt();
            }
            return false;
        }

        public void unlock() {
            generators.unlock();
            population.unlock();
        }
    }

    /** The thread that runs mods' code for something the game can do without for now. Else null. */
    private static volatile Thread spare;
    /** A mod's tick found its turn taken by {@link #spare}. */
    private static volatile boolean spareAsked;

    /** Runs {@code body}, work of one thread at a time that asks {@link #spareTimeOver} again and again and ends when it is told so. */
    public static void inSpareTime(Runnable body) {
        spareAsked = false;
        spare = Thread.currentThread();
        try {
            body.run();
        } finally {
            spare = null;
            spareAsked = false;
        }
    }

    /** Whether this thread works {@link #inSpareTime} and the server thread wants what it holds. */
    public static boolean spareTimeOver() {
        if (Thread.currentThread() != spare) return false;
        if (spareAsked) return true;
        for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread() && lock.serverInLine()) return true;
        return false;
    }

    /** The tick lock of the mod that {@code type} belongs to. */
    public static TickLock ticks(Class<?> type) {
        TickLock known = TICKS.get(key(type));
        return known != null ? known : TICKS.computeIfAbsent(key(type), k -> new TickLock(of(type)));
    }

    /** The lock of the mod whose code {@code object} is. */
    public static ReentrantLock of(Object object) {
        return of(object.getClass());
    }

    /** Runs server-thread code of a mod under its lock. */
    public static void serverSide(ReentrantLock lock, Runnable body) {
        if (lock == null) {
            body.run();
            return;
        }
        lock.lock();
        try {
            body.run();
        } finally {
            lock.unlock();
        }
    }

    /**
     * {@link #generation(ReentrantLock, Runnable)} for chunk {@code cx, cz} of {@code level}: workers waiting for the lock take their turn
     * nearest a player first ({@link org.kylebeep.legacyconnector.core.worldgen.GenerationTurns}), so an arriving player's chunks are
     * decorated before the rest of the view distance.
     */
    public static void generation(ReentrantLock lock, net.minecraft.server.level.ServerLevel level, int cx, int cz, Runnable body) {
        if (lock == null) {
            generation(lock, body);
            return;
        }
        try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(lock, level, cx, cz)) {
            generation(lock, body);
        }
    }

    /** Runs a mod's world generator (on a generation worker) under its lock, unless the server thread keeps it. */
    public static void generation(ReentrantLock lock, Runnable body) {
        generating(lock, () -> {
            // what the generator places past its region is queued when it has returned, with what it filled in by then
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.beginRun();
            try {
                body.run();
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.endRun();
            }
        });
    }

    /**
     * The {@code populate} of a mod dimension's own chunk provider, apart from the tick handlers of the mod that wrote it ({@link TickLock}): they do not
     * run in the middle of a building it registers somewhere before the first block stands. Take it before any lock of the generator.
     */
    public static void population(Object provider, net.minecraft.server.level.ServerLevel level, int cx, int cz, Runnable body) {
        if (provider.getClass().getName().startsWith("legacyconnector.")) { // the old game's own class: no mod's state
            body.run();
            return;
        }
        ReentrantLock lock = ticks(provider.getClass()).population;
        try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(lock, level, cx, cz)) {
            generating(lock, body);
        }
    }

    /** The server thread while it waits for a chunk: any worker may take a turn of the mods whose locks it holds. Else null. */
    private static volatile Thread lender;
    /** The server thread when its chunk is there and it waits for the turns it lent: only a worker in the middle of one gets another. Else null. */
    private static volatile Thread closing;
    /** The server thread while it waits in {@link #pause} for the worker in a lent turn: it goes on soon, nobody runs unlocked because of it. Else null. */
    private static volatile Thread pausing;

    /**
     * Runs {@code wait}, in which this thread waits for a chunk: what it holds is lent to the workers that make the chunk. {@code wait} has to go on until
     * the condition it is given holds: {@code done}, and no worker is in the middle of a lent turn any more (five seconds at most).
     */
    public static void lending(BooleanSupplier done, Consumer<BooleanSupplier> wait) {
        Thread self = Thread.currentThread(), lentBefore = lender, closedBefore = closing;
        // found out while this thread waited for something else: now the workers can have their turns
        for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread()) lock.keptByServer = false;
        closing = null;
        lender = self;
        long[] until = new long[1];
        try {
            wait.accept(() -> {
                if (!done.getAsBoolean()) return false;
                if (until[0] == 0) {
                    until[0] = System.nanoTime() + lentNanos;
                    closing = self;
                    lender = null;
                }
                if (!anyLentBy(self)) return true;
                if (System.nanoTime() - until[0] < 0) return false;
                for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread() && lock.lent.isLocked()) lock.spent = lock.lent.holder();
                return true;
            });
        } finally {
            lender = lentBefore;
            closing = closedBefore;
        }
    }

    /** Whether {@code thread} stands still until workers are through: it waits for a chunk they make, or for the turns it lent them. */
    static boolean waitsForWorkers(Thread thread) {
        return thread != null && (thread == lender || thread == closing || thread == pausing
                || org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait.waits(thread));
    }

    private static boolean anyLentBy(Thread owner) {
        for (OwnedLock lock : ALL) if (lock.lentOut() && lock.holder() == owner) return true;
        return false;
    }

    /**
     * The lending thread runs a mod's handler itself (a chunk event, posted by the work it does while it waits): the lent turns stop until the handler is
     * through, and it starts when the worker that has one is.
     */
    private static Turn pause(OwnedLock lock) {
        Thread lentBefore = lender, closedBefore = closing;
        lender = null;
        closing = null;
        long start = System.nanoTime(), parkedSince = 0;
        pausing = Thread.currentThread();
        try {
            while (lock.lentOut()) {
                if (System.nanoTime() - start >= lentNanos) {
                    lock.spent = lock.lent.holder();
                    break;
                }
                // a worker that stands still may be waiting for this thread
                Thread worker = lock.lent.holder();
                if (worker == null || worker.getState() == Thread.State.RUNNABLE) parkedSince = 0;
                else if (parkedSince == 0) parkedSince = System.nanoTime();
                else if (System.nanoTime() - parkedSince > TimeUnit.MILLISECONDS.toNanos(200)) break;
                LockSupport.parkNanos(100_000L);
            }
        } finally {
            pausing = null;
        }
        return () -> {
            closing = closedBefore;
            lender = lentBefore;
        };
    }

    /**
     * Takes a mod's turn for one of its event handlers: five seconds at most (a handler that waits on a chunk must not stop the game), at once when the
     * holder waits for a chunk itself.
     *
     * @return what the caller unlocks afterwards, or null when the handler has to run without a lock
     */
    public static Turn forHandler(ReentrantLock lock) {
        OwnedLock own = (OwnedLock) lock;
        Thread self = Thread.currentThread();
        if (own.isHeldByCurrentThread() && (lender == self || closing == self)) return pause(own);
        if (isServerThread(self)) {
            try {
                return own.tryLock(5, TimeUnit.SECONDS) ? own::unlock : null; // keeps its place in the line
            } catch (InterruptedException e) {
                self.interrupt();
                return null;
            }
        }
        return turn(own, TimeUnit.SECONDS.toNanos(5));
    }

    private static void generating(ReentrantLock lock, Runnable body) {
        org.kylebeep.legacyconnector.core.worldgen.GenerationHolds.during(() -> {
            Turn turn = turn((OwnedLock) lock, Long.MAX_VALUE);
            try {
                org.kylebeep.legacyconnector.core.worldgen.GenerationCall.run(org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind.DECORATION, body);
            } finally {
                if (turn != null) turn.unlock();
            }
        });
    }

    /** Whether this thread is in the middle of a lent turn, of any mod. */
    private static boolean inLentTurn() {
        for (OwnedLock lock : ALL) if (lock.lent.isHeldByCurrentThread()) return true;
        return false;
    }

    /** Whether this thread runs a legacy mod's code under a mod's lock (a generator, a population handler). Looks at every lock: not for hot paths. */
    public static boolean holdsAny() {
        for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread() || lock.lent.isHeldByCurrentThread()) return true;
        return false;
    }

    /** Whether {@code lock} is lent to this thread now, which had a lent turn already or not ({@code inside}) before it asked for this one. */
    private static boolean lentToMe(OwnedLock lock, boolean inside) {
        Thread holder = lock.holder();
        if (holder == null || holder == Thread.currentThread()) return false;
        return holder == lender || holder == closing && inside;
    }

    /** What each thread stands in line for, in {@link #turn}. */
    private static final Map<Thread, OwnedLock> WAITS = new ConcurrentHashMap<>();

    /**
     * Whether {@code self} waits in a ring: the holder of {@code lock} waits for a mod's lock whose holder waits, and so on back to {@code self} (a generator of
     * one mod that calls into another mod's, while that one's calls into the first). Nobody in it would ever go on. One of the ring runs without the lock, the
     * others then get theirs; all of them see the same ring, so the thread with the lowest id is the one.
     */
    private static boolean yieldsInRing(OwnedLock lock, Thread self) {
        long lowest = self.threadId();
        Thread holder = lock.holder();
        for (int steps = 0; holder != null && steps < 64; steps++) {
            if (holder == self) return steps > 0 && lowest == self.threadId();
            lowest = Math.min(lowest, holder.threadId());
            OwnedLock next = WAITS.get(holder);
            if (next == null) return false;
            holder = next.holder();
        }
        return false;
    }

    /** Stands in line for {@code lock}, {@code limit} nanoseconds at most: what gives it back, or null when the caller runs without one. */
    private static Turn turn(OwnedLock lock, long limit) {
        if (lock.isHeldByCurrentThread()) {
            lock.lock();
            return lock::unlock;
        }
        Thread self = Thread.currentThread();
        OwnedLock before = WAITS.put(self, lock);
        try {
            return standInLine(lock, limit);
        } finally {
            if (before == null) WAITS.remove(self);
            else WAITS.put(self, before);
        }
    }

    private static Turn standInLine(OwnedLock lock, long limit) {
        long start = System.nanoTime();
        try {
            if (lock.lent.isHeldByCurrentThread()) {
                lock.lent.lock();
                return lock.lent::unlock;
            }
            int parked = 0;
            boolean inside = inLentTurn();
            while (true) {
                if (lentToMe(lock, inside)) {
                    if (lock.lent.tryLock(50, TimeUnit.MILLISECONDS)) {
                        // the chunk may have come while this one stood in line: then the turn is the holder's again
                        if (lentToMe(lock, inside)) return lock.lent::unlock;
                        lock.lent.unlock();
                    }
                    if (System.nanoTime() - start >= (holdsAny() ? Math.min(limit, lentNanos) : limit)) break;
                    parked = 0;
                    continue;
                }
                if (lock.keptByServer && !lock.isHeldByCurrentThread()) break;
                if (lock.tryLock(50, TimeUnit.MILLISECONDS)) return lock::unlock;
                if (System.nanoTime() - start >= limit || yieldsInRing(lock, Thread.currentThread())) break;
                // a server thread that holds the lock and keeps waiting (parked: for a chunk, perhaps this one) is not
                // going to release it; one that is running (building CustomOreGen's wireframes) will
                Thread holder = lock.holder();
                boolean waiting = holder != null && holder != lender && holder != closing && holder != pausing && isServerThread(holder)
                        && holder.getState() != Thread.State.RUNNABLE;
                parked = waiting ? parked + 1 : 0;
                if (parked >= 4) {
                    lock.keptByServer = true;
                    if (lock.holder() != holder) lock.keptByServer = false; // let go just now
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    /** Stands for the server thread in tests, which have no server. */
    static Thread serverForTests;

    private static boolean isServerThread(Thread thread) {
        if (serverForTests != null) return serverForTests == thread;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && server.getRunningThread() == thread;
    }
}
