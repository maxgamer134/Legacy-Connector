package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dimension tour ({@code -Dlegacyconnector.dimensionTour=true}): visits every dimension in turn for
 * {@code legacyconnector.dimensionTourSeconds} (75) as a sprinting player would, a chunk ticket of the view distance moving 5.6 blocks a
 * second in a straight line, so chunks generate, load and tick the way a visit makes them. Every gap between two server ticks is timed: a
 * gap longer than the watchdog's limit ({@code max-tick-time}, 60 s by default) is a tick the watchdog would have killed the server for.
 * While a tick runs longer than 10 s, the server thread's stack is logged (again at 30 s and at the limit) to show what it waits on.
 * Ends with one summary line per dimension and stops the server. Run it with {@code max-tick-time=-1} in server.properties, so a stall is
 * measured instead of ending the run.
 */
public final class DimensionTour {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DimensionTour");
    private static final TicketType<ChunkPos> TOUR = TicketType.create("legacyconnector_tour", Comparator.comparingLong(ChunkPos::pack));
    private static final double BLOCKS_PER_TICK = 5.612D / 20.0D;

    private final MinecraftServer server;
    private final List<ServerLevel> levels = new ArrayList<>();
    private final List<String> summary = new ArrayList<>();
    private final long stageNanos;
    private final long limitMillis;
    private final int radius;

    private int index = -1;
    private ServerLevel level;
    private double x, z;
    private ChunkPos ticket;
    private long stageStart;
    private long lastTick;
    private long ticks;
    private long longestGap;
    private double longestGapAt;
    private long overLimit;
    private volatile long tickStarted;
    private volatile boolean done;

    private DimensionTour(MinecraftServer server) {
        this.server = server;
        this.stageNanos = Flags.DIMENSION_TOUR_SECONDS.getInt(75) * 1_000_000_000L;
        long limit = server instanceof DedicatedServer ds ? ds.getMaxTickLength() : 60_000L;
        this.limitMillis = limit > 0 ? limit : 60_000L;
        this.radius = Math.max(2, Math.min(12, server.getPlayerList().getViewDistance()));
        String only = Flags.DIMENSION_TOUR_ONLY.get(null);
        java.util.Set<String> wanted = only == null || only.isBlank() || only.equals("unset") ? null
                : new java.util.HashSet<>(java.util.Arrays.asList(only.trim().split("\s*,\s*")));
        for (ServerLevel l : server.getAllLevels()) {
            if (wanted == null || wanted.contains(l.dimension().identifier().toString())) levels.add(l);
        }
    }

    public static void register(IEventBus game) {
        if (!Flags.DIMENSION_TOUR.on()) return;
        DimensionTour[] tour = {null};
        game.addListener((ServerStartedEvent e) -> {
            tour[0] = new DimensionTour(e.getServer());
            tour[0].start();
        });
        game.addListener((ServerTickEvent.Pre e) -> {
            if (tour[0] != null) tour[0].tick();
        });
        game.addListener((ServerStoppingEvent e) -> {
            if (tour[0] != null) tour[0].done = true;
        });
    }

    private void start() {
        LOG.info("Dimension tour: {} dimension(s), {} s each, view distance {}, watchdog limit {} s", levels.size(), stageNanos / 1_000_000_000L,
                radius, limitMillis / 1000.0D);
        Thread watcher = new Thread(this::watch, "Legacy Connector dimension tour watcher");
        watcher.setDaemon(true);
        watcher.start();
        next();
    }

    private void next() {
        finishStage();
        index++;
        if (index >= levels.size()) {
            done = true;
            LOG.info("Dimension tour finished:");
            for (String line : summary) LOG.info("  {}", line);
            long bad = summary.stream().filter(s -> s.contains("WOULD WATCHDOG")).count();
            LOG.info("Dimension tour: {} of {} dimension(s) would have watchdogged; stopping the server", bad, summary.size());
            server.halt(false);
            return;
        }
        level = levels.get(index);
        BlockPos start = level.dimension() == Level.OVERWORLD ? level.getRespawnData().pos() : BlockPos.ZERO;
        x = start.getX() + 0.5D;
        z = start.getZ() + 0.5D;
        ticket = null;
        moveTicket();
        stageStart = System.nanoTime();
        lastTick = 0L;
        ticks = 0L;
        longestGap = 0L;
        longestGapAt = 0.0D;
        overLimit = 0L;
        LOG.info("Dimension tour: entering {} at {} {}", level.dimension().identifier(), (int) x, (int) z);
    }

    private void finishStage() {
        if (level == null) return;
        if (ticket != null) level.getChunkSource().removeRegionTicket(TOUR, ticket, radius, ticket);
        double seconds = (System.nanoTime() - stageStart) / 1e9D;
        double mean = ticks == 0 ? 0 : seconds * 1000.0D / ticks;
        String verdict = overLimit > 0 ? "WOULD WATCHDOG (" + overLimit + " tick(s) over " + limitMillis / 1000.0D + " s)" : "ok";
        summary.add(String.format(java.util.Locale.ROOT, "%s: %.1f s, %d ticks (%.1f ms each on average), longest tick gap %.2f s at %.1f s, %d chunks loaded: %s",
                level.dimension().identifier(), seconds, ticks, mean, longestGap / 1e9D, longestGapAt, level.getChunkSource().getLoadedChunksCount(), verdict));
        LOG.info("Dimension tour: {}", summary.get(summary.size() - 1));
        level = null;
    }

    private void tick() {
        if (done || level == null) return;
        long now = System.nanoTime();
        if (lastTick != 0L) {
            long gap = now - lastTick;
            if (gap > longestGap) {
                longestGap = gap;
                longestGapAt = (now - stageStart) / 1e9D;
            }
            if (gap > limitMillis * 1_000_000L) overLimit++;
        }
        lastTick = now;
        tickStarted = now;
        ticks++;
        x += BLOCKS_PER_TICK;
        moveTicket();
        if (now - stageStart >= stageNanos) next();
    }

    private void moveTicket() {
        ChunkPos at = ChunkPos.containing(BlockPos.containing(x, 64, z));
        if (at.equals(ticket)) return;
        var chunks = level.getChunkSource();
        chunks.addRegionTicket(TOUR, at, radius, at);
        if (ticket != null) chunks.removeRegionTicket(TOUR, ticket, radius, ticket);
        ticket = at;
    }

    /** Logs the server thread's stack while one tick runs long. */
    private void watch() {
        long dumpedFor = 0L;
        int dumps = 0;
        long[] marks = {10_000L, 30_000L, limitMillis};
        while (!done) {
            try {
                Thread.sleep(1000L);
            } catch (InterruptedException e) {
                return;
            }
            long started = tickStarted;
            if (started == 0L) continue;
            if (started != dumpedFor) {
                dumpedFor = started;
                dumps = 0;
            }
            long running = (System.nanoTime() - started) / 1_000_000L;
            if (dumps < marks.length && running >= marks[dumps]) {
                dumps++;
                ServerLevel l = level;
                StringBuilder sb = new StringBuilder();
                Thread t = server.getRunningThread();
                if (t != null) for (StackTraceElement el : t.getStackTrace()) sb.append("\n\tat ").append(el);
                LOG.warn("Dimension tour: a tick in {} has run {} s{}; server thread:{}", l == null ? "?" : l.dimension().identifier(), running / 1000.0D,
                        running >= limitMillis ? " (the watchdog would stop the server now)" : "", sb);
            }
        }
    }
}
