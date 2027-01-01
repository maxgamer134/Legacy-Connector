package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code DimensionManager.unloadWorld} of 1.7.10 and 1.12.2: a level is saved, its unload event posted, its files closed, and it is taken out
 * of the server's map, in that order, at the end of a server tick. Which request is worked off when is each version's own rule (their
 * {@code DimensionManager}); this is what both share.
 *
 * <p>Unloaded are the levels the layer made while the server runs, and the Nether and the End when {@code legacy.unloadGameDimensions} is on.
 * The overworld and the dimensions of the data pack stay. Nothing here unloads a level by itself: only a mod's request does.</p>
 *
 * <p>In 1.7.10 whoever asked for such a world next got it made again. So does {@code MinecraftServer.getLevel} here (see
 * {@code MinecraftServerReopenLevelMixin}): the game and modern mods expect the Nether and the End to be there. The legacy questions that
 * never made a world ({@code DimensionManager.getWorld}) use {@link #loaded}.</p>
 */
public final class LevelUnloads {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final long SETTLE_LIMIT_NANOS = 30_000_000_000L;
    private static final long SLICE_NANOS = 50_000_000L;
    /** The level whose chunks are all being let go now (server thread). */
    private static ServerLevel settling;

    /** What became of a request. */
    public enum Result {
        /** The level is closed. */
        UNLOADED,
        /** Somebody is inside, or keeps chunks loaded: to be asked again. */
        IN_USE,
        /** This level stays as long as the server runs. */
        KEPT
    }

    /** Makes a closed level again; null when its dimension is gone. */
    @FunctionalInterface
    public interface Opener {
        ServerLevel open(MinecraftServer server) throws ReflectiveOperationException;
    }

    private static final Map<ResourceKey<Level>, Opener> RUNTIME = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Opener> CLOSED = new ConcurrentHashMap<>();
    /** Levels unloaded on a mod's request since the server started: only their folders may be deleted by a mod (DimensionFolders). */
    private static final Set<ResourceKey<Level>> UNLOADED = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceKey<Level>> REFUSED = ConcurrentHashMap.newKeySet();
    private static final List<Consumer<MinecraftServer>> TICK_END = new CopyOnWriteArrayList<>();
    private static final List<Consumer<ServerLevel>> REOPENED = new CopyOnWriteArrayList<>();
    private static final List<Runnable> FORGET = new CopyOnWriteArrayList<>();

    /** Levels a mod dropped that could not be closed yet, with the players who were inside then. */
    private static final Map<ResourceKey<Level>, Set<java.util.UUID>> DROPPED = new ConcurrentHashMap<>();
    /** Whether the server is within a tick: it walks its levels then, and none may be closed. */
    private static volatile boolean ticking;

    private LevelUnloads() {}

    public static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, net.neoforged.neoforge.event.tick.ServerTickEvent.Pre.class, e -> ticking = true);
        game.addListener(EventPriority.LOWEST, net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
            ticking = false;
            dropWaiting(e.getServer());
            for (var a : TICK_END) a.accept(e.getServer());
        });
        // before the levels unload: a request nobody could fulfil must not be fulfilled by, or outlive, the server's own stop
        game.addListener(EventPriority.HIGHEST, net.neoforged.neoforge.event.server.ServerStoppingEvent.class, e -> {
            FORGET.forEach(Runnable::run);
            DROPPED.clear();
        });
        game.addListener(net.neoforged.neoforge.event.server.ServerAboutToStartEvent.class, e -> DimensionFolders.sweep(e.getServer()));
        WorldStateReset.onServerStopped(LevelUnloads::clear);
        org.kylebeep.legacyconnector.core.worldgen.LevelBoundGenerator.register(game);
    }

    static void clear() {
        DROPPED.clear();
        ticking = false;
        FORGET.forEach(Runnable::run);
        RUNTIME.clear();
        CLOSED.clear();
        UNLOADED.clear();
        REFUSED.clear();
    }

    /** {@code work} runs at the end of each server tick, where Forge worked off its queue; {@code forget} drops the queue of a stopping server. */
    public static void queue(Consumer<MinecraftServer> work, Runnable forget) {
        TICK_END.add(work);
        FORGET.add(forget);
    }

    /** Runs for each level that was made again (its chunk loading tickets are read back). */
    public static void onReopened(Consumer<ServerLevel> action) {
        REOPENED.add(action);
    }

    /** A level made while the server runs: it may be unloaded, and {@code opener} makes it again. */
    public static void runtime(ServerLevel level, Opener opener) {
        RUNTIME.put(level.dimension(), opener);
    }

    static boolean madeByLayer(ResourceKey<Level> key) {
        return RUNTIME.containsKey(key);
    }

    private static boolean games(ResourceKey<Level> key) {
        return key == Level.NETHER || key == Level.END;
    }

    /** The level of {@code key} if it is loaded, without making a closed one again. */
    public static ServerLevel loaded(MinecraftServer server, ResourceKey<Level> key) {
        ServerLevel level = server.forgeGetWorldMap().get(key);
        return level != null || CLOSED.containsKey(key) ? level : server.getLevel(key);
    }

    /** Whether the server has a level of {@code key}, loaded or closed for now. */
    public static boolean exists(MinecraftServer server, ResourceKey<Level> key) {
        return CLOSED.containsKey(key) || server.getLevel(key) != null;
    }

    /** Whether a mod's request can ever unload this level; says once in the log that the setting keeps the game's own dimensions loaded. */
    public static boolean unloadable(ServerLevel level) {
        var key = level.dimension();
        if (RUNTIME.containsKey(key)) return true;
        if (!games(key)) return false;
        if (LegacyConfig.unloadGameDimensions()) return true;
        if (REFUSED.add(key)) LOG.info("A legacy mod asked to unload {}: it stays loaded, because legacy.unloadGameDimensions is off", key.location());
        return false;
    }

    /** Whether a mod's request closed this dimension since the server started. */
    static boolean wasUnloaded(ResourceKey<Level> key) {
        return UNLOADED.contains(key);
    }

    private static boolean occupied(ServerLevel level) {
        return !inside(level).isEmpty();
    }

    /** The players in the level, those on their way in or out included. */
    public static Set<java.util.UUID> inside(ServerLevel level) {
        Set<java.util.UUID> inside = new java.util.HashSet<>();
        for (var player : level.players()) inside.add(player.getUUID());
        for (var player : level.getServer().getPlayerList().getPlayers()) if (player.serverLevel() == level) inside.add(player.getUUID());
        return inside;
    }

    /** Chunks kept loaded by the game's command or by any mod, modern or legacy. */
    public static boolean hasTickets(ServerLevel level) {
        return ForcedChunkManager.hasForcedChunks(level);
    }

    /**
     * Unloads {@code level} now (server thread, between ticks): all chunks and data are saved, {@code LevelEvent.Unload} is posted, the files are
     * closed and the level leaves the server. Never with a player inside, and with chunk loading tickets only if {@code despiteTickets}: they
     * are saved with the level and work again when it is made again. A level that cannot be saved stays as it is.
     */
    public static Result unload(ServerLevel level, boolean despiteTickets) {
        MinecraftServer server = level.getServer();
        ResourceKey<Level> key = level.dimension();
        if (!server.isSameThread() || server.forgeGetWorldMap().get(key) != level || !unloadable(level)) return Result.KEPT;
        if (occupied(level) || !despiteTickets && hasTickets(level)) return Result.IN_USE;
        try {
            level.save(null, true, false);
            if (!settle(level)) {
                LOG.warn("{} is not unloaded: its chunks were still being worked on after {} s", key.location(), SETTLE_LIMIT_NANOS / 1_000_000_000L);
                keepChunks(level);
                return Result.KEPT;
            }
            level.save(null, true, false);
        } catch (RuntimeException e) {
            LOG.error("{} is not unloaded: it could not be saved", key.location(), e);
            keepChunks(level);
            return Result.KEPT;
        }
        Opener opener = RUNTIME.getOrDefault(key, s -> openGames(s, key));
        try {
            NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
        } catch (RuntimeException | LinkageError e) {
            LOG.error("A handler of the unload event of {} failed", key.location(), e);
        }
        try {
            level.close();
        } catch (IOException | RuntimeException e) {
            LOG.error("Closing {} failed; it was saved before", key.location(), e);
        }
        org.kylebeep.legacyconnector.core.worldgen.LevelBoundGenerator.closed(level);
        UNLOADED.add(key);
        CLOSED.put(key, opener);
        server.forgeGetWorldMap().remove(key, level);
        server.markWorldsDirty();
        try {
            RuntimeLevels.forgetBorder(server.overworld(), level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("The world border still names the closed level {}", key.location(), e);
        }
        IOUtilities.waitUntilIOWorkerComplete();
        LOG.info("Unloading dimension {} (a legacy mod asked for it)", key.location());
        return Result.UNLOADED;
    }

    /**
     * {@code DimensionManager.setWorld(id, null)}: the dimension has no world any more, at once, so the mod can delete its folder in its next line. Within a
     * server tick, from another thread or with somebody inside it is closed at the end of a tick; not if somebody enters before.
     */
    public static void drop(ServerLevel level) {
        if (!unloadable(level)) return;
        if (!level.getServer().isSameThread()) {
            level.getServer().execute(() -> drop(level));
            return;
        }
        if (ticking || unload(level, true) == Result.IN_USE) DROPPED.put(level.dimension(), inside(level));
    }

    static void dropWaiting(MinecraftServer server) {
        if (DROPPED.isEmpty()) return;
        for (var e : List.copyOf(DROPPED.entrySet())) {
            ServerLevel level = server.forgeGetWorldMap().get(e.getKey());
            if (level == null || !e.getValue().containsAll(inside(level)) || unload(level, true) != Result.IN_USE) DROPPED.remove(e.getKey());
        }
    }

    /** As the server does before it closes its levels: every chunk is let go and written, so nothing is at work in the level any more. */
    private static boolean settle(ServerLevel level) {
        var chunks = level.getChunkSource();
        settling = level;
        try {
            return settle(chunks.chunkMap::hasWork, () -> {
                chunks.removeTicketsOnClosing();
                chunks.tick(slice(), false);
                if (!chunks.pollTask()) LockSupport.parkNanos(100_000L);
            }, SETTLE_LIMIT_NANOS);
        } finally {
            settling = null;
        }
    }

    /** What this thread holds is lent to the workers it waits for, as while it waits for a chunk. */
    static boolean settle(java.util.function.BooleanSupplier hasWork, Runnable round, long limitNanos) {
        long end = System.nanoTime() + limitNanos;
        boolean[] gaveUp = {false};
        // given up or not, lending ends only when the lent turns are back (or its own limit has passed)
        LegacyModLocks.lending(() -> gaveUp[0] || !hasWork.getAsBoolean(), done -> {
            while (!done.getAsBoolean()) {
                if (System.nanoTime() > end) gaveUp[0] = true;
                round.run();
            }
        });
        return !gaveUp[0];
    }

    /** Whether {@code level} is being emptied to be closed: {@code ChunkMapStaleUnloadMixin} then drops orders with nothing to do, as when the server stops. */
    public static boolean settling(ServerLevel level) {
        return settling == level;
    }

    /**
     * Time for one round of {@link #settle}. The order to unload a chunk that is wanted again puts itself back in the game's queue while world generation holds
     * the chunk; given time without an end the queue never runs empty, and neither the limit nor the task that lets go of the chunk gets its turn.
     */
    public static BooleanSupplier slice() {
        long end = System.nanoTime() + SLICE_NANOS;
        return () -> System.nanoTime() - end < 0;
    }

    /** The saved chunk loading of a level is put to work, as {@code MinecraftServer.prepareLevels} does for every level at the start. */
    private static void keepChunks(ServerLevel level) {
        ForcedChunksSavedData saved = level.getDataStorage().get(ForcedChunksSavedData.factory(), "chunks");
        if (saved == null) return;
        for (long pos : saved.getChunks().toLongArray()) level.getChunkSource().updateChunkForced(new ChunkPos(pos), true);
        ForcedChunkManager.reinstatePersistentChunks(level, saved);
    }

    /** Whether a level is closed now (a quick answer for the common case that none is). */
    public static boolean anyClosed() {
        return !CLOSED.isEmpty();
    }

    /** Makes a closed level again for whoever asks for it. Null if {@code key} names none, off the server thread, or if it cannot be made. */
    public static ServerLevel reopen(MinecraftServer server, ResourceKey<Level> key) {
        // a stopping server closes the levels it has; one made now would stay open
        if (key == null || !CLOSED.containsKey(key) || !server.isSameThread() || !Servers.live(server)) return null;
        Opener opener = CLOSED.remove(key);
        try {
            ServerLevel level = opener.open(server);
            if (level == null) return null;
            keepChunks(level);
            for (var a : REOPENED) {
                try {
                    a.accept(level);
                } catch (RuntimeException | LinkageError e) {
                    LOG.error("The chunk loading tickets of {} could not be read back", key.location(), e);
                }
            }
            LOG.info("Loading dimension {} again", key.location());
            return level;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Could not load dimension {} again; a restart of the world does", key.location(), e);
            return server.forgeGetWorldMap().get(key);
        }
    }

    private static ServerLevel openGames(MinecraftServer server, ResourceKey<Level> key) throws ReflectiveOperationException {
        var stem = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).getOrThrow(ResourceKey.create(Registries.LEVEL_STEM, key.location()));
        return RuntimeLevels.add(server, key, fresh(server, stem));
    }

    /**
     * 1.7.10 made a provider and a generator for every world it loaded. A legacy mod's generator belongs to the level it was made for, so a new
     * level gets a new one, read from the same data. The game's own generators know no level, and other mods change them in place: they stay.
     */
    static LevelStem fresh(MinecraftServer server, LevelStem stem) {
        if (!stem.generator().getClass().getName().startsWith("org.kylebeep.legacyconnector.")) return stem;
        var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        return LevelStem.CODEC.encodeStart(ops, stem).flatMap(json -> LevelStem.CODEC.parse(ops, json)).getOrThrow(IllegalStateException::new);
    }
}
