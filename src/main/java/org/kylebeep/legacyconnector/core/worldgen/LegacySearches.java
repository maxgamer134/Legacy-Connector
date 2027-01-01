package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.core.ReadyChunks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bounds what a mod generator's own structure search ({@code getNearestStructurePos}, {@code findClosestStructure}) may cost the server thread, where
 * {@code /locate} and eyes of ender run it. Its code cannot be stopped from outside, so it runs out of chunks instead: after {@link #MAX_CHUNKS} loaded
 * ones, the chunks it still asks for read as not loaded, and it ends as over unknown land. The answer of such a search is kept for the next questions
 * from about the same place. No clock ends a search or keeps its answer: a slow machine must answer what a fast one does. One log line for each
 * generator and structure name, for a search that was cut off or took more than {@link #SLOW_MILLIS}.
 *
 * <p>All searches one action sets off (below) share those chunks, and what a player's searches load counts in a window of its own, which is asked only
 * before a search starts. A search that begins with fewer chunks than a whole one still goes over the land that is loaded; its answer is not kept.
 *
 * <p>Also the bounds of one explicit action of legacy code on the server thread ({@link #action}: a command, a player's packet or click, a teleporter
 * placing a traveller), inside which a read of a chunk nobody has loaded loads it, as every read did in the old game. What one player asks for in a row
 * shares a second bound ({@link PlayerLoads}).
 */
public final class LegacySearches {
    static final int MAX_CHUNKS = 64;
    static final long SLOW_MILLIS = 5_000;
    /** After so many chunks for one handler of the server's start the log names the mod. */
    static final int MANY_AT_START = 100;
    /** A remembered answer serves a question from no further than this away: the walk to the place where the next eye is thrown. */
    static final int NEAR = 256;

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    private static final ThreadLocal<Budget> RUNNING = new ThreadLocal<>();
    private static final ThreadLocal<Budget> ACTION = new ThreadLocal<>();
    /** Set while the thread waits for a chunk ({@link #suspended}). */
    private static final ThreadLocal<Boolean> WAITING = new ThreadLocal<>();
    private static final Map<Object, Map<String, Answer>> CUT_OFF = new WeakHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private LegacySearches() {}

    private static final class Budget {
        final int maxChunks;
        final long maxMillis;
        /** The kind of action, null for a structure search. */
        final Action kind;
        /** The player whose packet or click it is, null when nobody's. */
        final PlayerLoads player;
        /** The action this one runs inside, or null. */
        final Budget outer;
        final long start = System.nanoTime();
        /** The time spent in structure searches: it is not the action's. */
        long searching;
        /** What the searches of the outermost action have loaded together. */
        int searched;
        int loaded;
        /** The mod whose handler for the server's start it is, and every chunk that one waited for: those it read, those it wrote into and those of a command it ran. */
        String mod;
        int waited;
        boolean refused;

        Budget(int maxChunks) {
            this(maxChunks, Long.MAX_VALUE, null, null, null);
        }

        Budget(int maxChunks, long maxMillis, Action kind, PlayerLoads player, Budget outer) {
            this.outer = outer;
            this.maxChunks = maxChunks;
            this.maxMillis = maxMillis;
            this.kind = kind;
            this.player = player;
        }

        boolean take() {
            if (loaded >= maxChunks || millis() > maxMillis) {
                refused = true;
                return false;
            }
            if (player != null && !player.take(kind)) return false; // reported there
            loaded++;
            return true;
        }

        long millis() {
            return (System.nanoTime() - start - searching) / 1_000_000L;
        }

        Budget outermost() {
            Budget b = this;
            while (b.outer != null) b = b.outer;
            return b;
        }
    }

    private record Answer(int x, int z, Object found) {}

    /** Runs a generator's search; {@code repeatable} is false for one that must not answer the same structure twice (maps to unexplored ones). */
    @SuppressWarnings("unchecked")
    public static <T> T run(Object generator, String name, int x, int z, boolean repeatable, Supplier<T> search) {
        if (RUNNING.get() != null) return search.get(); // a search inside a search shares its budget
        if (repeatable) {
            synchronized (CUT_OFF) {
                Answer known = CUT_OFF.getOrDefault(generator, Map.of()).get(name);
                if (known != null && Math.abs((long) known.x - x) <= NEAR && Math.abs((long) known.z - z) <= NEAR) return (T) known.found;
            }
        }
        Budget action = ACTION.get();
        Budget budget = new Budget(chunksFor(action));
        RUNNING.set(budget);
        T found;
        try {
            found = search.get();
        } finally {
            RUNNING.remove();
            if (action != null) {
                action.outermost().searched += budget.loaded;
                if (action.player != null) action.player.searched(budget.loaded);
                long took = System.nanoTime() - budget.start;
                for (Budget b = action; b != null; b = b.outer) b.searching += took;
            }
        }
        long millis = budget.millis();
        boolean kept = budget.refused && repeatable && budget.maxChunks == MAX_CHUNKS;
        if (kept) {
            synchronized (CUT_OFF) {
                CUT_OFF.computeIfAbsent(generator, g -> new ConcurrentHashMap<>()).put(name, new Answer(x, z, found));
            }
        }
        if ((budget.refused || millis > SLOW_MILLIS) && REPORTED.add(generator.getClass().getName() + ":" + name)) {
            LOG.warn("The search of {} for the structure {} took {} ms and loaded {} chunks{}; answer: {}{}", generator.getClass().getName(), name, millis,
                    budget.loaded, budget.refused ? ", and got no more" : "", found == null ? "none" : "found", kept ? ", kept for searches from nearby" : "");
        }
        return found;
    }

    /** What a search that starts now may load: a whole search's chunks, less what the action's earlier ones took; none while the player's window is full. */
    private static int chunksFor(Budget action) {
        if (action == null) return MAX_CHUNKS;
        int left = Math.max(0, MAX_CHUNKS - action.outermost().searched);
        return left > 0 && action.player != null && !action.player.maySearch() ? 0 : left;
    }

    /**
     * Whether legacy code may load a chunk now: always outside such a search or action, and inside while it is within its bounds. Never while the caller
     * has a monitor that the chunk's own generation may need ({@link GenerationMonitors}).
     */
    public static boolean mayLoad(ServerLevel level, int chunkX, int chunkZ) {
        return ReadyChunks.ready(level, chunkX, chunkZ) || !GenerationMonitors.heldHere() && (RUNNING.get() == null && ACTION.get() == null || take());
    }

    /** While a search runs, the count it began with alone decides, also inside a click, a packet or a command: those have a clock and fewer chunks. */
    static boolean take() {
        Budget search = RUNNING.get();
        if (search != null) return search.take();
        Budget action = ACTION.get();
        return action == null || action.take();
    }

    // ------------------------------------------------------------------ one explicit action

    /** What kind of action legacy code runs for, with the chunks it may load and how long that may take. */
    public enum Action {
        /** A command or a packet of a player. */
        REQUEST(MAX_CHUNKS, SLOW_MILLIS),
        /** A click with an item or on a block: common, and mostly near the player; a teleporting item looks at its few destination chunks. */
        CLICK(16, 2_000),
        /** A teleporter placing a traveller: the old game's portal search looked 128 blocks around (17 by 17 chunks), mods' own up to 200 (26 by 26). */
        ARRIVAL(700, 30_000),
        /** A mod reading back what it saved by position ({@link ReloadWindow}): every loader of a world at once. */
        RELOAD(700, 30_000),
        /**
         * The handler of one mod for one of the server's start events ({@link #starting}). No clock: a slow machine must give the mod the land a fast one does.
         * The number only ends a scan of the whole world; the others' handlers have theirs.
         */
        START(700, Long.MAX_VALUE);

        final int chunks;
        final long millis;

        Action(int chunks, long millis) {
            this.chunks = chunks;
            this.millis = millis;
        }
    }

    /** Runs {@code work} with reads of unloaded chunks loading them, within the action's bounds; an action inside another one has its own. */
    public static <T> T action(Action kind, Supplier<T> work) {
        return action(kind, (PlayerLoads) null, work);
    }

    /** An action inside one of a player's (the command or the teleporter a packet runs) counts as the player's too. */
    static <T> T action(Action kind, PlayerLoads player, Supplier<T> work) {
        return action(kind, player, null, work);
    }

    /** @param mod whose handler it is, for {@link Action#START} */
    private static <T> T action(Action kind, PlayerLoads player, String mod, Supplier<T> work) {
        Budget outer = ACTION.get();
        Budget budget = new Budget(kind.chunks, kind.millis, kind, player != null || outer == null ? player : outer.player, outer);
        budget.mod = mod;
        ACTION.set(budget);
        try {
            return work.get();
        } finally {
            if (outer == null) ACTION.remove();
            else ACTION.set(outer);
            if (kind == Action.RELOAD && budget.loaded > 0) {
                LOG.info("Legacy code read back what it saved by position: {} chunk(s) loaded in {} ms", budget.loaded, budget.millis());
            }
            if (mod != null) {
                if (budget.waited > 0) LOG.info("{} used land nobody had loaded while the server started: {} chunk(s) loaded or made in {} ms", mod, budget.waited, budget.millis());
                if (budget.refused && REPORTED.add("start:" + mod)) {
                    LOG.warn("{} read more unloaded chunks in one of the server's start events than it may load ({}); the others read as empty", mod, budget.loaded);
                }
            } else if (budget.refused && REPORTED.add("action:" + kind)) {
                LOG.warn("Legacy code run for one {} read more unloaded chunks than it may load ({} loaded, {} ms); the others read as empty",
                        kind.name().toLowerCase(java.util.Locale.ROOT), budget.loaded, budget.millis());
            }
        }
    }

    public static void action(Action kind, Runnable work) {
        action(kind, () -> {
            work.run();
            return null;
        });
    }

    /**
     * A mod's own handler for the server's start (FML's about-to-start, starting and started events). It runs once, on the server thread, before the first tick,
     * and the old game loaded or made every chunk it read. One call for each mod: what one loads is not taken from the next.
     */
    public static void starting(String mod, Runnable handler) {
        action(Action.START, null, mod, () -> {
            handler.run();
            return null;
        });
    }

    /** Whether this thread runs such a handler, or an action inside one (a command it executes); not while it waits for a chunk. */
    public static boolean starting() {
        return startHandler() != null;
    }

    private static Budget startHandler() {
        for (Budget b = ACTION.get(); b != null; b = b.outer) if (b.kind == Action.START) return b;
        return null;
    }

    /** A packet or command of a player: what it loads counts in the player's window. */
    public static <T> T request(net.minecraft.world.entity.player.Player player, Supplier<T> work) {
        return action(Action.REQUEST, PlayerLoads.of(player), work);
    }

    public static void request(net.minecraft.world.entity.player.Player player, Runnable work) {
        request(player, () -> {
            work.run();
            return null;
        });
    }

    /** The player whose window a command counts in: null for an operator's, a command block's and the console's. */
    public static net.minecraft.world.entity.player.Player asker(net.minecraft.commands.CommandSourceStack source) {
        return source.hasPermission(2) ? null : source.getPlayer();
    }

    /** A click of a real player on the server is an action; the client's, and those of the machines that click every tick, only read what is loaded. */
    public static <T> T click(net.minecraft.world.entity.player.Player player, Supplier<T> work) {
        return isClick(player) ? action(Action.CLICK, PlayerLoads.of(player), work) : work.get();
    }

    public static boolean isClick(net.minecraft.world.entity.player.Player player) {
        return player instanceof net.minecraft.server.level.ServerPlayer && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer);
    }

    /** Whether a mod generator's structure search runs on this thread. */
    public static boolean searching() {
        return RUNNING.get() != null;
    }

    /** Whether this thread runs neither a search nor an action, whose bounds hold for all they load, nor what comes in between while it waits for a chunk. */
    public static boolean unbounded() {
        return RUNNING.get() == null && ACTION.get() == null && WAITING.get() == null;
    }

    public static boolean inAction() {
        return ACTION.get() != null;
    }

    /** Whether the innermost action is a click. */
    public static boolean inClick() {
        Budget budget = ACTION.get();
        return budget != null && budget.kind == Action.CLICK;
    }

    /**
     * Loads a chunk a read inside an action asked for; false when there is no action, it is out of bounds, or the server is not the one waiting. The
     * action is suspended while the server thread waits: what it runs in between (chunk events, scheduled tasks) must not load chunks in turn.
     */
    public static boolean loadForAction(ServerLevel level, int chunkX, int chunkZ) {
        Budget budget = ACTION.get();
        if (budget == null || !level.getServer().isSameThread() || !org.kylebeep.legacyconnector.core.Servers.live(level.getServer()) || !mayLoad(level, chunkX, chunkZ)) return false;
        return waitFor(level, chunkX, chunkZ);
    }

    /**
     * The chunk that a write inside an action goes into. The level loads it for the write in any case, but with the action still on, and what runs in between
     * would load chunks in turn. It is not counted: a write is never left out.
     */
    public static void loadForWrite(ServerLevel level, int chunkX, int chunkZ) {
        if (ACTION.get() == null || !level.getServer().isSameThread() || !org.kylebeep.legacyconnector.core.Servers.live(level.getServer()) || ReadyChunks.ready(level, chunkX, chunkZ)
                || GenerationMonitors.heldHere()) return;
        waitFor(level, chunkX, chunkZ);
    }

    /** Waits for the chunk with the action suspended, and says whether it is there now ({@code LegacyChunkRead}). */
    public static boolean waitFor(ServerLevel level, int chunkX, int chunkZ) {
        boolean[] there = new boolean[1];
        suspended(() -> there[0] = org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(level, chunkX << 4, chunkZ << 4));
        // the watchdog runs already, and all start handlers together are one tick to it: only a chunk that never comes may meet it
        Budget start = startHandler();
        if (start != null) {
            org.kylebeep.legacyconnector.core.TickClock.restart(level.getServer());
            // said while it goes on, for whoever wonders why the server is not up yet
            if (++start.waited == MANY_AT_START) {
                LOG.info("{} uses much land nobody had loaded while the server starts: {} chunks loaded or made in {} ms, and it goes on. The start takes longer for it",
                        start.mod, start.waited, start.millis());
            }
        }
        return there[0];
    }

    public static void suspended(Runnable work) {
        Budget budget = ACTION.get();
        Boolean waiting = WAITING.get();
        ACTION.remove();
        WAITING.set(Boolean.TRUE);
        try {
            work.run();
        } finally {
            if (waiting == null) WAITING.remove();
            if (budget != null) ACTION.set(budget);
        }
    }
}
