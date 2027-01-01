package org.kylebeep.legacyconnector.core;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which reads of a chunk that is not ready wait for it because a legacy tile entity makes them in its own tick
 * ({@code updateEntity()}, 1.12.2's {@code update()}). 1.7.10 and 1.12.2 loaded every chunk a read touched. The layer answers air instead (see {@code World.unloaded}: a wait while a chunk unloads or the server stops never ended, and world
 * tick handlers stood the server still), and a machine at the edge of its chunk then saw no neighbour right after a world load, and a quarry whose
 * ticket had just forced its area found nothing to dig and was done for good. One that builds far away wrote over what stands there.
 *
 * <p>So the server thread waits while a tile entity ticks, near or far ({@code legacy.tileTicksLoadFarLand}; off: only for a chunk within one chunk of it,
 * one the game has asked for already, and one a legacy ticket holds). It never waits under a monitor that generation takes ({@code GenerationMonitors}),
 * nor while a tile entity is told that it goes (unload, invalidate), nor while mods are told of a chunk that arrives ({@link ArrivingChunks}), nor in what
 * the server runs while it waits for any chunk ({@code ChunkWaitLendsModLocksMixin}).
 *
 * <p>There is no limit to what one tick may wait for, as there was none. The watchdog ends a server whose tick takes a minute, and it cannot tell a server that
 * gets chunk after chunk from one that hangs: past {@link #longNanos} the tick counts from the last chunk that came ({@link TickClock}). A chunk that never
 * comes is still its case.
 *
 * <p>Where such a read finds air all the same, the tile entity may act on it in the same tick. What really stands there is not written over then
 * ({@link #refuses}).
 */
public final class TileTickReads {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntity");
    private static final long SLOW_MILLIS = 1_000;
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The tile entity whose tick runs. Only the server thread sets it, so a client level's tile entities never do; other threads must not trust it. */
    private static BlockEntity ticking;
    /** From here on a tick of the server is a long one: the watchdog counts from the last chunk that came, and the log says what goes on. */
    private static long longNanos = 10_000_000_000L;
    /** What the tile entities waited in {@link #spentTick} of {@link #spentOn}, for how many chunks, and when the log speaks of it next. */
    private static long spent;
    private static int spentFor;
    private static long tellAt;
    private static int spentTick;
    private static java.lang.ref.WeakReference<net.minecraft.server.MinecraftServer> spentOn = new java.lang.ref.WeakReference<>(null);

    private record Missed(ServerLevel level, long chunk) {}

    private record Place(ServerLevel level, long at) {}

    /** The chunks the running tick read as missing, and which of its writes there are refused. Server thread only; {@link #missed} is false while there are none. */
    private static final Set<Missed> MISSED = new java.util.HashSet<>();
    private static final java.util.Map<Place, Boolean> WRITES = new java.util.HashMap<>();
    private static boolean missed;

    /** A block the running tick took away or changed after it read a chunk as missing: what a refused write was to put elsewhere. */
    private record Taken(ServerLevel level, BlockPos at, net.minecraft.world.level.block.state.BlockState state, String data) {}

    private static Taken taken;
    /** Lines about refused writes in one tick of the server. */
    private static final int LINES = 20;
    private static int lines, linesTick;

    /** What one kind of tile entity read in chunks nobody had asked for: chunks that came, chunks that read as air, the most in one tick, and the time. */
    private static final class Far {
        int came, air, most, now;
        long nanos;
    }

    private static final java.util.Map<net.minecraft.world.level.block.Block, Far> FAR = new java.util.IdentityHashMap<>();

    private TileTickReads() {}

    /** A tile entity's tick starts; the answer goes to {@link #leave}. */
    public static BlockEntity enter(BlockEntity host) {
        if (!onServerThread(host.getLevel())) return null;
        BlockEntity outer = ticking;
        ticking = host;
        if (outer == null && missed) forget();
        return outer;
    }

    public static void leave(BlockEntity host, BlockEntity outer) {
        if (ticking != host) return; // a client level's tile entity never is; the level may be gone from a host that was removed
        ticking = outer;
        if (outer == null && missed) forget();
        Far far = FAR.isEmpty() ? null : FAR.get(host.getBlockState().getBlock());
        if (far != null) far.now = 0;
    }

    private static void forget() {
        MISSED.clear();
        WRITES.clear();
        taken = null;
        missed = false;
    }

    private static String kind(BlockEntity host) {
        return String.valueOf(host.getBlockState().getBlock());
    }

    private static Far far(BlockEntity host) {
        return FAR.computeIfAbsent(host.getBlockState().getBlock(), k -> new Far());
    }

    /** The server is gone: says which machines read far land, and begins anew. */
    public static void stopped() {
        if (FAR.isEmpty()) return;
        LOG.info("Far land read by machines: {}", counts(5));
        FAR.clear();
    }

    /** For a look at a running game: far land by kind of tile entity. Server thread only. */
    public static String counts() {
        return counts(Integer.MAX_VALUE);
    }

    private static String counts(int kinds) {
        if (FAR.isEmpty()) return "none";
        String said = FAR.entrySet().stream().sorted(java.util.Comparator.comparingInt(e -> -e.getValue().came - e.getValue().air)).limit(kinds).map(e -> {
            Far far = e.getValue();
            return e.getKey() + ": " + far.came + " chunks came, " + far.air + " read as air, at most " + far.most + " in one tick, " + far.nanos / 1_000_000L + " ms";
        }).collect(java.util.stream.Collectors.joining("; "));
        return FAR.size() > kinds ? said + "; and " + (FAR.size() - kinds) + " more kinds" : said;
    }

    private static boolean onServerThread(Level level) {
        return level instanceof ServerLevel server && server.getServer().isSameThread();
    }

    /** Runs a callback whose reads must not wait, whoever calls it. */
    public static void without(Runnable callback) {
        BlockEntity outer = ticking;
        if (outer == null || !onServerThread(outer.getLevel())) {
            callback.run();
            return;
        }
        ticking = null;
        try {
            callback.run();
        } finally {
            ticking = outer;
        }
    }

    /** Whether a read of this chunk, which is not ready, waits for it. */
    public static boolean waits(ServerLevel level, int cx, int cz) {
        if (ticking == null) return false;
        var server = level.getServer();
        if (!server.isSameThread() || !insideTheWorld(cx, cz)) return false;
        BlockEntity host = ticking;
        if (host == null) return false;
        boolean far = far(host, level, cx, cz);
        if (mayWaitNow(level) && (!far || LegacyConfig.tileTicksLoadFarLand())) return true;
        if (!ArrivingChunks.telling()) missing(host, level, cx, cz, far); // who is told of a chunk then is another mod
        return false;
    }

    /** Whether the server thread may wait for any chunk at all now. */
    private static boolean mayWaitNow(ServerLevel level) {
        return Servers.live(level.getServer()) && !ArrivingChunks.telling() && !org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere();
    }

    /** Past 30000000 blocks the game makes no chunk, and a wait for one does not end. */
    private static boolean insideTheWorld(int cx, int cz) {
        return cx >= -1_875_000 && cx < 1_875_000 && cz >= -1_875_000 && cz < 1_875_000;
    }

    private static boolean far(BlockEntity host, ServerLevel level, int cx, int cz) {
        return !(host.getLevel() == level && beside(host.getBlockPos(), cx, cz) || asked(level, cx, cz));
    }

    /** A wait is over; {@code came}: with the chunk. */
    private static void spend(net.minecraft.server.MinecraftServer server, BlockEntity host, long nanos, boolean came) {
        if (spentTick != server.getTickCount() || spentOn.get() != server) {
            spent = 0;
            spentFor = 0;
            tellAt = longNanos;
            spentTick = server.getTickCount();
            if (spentOn.get() != server) spentOn = new java.lang.ref.WeakReference<>(server);
        }
        spent += nanos;
        if (!came) return;
        spentFor++;
        if (spent < longNanos) return;
        TickClock.restart(server);
        if (spent < tellAt) return;
        tellAt = spent * 2;
        LOG.warn("Old mods' machines have waited {} ms for {} chunks in this tick of the server, the last one {} at {}, and it goes on", spent / 1_000_000L, spentFor, kind(host),
                host.getBlockPos().toShortString());
    }

    /** The read finds air although the old game had land there. */
    private static void missing(BlockEntity host, ServerLevel level, int cx, int cz, boolean far) {
        if (!MISSED.add(new Missed(level, ChunkPos.asLong(cx, cz)))) return;
        missed = true;
        if (!far) return;
        far(host).air++;
        if (LegacyConfig.tileTicksLoadFarLand() && REPORTED.add("far " + kind(host))) {
            LOG.warn("{} at {} read chunk {}, {} as air: no chunk can be waited for at this moment", kind(host), host.getBlockPos(), cx, cz);
        }
    }

    /**
     * Whether a write of the running tick must not go through: the tile entity read this chunk as missing before, and something stands at the place. A
     * place that really is empty is written to, as a machine that moves blocks has taken the block away already. Where the land cannot be looked at
     * now, the write is refused.
     */
    public static boolean refuses(net.minecraft.world.level.LevelAccessor land, BlockPos pos) {
        if (!missed || !(land instanceof ServerLevel level) || !level.getServer().isSameThread() || ticking == null || ArrivingChunks.telling()) return false;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (!MISSED.contains(new Missed(level, ChunkPos.asLong(cx, cz)))) {
            remember(level, pos);
            return false;
        }
        Place place = new Place(level, pos.asLong());
        Boolean known = WRITES.get(place);
        if (known != null) return known;
        BlockEntity host = ticking;
        boolean[] empty = new boolean[1];
        if (mayWaitNow(level)) without(() -> {
            if (!org.kylebeep.legacyconnector.core.worldgen.LegacySearches.waitFor(level, cx, cz)) return;
            var chunk = level.getChunkSource().getChunkNow(cx, cz);
            empty[0] = chunk != null && chunk.getBlockState(pos).isAir();
        });
        WRITES.put(place, !empty[0]);
        if (!empty[0]) refused(host, level, pos);
        return !empty[0];
    }

    /** What stands at a place the tick is about to change, with its data: a machine that moves blocks takes them away first. */
    private static void remember(ServerLevel level, BlockPos pos) {
        if (taken != null && taken.level() == level && taken.at().equals(pos)) return; // its tile entity went first, then the block
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || level.isOutsideBuildHeight(pos)) return;
        var state = chunk.getBlockState(pos);
        if (state.isAir()) return;
        String data = "";
        try {
            BlockEntity there = state.hasBlockEntity() ? chunk.getBlockEntity(pos) : null;
            if (there != null) data = there.saveWithId(level.registryAccess()).toString();
        } catch (RuntimeException | LinkageError e) {
            data = "(its data cannot be saved: " + e + ")";
        }
        taken = new Taken(level, pos.immutable(), state, data);
    }

    /** Says what the machine was to put where, so that an owner can give it back. */
    private static void refused(BlockEntity host, ServerLevel level, BlockPos pos) {
        int tick = level.getServer().getTickCount();
        if (linesTick != tick) {
            linesTick = tick;
            lines = 0;
        }
        if (++lines > LINES) {
            if (lines == LINES + 1) LOG.warn("More writes of this tick are refused and not listed");
            return;
        }
        Taken from = taken;
        LOG.warn("{} at {} read {} in {} as air, and something stands there: its write is refused.{}", kind(host), host.getBlockPos().toShortString(), pos.toShortString(),
                level.dimension().location(), from == null ? "" : " It took this away before, from " + from.at().toShortString() + " in " + from.level().dimension().location() + ": "
                        + from.state() + (from.data().isEmpty() ? "" : " " + from.data()));
    }

    /** Whether the game or a legacy ticket has asked for the chunk, so that the old games had it. */
    private static boolean asked(ServerLevel level, int cx, int cz) {
        return level.getChunkSource().hasChunk(cx, cz) || LegacyChunkLoading.pending(level, cx, cz);
    }

    /** For a question in such a tick that loaded no chunk in the old game (a height): whether nobody has asked for the chunk, so that the answer is theirs for a missing one. */
    public static boolean nobodyAsked(ServerLevel level, int cx, int cz) {
        return ticking != null && level.getServer().isSameThread() && !asked(level, cx, cz);
    }

    static boolean beside(BlockPos host, int cx, int cz) {
        return Math.abs((host.getX() >> 4) - cx) <= 1 && Math.abs((host.getZ() >> 4) - cz) <= 1;
    }

    /** Runs the load; one that takes long is named once for each kind of tile entity. False when the chunk cannot come while this read waits for it. */
    public static boolean await(ServerLevel level, int cx, int cz, java.util.function.BooleanSupplier load) {
        BlockEntity host = ticking;
        boolean far = host != null && far(host, level, cx, cz);
        long start = System.nanoTime();
        boolean[] there = new boolean[1];
        without(() -> {
            there[0] = load.getAsBoolean();
            if (there[0]) ExplicitLoads.awaited(level, cx, cz);
        });
        long nanos = System.nanoTime() - start, millis = nanos / 1_000_000L;
        if (host != null) {
            spend(level.getServer(), host, nanos, there[0]);
            if (!there[0]) missing(host, level, cx, cz, far);
            else if (MISSED.remove(new Missed(level, ChunkPos.asLong(cx, cz))) && MISSED.isEmpty()) missed = !WRITES.isEmpty();
            if (far && there[0]) {
                Far count = far(host);
                count.came++;
                count.most = Math.max(count.most, ++count.now);
                count.nanos += nanos;
            }
        }
        if (millis < SLOW_MILLIS || host == null) return there[0];
        String kind = String.valueOf(host.getBlockState().getBlock());
        if (REPORTED.add(kind)) LOG.warn("{} at {} waited {} ms in its tick for chunk {}, {}", kind, host.getBlockPos(), millis, cx, cz);
        return there[0];
    }
}
