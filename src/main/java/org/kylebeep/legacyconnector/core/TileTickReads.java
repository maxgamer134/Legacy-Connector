package org.kylebeep.legacyconnector.core;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which reads of a chunk that is not ready wait for it because a legacy tile entity makes them in its own tick
 * ({@code updateEntity()}, 1.12.2's {@code update()}). 1.7.10 and 1.12.2 loaded every chunk a read touched. The layer answers air instead (see {@code World.unloaded}: a wait while a chunk unloads or the server stops never ended, and world
 * tick handlers stood the server still), and a machine at the edge of its chunk then saw no neighbour right after a world load, and a quarry whose
 * ticket had just forced its area found nothing to dig and was done for good.
 *
 * <p>So the server thread waits while a tile entity ticks, for a chunk within one chunk of it, one the game has asked for already, and one a legacy ticket
 * holds. Any other chunk stays air. It never waits under a monitor that generation takes ({@code GenerationMonitors}),
 * nor while a tile entity is told that it goes (unload, invalidate), nor while mods are told of a chunk that arrives ({@link ArrivingChunks}), nor in what
 * the server runs while it waits for any chunk ({@code ChunkWaitLendsModLocksMixin}).
 */
public final class TileTickReads {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntity");
    private static final long SLOW_MILLIS = 1_000;
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The tile entity whose tick runs. Only the server thread sets it, so a client level's tile entities never do; other threads must not trust it. */
    private static BlockEntity ticking;

    private TileTickReads() {}

    /** A tile entity's tick starts; the answer goes to {@link #leave}. */
    public static BlockEntity enter(BlockEntity host) {
        if (!onServerThread(host.getLevel())) return null;
        BlockEntity outer = ticking;
        ticking = host;
        return outer;
    }

    public static void leave(BlockEntity host, BlockEntity outer) {
        if (ticking == host) ticking = outer; // a client level's tile entity never is; the level may be gone from a host that was removed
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
        if (!server.isSameThread() || !Servers.live(server) || ArrivingChunks.telling()) return false;
        BlockEntity host = ticking;
        return host != null && (host.getLevel() == level && beside(host.getBlockPos(), cx, cz) || asked(level, cx, cz)) && !org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere();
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
        long start = System.nanoTime();
        boolean[] there = new boolean[1];
        without(() -> {
            there[0] = load.getAsBoolean();
            if (there[0]) ExplicitLoads.awaited(level, cx, cz);
        });
        long millis = (System.nanoTime() - start) / 1_000_000L;
        if (millis < SLOW_MILLIS || host == null) return there[0];
        String kind = String.valueOf(host.getBlockState().getBlock());
        if (REPORTED.add(kind)) LOG.warn("{} at {} waited {} ms in its tick for chunk {}, {}", kind, host.getBlockPos(), millis, cx, cz);
        return there[0];
    }
}
