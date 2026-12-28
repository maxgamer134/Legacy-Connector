package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/**
 * Chunks a player tracks beyond its own view distance. 1.16's {@code ChunkManager} decided per chunk whether a player tracks it
 * ({@code checkerboardDistance} against the view distance) and sent or forgot it through {@code updateChunkTracking(player, pos, packets, wasLoaded,
 * load)}; mods that show a far place to a player (a remote camera, a viewing screen) called that method for the chunks around the place and kept
 * them tracked by answering the distance test. 1.21.1 tracks one square view per player ({@code ChunkTrackingView}) and sends through
 * {@code PlayerChunkSender}. This keeps, per chunk map (one per level) and player, the chunks tracked on top of that view: they are sent once,
 * count as tracked for block, light and entity updates ({@code ChunkMap.isChunkTracked}), and are not forgotten when they leave the player's
 * view, until released ({@link FarChunkSets}). Fed by the put-back 1.16 methods ({@code ChunkMapExtraTrackingMixin}, {@code E} rows of the mixin targets) and open to
 * any layer code; server thread only.
 */
public final class ExtraChunkTracking {
    private ExtraChunkTracking() {}

    /** Implemented by {@code ChunkMap} (the mixin): the chunks each player has beyond its view, and the map's own helpers. */
    public interface Holder {
        FarChunkSets<ServerPlayer> legacyconnector$farChunks();

        /** The chunks of {@link #watch} per player; the client scenarios count them. */
        default java.util.Map<ServerPlayer, it.unimi.dsi.fastutil.longs.LongSet> legacyconnector$watched() {
            return legacyconnector$farChunks().watched();
        }

        /** 1.21.1's send with the chunk watch event ({@code ChunkMap.markChunkPendingToSend(player, chunk)}). */
        void legacyconnector$send(ServerPlayer player, LevelChunk chunk);

        /** 1.21.1's forget with the chunk unwatch event ({@code ChunkMap.dropChunk}), past this class's keep test. */
        void legacyconnector$forget(ServerPlayer player, ChunkPos pos);

        /** 1.16's {@code checkerboardDistance(pos, player, true)} as the put-back answers it, with any legacy mixin's changes. */
        int legacyconnector$legacyDistance(ChunkPos pos, ServerPlayer player);

        net.minecraft.server.level.ServerLevel legacyconnector$level();

        /** The player's view distance as 1.21.1's chunk map applies it. */
        int legacyconnector$viewDistance(ServerPlayer player);
    }

    /**
     * Holds a watched chunk, one ticket per player: 1.7.10 and 1.12 loaded a chunk when its first watcher came and kept it while it had one. Radius
     * {@link #WATCH_RADIUS}: with 0 it would be loaded but never ready to send, with 1 its entities would stand still.
     */
    private static final net.minecraft.server.level.TicketType<java.util.UUID> WATCHED = net.minecraft.server.level.TicketType.create("legacyconnector_watched",
            java.util.Comparator.<java.util.UUID>naturalOrder());
    private static final int WATCH_RADIUS = 2;

    private static final String CHUNK_MAP = "net/minecraft/server/level/ChunkMap";
    private static final String DISTANCE_DESC = "(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/server/level/ServerPlayer;Z)I";

    /** 0 not asked yet, 1 no translated mixin hooks the 1.16 distance test, 2 one does; decided once ({@link LegacyHookTargets}). */
    private static byte distanceHooked;

    /** The game's side of a chunk map's far chunks. */
    public static FarChunkSets.Game<ServerPlayer> game(ChunkMap map) {
        return new FarChunkSets.Game<>() {
            @Override
            public boolean inView(ServerPlayer player, long pos) {
                return player.getChunkTrackingView().contains(ChunkPos.unpack(pos));
            }

            @Override
            public boolean gone(ServerPlayer player) {
                return player.isRemoved() || player.level() != ((Holder) map).legacyconnector$level();
            }

            @Override
            public void hold(ServerPlayer player, long pos) {
                ((Holder) map).legacyconnector$level().getChunkSource().addRegionTicket(WATCHED, ChunkPos.unpack(pos), WATCH_RADIUS, player.getUUID());
            }

            @Override
            public void free(ServerPlayer player, long pos) {
                ((Holder) map).legacyconnector$level().getChunkSource().removeRegionTicket(WATCHED, ChunkPos.unpack(pos), WATCH_RADIUS, player.getUUID());
            }

            @Override
            public void tell(ServerPlayer player, long pos, boolean keep) {
                FarChunks.tell(player, pos, keep);
            }

            @Override
            public void send(ServerPlayer player, long pos) {
                LevelChunk chunk = map.getChunkToSend(pos);
                if (chunk != null) ((Holder) map).legacyconnector$send(player, chunk);
            }

            @Override
            public void forget(ServerPlayer player, long pos) {
                ((Holder) map).legacyconnector$forget(player, ChunkPos.unpack(pos));
            }
        };
    }

    private static FarChunkSets<ServerPlayer> sets(ChunkMap map) {
        return ((Holder) map).legacyconnector$farChunks();
    }

    /** Starts tracking {@code pos} for the player beyond its view; sends the chunk when it is ready and the view does not hold it (1.16: load). */
    public static void track(ChunkMap map, ServerPlayer player, ChunkPos pos) {
        sets(map).track(player, pos.pack());
    }

    /** Stops tracking {@code pos} beyond the view; the client forgets the chunk unless the player's own view holds it (1.16: unload). */
    public static void untrack(ChunkMap map, ServerPlayer player, ChunkPos pos) {
        sets(map).untrack(player, pos.pack());
    }

    /**
     * 1.12's {@code PlayerChunkMapEntry.addPlayer} and 1.7.10's {@code PlayerInstance.addPlayer}: the player watches a chunk its view does not hold, and its client keeps it ({@link FarChunks}).
     * Nothing for a chunk of the view, which 1.12 refused too (the player was already in the entry's list). Unlike {@link #track} the watch ends
     * when the chunk was in the view and leaves it: 1.12 had one list per chunk and took a moving player off it. As in 1.12 the chunk is loaded
     * for the watch (generated when it is new) and stays loaded while anyone watches it: its save passed over the chunks of the player map.
     */
    public static void watch(ChunkMap map, ServerPlayer player, ChunkPos pos) {
        sets(map).watch(player, pos.pack());
    }

    /** 1.12's {@code PlayerChunkMapEntry.removePlayer} for a chunk of {@link #watch}; the player's own view stays the game's. */
    public static void unwatch(ChunkMap map, ServerPlayer player, ChunkPos pos) {
        sets(map).unwatch(player, pos.pack());
    }

    /**
     * A chunk became ready to send: it goes to the players tracking it from outside their view (the game sends it to the others). This runs inside the
     * chunk's ticking future, before {@code ChunkMap.getChunkToSend} answers it, so the chunk itself is passed on.
     */
    public static void chunkReady(ChunkMap map, LevelChunk chunk) {
        sets(map).ready(chunk.getPos().pack(), player -> ((Holder) map).legacyconnector$send(player, chunk));
    }

    /** Whether the player tracks {@code pos} beyond its view (the chunks given to {@link #track} or {@link #watch}). */
    public static boolean tracks(ChunkMap map, ServerPlayer player, long pos) {
        return sets(map).contains(player, pos);
    }

    /**
     * Answer of {@code ChunkMap.isChunkTracked} for a chunk outside the player's view: tracked beyond the view and not waiting to be sent, or
     * (when a legacy mixin changes it) within the view distance by 1.16's distance test, as 1.16's {@code getPlayers} asked it.
     */
    public static boolean trackedOutsideView(ChunkMap map, ServerPlayer player, int x, int z) {
        long pos = ChunkPos.pack(x, z);
        if (player.connection == null || player.connection.chunkSender.isPending(pos)) return false;
        if (tracks(map, player, pos)) return true;
        if (!legacyDistanceHooked()) return false;
        Holder h = (Holder) map;
        // 1.16's view distance counted the border ring (setViewDistance: distance + 1)
        return h.legacyconnector$legacyDistance(new ChunkPos(x, z), player) <= h.legacyconnector$viewDistance(player) + 1;
    }

    /** Whether the chunk stays on the client when 1.21.1 drops it from the player's view; a {@link #watch} of it ends there. */
    public static boolean keeps(ServerPlayer player, ChunkPos pos) {
        return player.level() instanceof net.minecraft.server.level.ServerLevel level && sets(level.getChunkSource().chunkMap).leftView(player, pos.pack());
    }

    /** The player leaves the map (logout, other level): the chunks it tracked beyond its view are forgotten as the view's own are. */
    public static void release(ChunkMap map, ServerPlayer player) {
        sets(map).leave(player);
    }

    static boolean legacyDistanceHooked() {
        byte b = distanceHooked;
        if (b == 0) distanceHooked = b = LegacyHookTargets.hooked(CHUNK_MAP, "checkerboardDistance", DISTANCE_DESC) ? (byte) 2 : (byte) 1;
        return b == 2;
    }
}
