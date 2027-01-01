package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkWatchEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.NoteBlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;

/**
 * Posts more of Forge 1.12.2's world events from their NeoForge counterparts: chunk watch/unwatch, note block play/change (cancel
 * and changed notes/instruments carried back), fluids placing blocks (the replaced state carried back). Nothing is built when no
 * legacy handler listens; a failing handler is logged (throttled).
 */
public final class WorldEventsW1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2");
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();
    private record WatchedChunk(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, long pos) {}
    // Neither the player nor its formerly watched chunks should be kept alive by this bridge.
    private static final java.util.Map<net.minecraft.server.level.ServerPlayer,
            java.util.Map<WatchedChunk, java.lang.ref.WeakReference<net.minecraft.world.level.chunk.LevelChunk>>> WATCHED =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static boolean registered;

    private WorldEventsW1122() {}

    private static boolean listens(Class<? extends Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    private static boolean post(Event e) {
        try {
            return MinecraftForge.EVENT_BUS.post(e);
        } catch (RuntimeException | LinkageError ex) {
            int n = FAILURES.incrementAndGet();
            if (n <= 3 || n % 500 == 0) LOG.warn("A 1.12.2 {} handler failed ({} failures so far)", e.getClass().getSimpleName(), n, ex);
            return false;
        }
    }

    private static EntityPlayerMP player(net.minecraft.server.level.ServerPlayer p) {
        return EntityBridge1122.wrap(p) instanceof EntityPlayerMP mp ? mp : null;
    }

    private static BlockPos pos(net.minecraft.core.BlockPos p) {
        return BlockPos.mcc$of(p);
    }

    /** Keeps the chunk a player starts to watch for its UnWatch event; without a listener for that one nobody would ask for it. */
    static void remember(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.Level level, net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (!listens(ChunkWatchEvent.UnWatch.class)) return;
        WATCHED.computeIfAbsent(player, ignored -> new java.util.concurrent.ConcurrentHashMap<>())
                .put(new WatchedChunk(level.dimension(), chunk.getPos().toLong()), new java.lang.ref.WeakReference<>(chunk));
    }

    /** The chunk the player watched there, or null; it is no longer kept. */
    static net.minecraft.world.level.chunk.LevelChunk forget(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.Level level,
            net.minecraft.world.level.ChunkPos pos) {
        var watched = WATCHED.get(player);
        var previous = watched == null ? null : watched.remove(new WatchedChunk(level.dimension(), pos.toLong()));
        return previous == null ? null : previous.get();
    }

    static int remembered(net.minecraft.server.level.ServerPlayer player) {
        var watched = WATCHED.get(player);
        return watched == null ? 0 : watched.size();
    }

    static void onWatch(net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch e) {
        remember(e.getPlayer(), e.getLevel(), e.getChunk());
        if (!listens(ChunkWatchEvent.Watch.class)) return;
        var p = player(e.getPlayer());
        if (p == null) return;
        var world = WorldBridge1122.wrap(e.getLevel());
        post(new ChunkWatchEvent.Watch(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world, e.getChunk()), p));
    }

    static void onUnWatch(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch e) {
        // forgotten first, whoever listens now. The game posts this for every watched chunk, also when the player changes the dimension, dies or leaves
        var chunk = forget(e.getPlayer(), e.getLevel(), e.getPos());
        if (!listens(ChunkWatchEvent.UnWatch.class)) return;
        var p = player(e.getPlayer());
        if (p == null) return;
        // Forge 1.12 gave the chunk being unwatched and mods read its world (The Betweenlands); prefer the chunk this player was sent,
        // then the loaded one; a chunk that is gone already is an empty one at its place (never generate or reload one for the event)
        if (chunk == null) chunk = e.getLevel().getChunkSource().getChunkNow(e.getPos().x, e.getPos().z);
        if (chunk == null) {
            chunk = new net.minecraft.world.level.chunk.EmptyLevelChunk(e.getLevel(), e.getPos(), e.getLevel().registryAccess()
                    .registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS));
        }
        post(new ChunkWatchEvent.UnWatch(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(WorldBridge1122.wrap(e.getLevel()), chunk), p));
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch.class, WorldEventsW1122::onWatch);
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class, WorldEventsW1122::onUnWatch);
        bus.addListener((net.neoforged.neoforge.event.level.NoteBlockEvent.Play e) -> {
            if (!listens(NoteBlockEvent.Play.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            var legacy = new NoteBlockEvent.Play(WorldBridge1122.wrap(level), pos(e.getPos()), StatesBridge1122.toLegacy(e.getState()), e.getVanillaNoteId(),
                    e.getInstrument().ordinal());
            if (post(legacy)) {
                e.setCanceled(true);
                return;
            }
            e.setNote(net.neoforged.neoforge.event.level.NoteBlockEvent.Note.values()[legacy.getNote().ordinal()],
                    net.neoforged.neoforge.event.level.NoteBlockEvent.Octave.values()[legacy.getOctave().ordinal()]);
            e.setInstrument(net.minecraft.world.level.block.state.properties.NoteBlockInstrument.values()[legacy.getInstrument().ordinal()]);
        });
        bus.addListener((net.neoforged.neoforge.event.level.NoteBlockEvent.Change e) -> {
            if (!listens(NoteBlockEvent.Change.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            int oldNote = e.getOldNote().ordinal() + e.getOldOctave().ordinal() * 12;
            var legacy = new NoteBlockEvent.Change(WorldBridge1122.wrap(level), pos(e.getPos()), StatesBridge1122.toLegacy(e.getState()), oldNote,
                    e.getVanillaNoteId());
            if (post(legacy)) {
                e.setCanceled(true);
                return;
            }
            e.setNote(net.neoforged.neoforge.event.level.NoteBlockEvent.Note.values()[legacy.getNote().ordinal()],
                    net.neoforged.neoforge.event.level.NoteBlockEvent.Octave.values()[legacy.getOctave().ordinal()]);
        });
        bus.addListener((net.neoforged.neoforge.event.level.BlockEvent.FluidPlaceBlockEvent e) -> {
            if (!listens(BlockEvent.FluidPlaceBlockEvent.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            var legacy = new BlockEvent.FluidPlaceBlockEvent(WorldBridge1122.wrap(level), pos(e.getPos()), pos(e.getLiquidPos()),
                    StatesBridge1122.toLegacy(e.getNewState()));
            if (post(legacy)) {
                e.setCanceled(true);
                return;
            }
            if (legacy.getNewState() != null) e.setNewState(StatesBridge1122.toModern(legacy.getNewState()));
        });
    }
}
