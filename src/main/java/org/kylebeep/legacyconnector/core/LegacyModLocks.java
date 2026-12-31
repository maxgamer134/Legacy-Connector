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
import java.util.function.Supplier;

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

        /** Wakes the thread that waits for the turn: on a full computer each look of its own costs a whole step of the system's timer. */
        @Override
        public void unlock() {
            super.unlock();
            Thread waits = pausing;
            if (waits != null) LockSupport.unpark(waits);
        }
    }

    private static final class OwnedLock extends ReentrantLock {
        private static final java.util.concurrent.atomic.AtomicLong MADE = new java.util.concurrent.atomic.AtomicLong();
        /** The order in which a call that needs the turns of several mods takes them. */
        final long number = MADE.incrementAndGet();
        /** A generator found the server thread waiting with the lock in hand: until that thread lets go, the others need not find it out again. */
        volatile boolean keptByServer;
        /** The worker the holder waited its full time for: until the holder lets go it does not wait for the same one again. */
        volatile Thread spent;
        /** The workers' turns while the holder waits for a chunk: without it they would all run the mod's code at once. */
        final LentLock lent = new LentLock();

        /** The threads in the middle of a call that keeps nothing of the mod's ({@link LegacyModLocks#beside}), and how many each is in. */
        final Map<Thread, Integer> beside = new ConcurrentHashMap<>();
        /** The holder runs the mod's tick, packet, command or event code: no generator beside it, with a turn or without. */
        volatile boolean alone;

        /** Whether another thread is in the middle of such a call, and does not stand still until this one is through. */
        boolean othersBeside() {
            if (beside.isEmpty()) return false;
            Thread self = Thread.currentThread();
            for (Thread t : beside.keySet()) if (t != self && !standsFor(t, self)) return true;
            return false;
        }

        /** For the mod's code that is no generator, which has the lock now: from here on nothing runs beside it (a few seconds are waited, as for a turn). */
        void standAlone() {
            if (getHoldCount() != 1) return; // in the middle of something of its own
            alone = true;
            if (!othersBeside()) return;
            Thread self = Thread.currentThread(), before = pausing;
            boolean server = isServerThread(self);
            if (server) pausing = self;
            try {
                for (long start = System.nanoTime(); othersBeside() && System.nanoTime() - start < lentNanos;) LockSupport.parkNanos(100_000L);
            } finally {
                if (server) pausing = before;
            }
        }

        /** Only the mod's code that is no generator asks this way ({@link TickLock}). */
        @Override
        public boolean tryLock() {
            if (!super.tryLock()) return false;
            if (getHoldCount() > 1) return true;
            alone = true;
            if (!othersBeside()) return true;
            unlock();
            return false;
        }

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

        /** Every wait of the server thread for a mod's turn is written down ({@link #serverWants}), whichever way it waits. */
        @Override
        public void lock() {
            if (isHeldByCurrentThread() || !isServerThread(Thread.currentThread())) {
                super.lock();
                standAlone();
                return;
            }
            OwnedLock before = serverWants;
            serverWants = this;
            try {
                super.lock();
            } finally {
                serverWants = before;
            }
            standAlone();
        }

        @Override
        public boolean tryLock(long time, TimeUnit unit) throws InterruptedException {
            if (isHeldByCurrentThread() || !isServerThread(Thread.currentThread())) return super.tryLock(time, unit);
            OwnedLock before = serverWants;
            serverWants = this;
            try {
                return super.tryLock(time, unit);
            } finally {
                serverWants = before;
            }
        }

        @Override
        public void unlock() {
            if (getHoldCount() == 1) {
                if (keptByServer) keptByServer = false;
                if (alone) alone = false;
                if (spent != null) spent = null;
            }
            super.unlock();
        }
    }

    /** The lock of the mod that {@code type} belongs to: its module (each legacy mod jar is a module of its own). */
    public static ReentrantLock of(Class<?> type) {
        return LOCKS.computeIfAbsent(key(type), k -> new OwnedLock());
    }

    /**
     * The lock of the old mod that has the class {@code name} ({@code a/B}), or null when no module beside {@code near}'s has its package. The class is not
     * loaded: it may be one for the client only, which a server refuses.
     */
    public static ReentrantLock ofNamed(String name, Class<?> near) {
        ModuleLayer layer = near.getModule().getLayer();
        int end = name.lastIndexOf('/');
        if (layer == null || end < 0) return null;
        String in = name.substring(0, end).replace('/', '.');
        Module module = having(in, layer);
        return module == null ? null : LOCKS.computeIfAbsent(module, k -> new OwnedLock());
    }

    private static Module having(String name, ModuleLayer layer) {
        for (Module module : layer.modules()) if (module.getPackages().contains(name)) return module;
        for (ModuleLayer up : layer.parents()) {
            Module module = having(name, up);
            if (module != null) return module;
        }
        return null;
    }

    /** The locks of all old mods: each has one from the start on ({@link org.kylebeep.legacyconnector.core.worldgen.GenerationReader}), not from its first call. */
    public static java.util.Collection<ReentrantLock> all() {
        return List.copyOf(LOCKS.values());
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
                if (generators.tryLock(5, TimeUnit.SECONDS)) {
                    ((OwnedLock) generators).standAlone();
                    return true;
                }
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
        if (GeneratorLock.heldHere()) { // a worker with this mod's turn may wait for that generator: only a wait that sees the ring can give way
            generating(lock, body);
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

    /**
     * {@link #generation(ReentrantLock, net.minecraft.server.level.ServerLevel, int, int, Runnable)} with the turns of several mods, for code that shares a field
     * with another mod's. Everybody takes them in the same order, whichever mod the generator is of: two such calls never wait for each other. Only a call within
     * a call may have a later one in its hands already; that ring is seen like the others, and one of its threads goes on without the turn it waits for.
     */
    public static void generation(java.util.Collection<ReentrantLock> locks, net.minecraft.server.level.ServerLevel level, int cx, int cz, Runnable body) {
        Runnable all = body;
        List<ReentrantLock> order = locks.stream().distinct().sorted(java.util.Comparator.comparingLong(l -> -((OwnedLock) l).number)).toList();
        for (ReentrantLock lock : order) { // from the last one inwards out
            Runnable inside = all;
            all = () -> generation(lock, level, cx, cz, inside);
        }
        all.run();
    }

    /**
     * Runs a call of a mod's generator that shares nothing with the mod's other calls ({@link org.kylebeep.legacyconnector.core.worldgen.GenerationPlan}): beside
     * them, and beside those that take turns. Only the mod's tick, packet, command and event code is kept apart from it, as from every generator: the call waits
     * in the mod's line while such code runs, and that code waits until the calls are through. While the server thread waits for a chunk in the middle of such
     * code, the calls go on, like the turns it lends.
     */
    public static void beside(ReentrantLock lock, Runnable body) {
        OwnedLock own = (OwnedLock) lock;
        Thread self = Thread.currentThread();
        if (own.isHeldByCurrentThread() || own.lent.isHeldByCurrentThread()) {
            generation(lock, body);
            return;
        }
        boolean first = own.beside.merge(self, 1, Integer::sum) == 1; // written before alone is read: one of the two sees the other
        try {
            if (first && own.alone && !lentToMe(own, inLentTurn())) {
                own.beside.remove(self);
                Turn turn = turn(own, Long.MAX_VALUE);
                own.beside.put(self, 1);
                if (turn != null) turn.unlock();
            }
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.beginRun();
            try {
                org.kylebeep.legacyconnector.core.worldgen.GenerationCall.run(org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind.DECORATION, body);
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.endRun();
            }
        } finally {
            own.beside.computeIfPresent(self, (t, n) -> n == 1 ? null : n - 1);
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
        boolean endsInRing = readWaits == self;
        if (endsInRing) readWaits = null; // what runs while this one waits is somebody else's
        // found out while this thread waited for something else: now the workers can have their turns
        for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread()) lock.keptByServer = false;
        closing = null;
        lender = self;
        long[] until = new long[1], looked = {System.nanoTime()};
        try {
            wait.accept(() -> {
                if (!done.getAsBoolean()) {
                    // seldom: such a ring stays as it is until this wait ends, so it does not matter when it is seen
                    if (!endsInRing || System.nanoTime() - looked[0] < LOOK_NANOS) return false;
                    looked[0] = System.nanoTime();
                    if (!generationStandsAt(self)) return false;
                    for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread() && lock.lent.isLocked()) lock.spent = lock.lent.holder();
                    throw IN_A_RING;
                }
                if (until[0] == 0) {
                    until[0] = System.nanoTime() + lentNanos;
                    closing = self;
                    lender = null;
                }
                if (!anyLentBy(self) && !anyBeside(self) && !RingLock.lentOut()) return true;
                if (System.nanoTime() - until[0] < 0) return false;
                for (OwnedLock lock : ALL) if (lock.isHeldByCurrentThread() && lock.lent.isLocked()) lock.spent = lock.lent.holder();
                return true;
            });
        } finally {
            lender = lentBefore;
            closing = closedBefore;
        }
    }

    private static final long LOOK_NANOS = TimeUnit.MILLISECONDS.toNanos(10);
    /** The thread whose next chunk wait is a read's ({@link #waitForRead}). */
    private static volatile Thread readWaits;
    /** Ends a read's wait. */
    private static final RuntimeException IN_A_RING = new RuntimeException("a generation worker stands at a monitor of the thread that waits for its chunk", null, false, false) {};

    /**
     * Runs {@code load}, in which the server thread waits for the chunk a mod's read asks for, and ends that wait where a thread in the middle of generation
     * stands at a Java monitor this thread has: a mod that reads a neighbour inside a {@code synchronized} method of its own, which its structures enter as
     * well. A monitor cannot be lent as a turn can, and it is not let go before the wait ends, so the worker never gets on; the game makes the chunks of a
     * world one after the other, and nothing would arrive any more. (Where another mod makes several at once, or the worker makes a chunk of another dimension,
     * this read's own chunk might have come without it. That counts all the same: the workers are shared, and enough of them at the monitor leave none.) A lock of {@code java.util.concurrent} and a class that is being initialised are no monitors: a ring through one of them is not seen.
     *
     * @return whether the chunk is there; false: the read finds nothing, as where a chunk is not loaded
     */
    public static boolean waitForRead(Runnable load) {
        Thread before = readWaits;
        readWaits = Thread.currentThread();
        try {
            load.run();
            return true;
        } catch (RuntimeException e) {
            if (e == IN_A_RING) return false;
            throw e;
        } finally {
            readWaits = before;
        }
    }

    /** Whether a thread in the middle of generation stands at a Java monitor of {@code self}, itself or behind others. */
    private static boolean generationStandsAt(Thread self) {
        return behind(ServerWork::threads, self, false, self, true) == Behind.SELF;
    }

    /** Whether {@code thread} stands still until workers are through: it waits for a chunk they make, or for the turns it lent them. */
    static boolean waitsForWorkers(Thread thread) {
        return thread != null && (thread == lender || thread == closing || thread == pausing
                || org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait.waits(thread));
    }

    /** Whether a generator that needs no turn still runs, of a mod whose own code {@code owner} is in the middle of. */
    private static boolean anyBeside(Thread owner) {
        for (OwnedLock lock : ALL) if (lock.alone && lock.holder() == owner && lock.othersBeside()) return true;
        return false;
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
            while (lock.lentOut() || lock.alone && lock.othersBeside()) {
                if (System.nanoTime() - start >= lentNanos) {
                    lock.spent = lock.lent.holder();
                    break;
                }
                // a worker that stands still may be waiting for this thread
                Thread worker = lock.lent.holder();
                if (worker == null || worker == lock.spent || worker.getState() == Thread.State.RUNNABLE) parkedSince = 0;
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
        if (isServerThread(self) && !GeneratorLock.heldHere()) {
            try {
                if (!own.tryLock(5, TimeUnit.SECONDS)) return null; // keeps its place in the line
                own.standAlone();
                return own::unlock;
            } catch (InterruptedException e) {
                self.interrupt();
                return null;
            }
        }
        Turn turn = turn(own, TimeUnit.SECONDS.toNanos(5));
        if (turn != null && own.isHeldByCurrentThread()) own.standAlone();
        return turn;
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

    /** The mod's lock the server thread stands in line for, perhaps with others in its hands. Written by the server thread only. */
    private static volatile OwnedLock serverWants;

    /**
     * Whether the server thread, which is not running, only waits for its turn in a mod, at a monitor or at a saved data turn that a running thread has: it goes on by itself, and gives back what it
     * holds. Not when that thread, or one it waits for, waits for {@code self} or for something else than a mod's turn (a chunk, perhaps the one {@code self}
     * makes): then somebody has to go on without a lock.
     */
    private static boolean serverTurnComes(Thread self, Thread server) {
        OwnedLock wanted = serverWants;
        if (wanted == null) {
            // no mod's turn: a generation monitor or a turn at saved data has one owner too
            var threads = java.lang.management.ManagementFactory.getThreadMXBean();
            var at = threads.getThreadInfo(server.threadId());
            long owner = at == null ? -1 : at.getLockOwnerId();
            if (owner < 0 || owner == self.threadId() || owner == server.threadId()) return false;
            for (var waits : WAITS.entrySet()) {
                if (waits.getKey().threadId() == owner) {
                    wanted = waits.getValue();
                    break;
                }
            }
            if (wanted == null) {
                var has = threads.getThreadInfo(owner);
                return has != null && has.getThreadState() == Thread.State.RUNNABLE;
            }
        }
        for (int steps = 0; wanted != null && steps < 64; steps++) {
            Thread holder = wanted.holder();
            if (holder == null) return true; // given back just now
            if (holder == self || isServerThread(holder)) return false;
            wanted = WAITS.get(holder);
            if (wanted == null) return holder.getState() == Thread.State.RUNNABLE;
        }
        return false;
    }

    /** Whether {@code holder} is the server thread and stands still for something that will not end by itself, as far as can be told. */
    private static boolean keeps(Thread holder) {
        return holder != null && holder != lender && holder != closing && holder != pausing && isServerThread(holder)
                && holder.getState() != Thread.State.RUNNABLE && !serverTurnComes(Thread.currentThread(), holder);
    }

    /** Whether {@code waiting} stands in line for a mod's turn or a {@link RingLock} that {@code holder} has, or that a thread has which stands in line for such a one. */
    static boolean standsFor(Thread waiting, Thread holder) {
        for (int steps = 0; waiting != null && steps < 64; steps++) {
            OwnedLock wanted = WAITS.get(waiting);
            if (wanted == null && isServerThread(waiting)) wanted = serverWants;
            if (wanted != null) waiting = wanted.holder();
            else {
                List<Thread> before = RingLock.standsBehind(waiting);
                if (before.contains(holder)) return true;
                waiting = before.isEmpty() ? null : before.get(0);
            }
            if (waiting == holder) return true;
        }
        return false;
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

    /**
     * The same for a ring that goes through a mod's generator: a thread that has it wants a mod's turn, whose holder waits for the generator. The one
     * that waits for a generator needs what it makes, so one of those that wait for a turn gives way: the one with the lowest id.
     */
    private static boolean yieldsToGenerator(OwnedLock lock, Thread self) {
        return !GeneratorLock.WAITS.isEmpty() && ring(turnHolders(lock), self, self.threadId(), false, new java.util.HashSet<>());
    }

    private static boolean ring(List<Thread> holders, Thread self, long lowest, boolean generator, java.util.Set<Thread> seen) {
        for (Thread holder : holders) {
            if (holder == self) {
                if (generator && lowest == self.threadId()) return true;
                continue;
            }
            if (seen.size() >= 64 || !seen.add(holder)) continue;
            GeneratorLock made = GeneratorLock.WAITS.get(holder);
            if (made != null) {
                if (ring(made.holders(), self, lowest, true, seen)) return true;
                continue;
            }
            OwnedLock next = WAITS.get(holder);
            if (next != null && ring(turnHolders(next), self, Math.min(lowest, holder.threadId()), generator, seen)) return true;
        }
        return false;
    }

    /** Who has the mod's turn: the holder, and the worker it lent it to. */
    private static List<Thread> turnHolders(OwnedLock lock) {
        Thread owner = lock.holder(), worker = lock.lent.holder();
        if (owner == null) return List.of();
        return worker == null || worker == owner ? List.of(owner) : List.of(owner, worker);
    }

    /** What the threads that have something stand behind, directly or through others. */
    enum Behind {
        /** Nothing seen: they go on by themselves. */
        NOTHING,
        /** Somebody who waits for a chunk: perhaps for the one the asking thread is in the middle of. */
        A_CHUNK_WAIT,
        /** A monitor or lock of the asking thread. */
        SELF
    }

    /** How long somebody in {@link Behind#A_CHUNK_WAIT} is given, without a break, before the asking thread does without. */
    static final long CHUNK_WAIT_NANOS = TimeUnit.SECONDS.toNanos(5);

    /**
     * What {@code from} waits for. The look goes from one thread to the next while all of them go on, so what it finds need never have been true at one time:
     * a ring counts only when {@link #stands} finds it again.
     *
     * @param from who has it now: asked once more before a ring counts
     * @param turns whether a mod's turn or a generator that {@code self} has counts too (one that wants a mod's turn at a generator sees a ring itself)
     * @param lends whose own chunk wait does not count, as it lends what it has; may be null
     */
    static Behind behind(Supplier<List<Thread>> from, Thread self, boolean turns, Thread lends) {
        return behind(from, self, turns, lends, false);
    }

    /** @param monitors whether of what {@code self} has only Java monitors count: they are never lent */
    private static Behind behind(Supplier<List<Thread>> from, Thread self, boolean turns, Thread lends, boolean monitors) {
        Behind out = Behind.NOTHING;
        var seen = new java.util.HashSet<Thread>();
        var todo = new java.util.ArrayDeque<>(from.get());
        var before = new java.util.HashMap<Long, Long>(); // who was found to wait for whom
        for (Thread thread : todo) before.put(thread.threadId(), NOBODY);
        while (!todo.isEmpty()) {
            Thread thread = todo.pop();
            if (thread == self || !seen.add(thread)) continue;
            if (thread != lends && waitsForWorkers(thread)) {
                out = Behind.A_CHUNK_WAIT;
                continue;
            }
            GeneratorLock made = GeneratorLock.WAITS.get(thread);
            OwnedLock turn = WAITS.get(thread);
            if (made != null || turn != null) {
                List<Thread> next = made != null ? made.holders() : turnHolders(turn);
                if (turns && next.contains(self) && stands(thread.threadId(), before, from, self, turns, monitors)) return Behind.SELF;
                for (Thread one : next) before.putIfAbsent(one.threadId(), thread.threadId());
                todo.addAll(next);
                continue;
            }
            long id = thread.threadId();
            for (int step = 0; step < 64; step++) {
                long owner = standsAt(id, self, monitors);
                if (owner == NOBODY) break;
                if (owner == self.threadId()) {
                    if (stands(id, before, from, self, turns, monitors)) return Behind.SELF;
                    break;
                }
                before.putIfAbsent(owner, id);
                id = owner;
                if (ownerWaitsForWorkers(owner)) {
                    out = Behind.A_CHUNK_WAIT;
                    break;
                }
                Thread waits = waiting(owner);
                if (waits != null) {
                    todo.add(waits);
                    break;
                }
            }
        }
        return out;
    }

    private static final long NOBODY = -1;
    /** Told the thread whose state is read next: the tests let it go on just then. */
    static java.util.function.LongConsumer looksAt;

    /** Who has the lock or monitor the thread stands at. */
    private static long standsAt(long id, Thread self, boolean monitors) {
        if (looksAt != null) looksAt.accept(id);
        var info = java.lang.management.ManagementFactory.getThreadMXBean().getThreadInfo(id);
        if (info == null || monitors && info.getLockOwnerId() == self.threadId() && info.getThreadState() != Thread.State.BLOCKED) return NOBODY;
        return info.getLockOwnerId();
    }

    /** Counted when a thread has written down in {@link #WAITS} what it stands in line for, before it does. */
    private static final java.util.concurrent.atomic.AtomicLong LINED_UP = new java.util.concurrent.atomic.AtomicLong();

    /**
     * Whether the ring from {@code last}, who waits for {@code self}, back to one of {@code from} is there at one time. It is followed from its end: {@code self}
     * gives nothing back meanwhile, so {@code last} stays where it is, so what {@code last} has stays taken, and so on. The first look goes the other way: a
     * thread it found in the way may have gone on before the next one stopped, or may only have lined up for a mod's turn, which it gives up by itself, between
     * the look at {@link #WAITS} and the one at its state.
     */
    private static boolean stands(long last, Map<Long, Long> before, Supplier<List<Thread>> from, Thread self, boolean turns, boolean monitors) {
        long next = self.threadId();
        for (long at = last; at != NOBODY; next = at, at = before.get(at)) {
            long linedUp = LINED_UP.get();
            Thread waits = waiting(at);
            if (waits != null) {
                if (next == self.threadId() && !turns) return false;
                GeneratorLock made = GeneratorLock.WAITS.get(waits);
                OwnedLock turn = WAITS.get(waits);
                if (!hasId(made != null ? made.holders() : turn != null ? turnHolders(turn) : List.of(), next)) return false;
            } else if (standsAt(at, self, monitors) != next || LINED_UP.get() != linedUp) {
                return false;
            }
        }
        return hasId(from.get(), next);
    }

    private static boolean hasId(List<Thread> threads, long id) {
        for (Thread thread : threads) if (thread.threadId() == id) return true;
        return false;
    }

    /** {@link #waitsForWorkers(Thread)} for a thread known by its id. */
    private static boolean ownerWaitsForWorkers(long id) {
        for (Thread thread : new Thread[] {lender, closing, pausing}) if (thread != null && thread.threadId() == id) return true;
        return org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait.waits(id);
    }

    /** The thread with this id when it stands in line for a mod's turn or a generator. */
    private static Thread waiting(long id) {
        for (Thread thread : GeneratorLock.WAITS.keySet()) if (thread.threadId() == id) return thread;
        for (Thread thread : WAITS.keySet()) if (thread.threadId() == id) return thread;
        return null;
    }

    /** Whether {@code holder} waits for a chunk and what it has may go to this thread meanwhile ({@link RingLock}). */
    static boolean lendsTo(Thread holder) {
        return holder == lender || org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait.waits(holder)
                || (holder == closing || holder == pausing) && inLentTurn();
    }

    static boolean onServerThread() {
        return isServerThread(Thread.currentThread());
    }

    /** {@code future.join()} for work that other workers do: what this thread has is lent to them, as while it waits for a chunk. */
    public static <T> T join(java.util.concurrent.CompletableFuture<T> future) {
        if (future.isDone()) return future.join();
        if (!onServerThread()) return org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait.join(future);
        lending(future::isDone, through -> {
            while (!through.getAsBoolean()) LockSupport.parkNanos(100_000L);
        });
        return future.join();
    }

    /** Stands in line for {@code lock}, {@code limit} nanoseconds at most: what gives it back, or null when the caller runs without one. */
    private static Turn turn(OwnedLock lock, long limit) {
        if (lock.isHeldByCurrentThread()) {
            lock.lock();
            return lock::unlock;
        }
        Thread self = Thread.currentThread();
        OwnedLock before = WAITS.put(self, lock);
        LINED_UP.incrementAndGet();
        try {
            return standInLine(lock, limit);
        } finally {
            if (before == null) WAITS.remove(self);
            else WAITS.put(self, before);
        }
    }

    private static Turn standInLine(OwnedLock lock, long limit) {
        Thread self = Thread.currentThread();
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
                    if (yieldsToGenerator(lock, self)) break;
                    parked = 0;
                    continue;
                }
                // only while what was found then still holds: a server thread that went on, or stands in line for a turn that is coming, is waited for
                if (lock.keptByServer && !lock.isHeldByCurrentThread() && keeps(lock.holder())) break;
                // looks again soon once it was found kept: the server thread that waits for a chunk runs for a moment now and then
                if (lock.tryLock(lock.keptByServer ? 1 : 50, TimeUnit.MILLISECONDS)) return lock::unlock;
                if (System.nanoTime() - start >= limit || yieldsInRing(lock, self) || yieldsToGenerator(lock, self)) break;
                // a server thread that holds the lock and keeps waiting (parked: for a chunk, perhaps this one) is not
                // going to release it; one that is running (building CustomOreGen's wireframes) or has its turn in another mod soon will
                Thread holder = lock.holder();
                parked = keeps(holder) ? parked + 1 : 0;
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
