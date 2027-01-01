package org.kylebeep.legacyconnector.core;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/**
 * The players an old mod took off a chunk's watchers ({@code PlayerInstance.removePlayer} up to 1.7.10, {@code PlayerChunkMapEntry.removePlayer} in 1.12.2) while
 * their own view still holds the chunk, which stays the game's: its client has the chunk and is told of its changes. In the originals such a player was off the
 * list until the chunk came into the square of the view distance (again); today's view has a border one chunk beyond that square, which no old game knew.
 *
 * <p>One belongs to one watcher object. The objects are kept ({@link ChunkWatcherTable}), so {@link #lookAround} sees who walks away and back while no mod asks.
 */
public final class TakenOffWatchers {
    /** Whether the chunk has been outside the player's square since. */
    private final Map<ServerPlayer, Boolean> off = new IdentityHashMap<>();
    private net.minecraft.world.level.Level level;
    /** Those with somebody off, and their chunk. */
    private static final Map<TakenOffWatchers, ChunkPos> OPEN = new IdentityHashMap<>();

    static {
        WorldStateReset.onServerStopped(OPEN::clear);
    }

    public void take(ServerPlayer player, ChunkPos chunk) {
        if (player == null) return;
        level = player.level();
        off.put(player, !inSquare(player, chunk));
        OPEN.put(this, chunk);
    }

    /** At the end of a tick of the server: who has left the square since, who is back in it, and who is gone. */
    public static void lookAround() {
        if (!OPEN.isEmpty()) OPEN.entrySet().removeIf(e -> e.getKey().settled(e.getValue()));
    }

    private boolean settled(ChunkPos chunk) {
        off.keySet().removeIf(player -> player.isRemoved() || player.hasDisconnected()); // a new player object watches anew
        for (ServerPlayer player : List.copyOf(off.keySet())) returned(player, chunk);
        return off.isEmpty();
    }

    public void back(ServerPlayer player) {
        off.remove(player);
    }

    public boolean isOff(ServerPlayer player, ChunkPos chunk) {
        return off.containsKey(player) && !returned(player, chunk);
    }

    /** {@code watching} (all who have the chunk now) without those who are off. */
    public List<ServerPlayer> left(List<ServerPlayer> watching, ChunkPos chunk) {
        if (off.isEmpty()) return watching;
        off.keySet().removeIf(player -> watching.stream().noneMatch(w -> w == player)); // gone: who comes back watches it again
        return watching.stream().filter(player -> !isOff(player, chunk)).toList();
    }

    private boolean returned(ServerPlayer player, ChunkPos chunk) {
        boolean in = inSquare(player, chunk);
        if (in && off.get(player)) {
            off.remove(player);
            return true;
        }
        if (!in) off.put(player, true);
        return false;
    }

    private boolean inSquare(ServerPlayer player, ChunkPos chunk) {
        return player.level() == level && player.getChunkTrackingView() instanceof ChunkTrackingView.Positioned view && view.center().getChessboardDistance(chunk) <= view.viewDistance();
    }
}
