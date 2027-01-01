package legacyconnector.v1_12_2.net.minecraft.server.management;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/**
 * Which players watch which chunks of a server world: a view over the modern level's chunk map (the modern game adds and
 * removes watchers itself, so the add/remove calls only matter for its own bookkeeping).
 */
public class PlayerChunkMap {
    private final net.minecraft.server.level.ServerLevel level;

    public PlayerChunkMap(net.minecraft.server.level.ServerLevel level) {
        this.level = level;
    }

    public PlayerChunkMap(legacyconnector.v1_12_2.net.minecraft.world.WorldServer world) {
        this(world.mcc$serverLevel());
    }

    public net.minecraft.server.level.ServerLevel mcc$level() {
        return level;
    }

    public legacyconnector.v1_12_2.net.minecraft.world.WorldServer getWorldServer() {
        return (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    List<net.minecraft.server.level.ServerPlayer> mcc$watchers(int x, int z) {
        return level == null ? List.of() : level.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(x, z), false);
    }

    /**
     * The loaded chunks players watch (each once): what 1.12's iterator gave mods that tick chunks themselves (seasons, random updates).
     * Built from the players' view areas when called.
     */
    public java.util.Iterator<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> getChunkIterator() {
        if (level == null) return java.util.Collections.emptyIterator();
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        int radius = level.getServer().getPlayerList().getViewDistance();
        var seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        List<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> out = new ArrayList<>();
        for (var player : level.players()) {
            var center = player.chunkPosition();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int x = center.x + dx;
                    int z = center.z + dz;
                    if (!seen.add(net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                    var chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk != null) out.add(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world, chunk));
                }
            }
        }
        return out.iterator();
    }

    /**
     * Forgets a chunk's entry: players who watch it only because a mod added them ({@link PlayerChunkMapEntry#addPlayer}) stop doing so, and the chunk may
     * unload. The players' own view areas stay the game's, which makes the entry anew while one of them covers the chunk.
     */
    public void removeEntry(PlayerChunkMapEntry entry) {
        for (var player : List.copyOf(entry.getWatchingPlayers())) entry.removePlayer(player);
        var chunk = entry.getChunk();
        if (chunk != null && getWorldServer() != null) getWorldServer().getChunkProvider().queueUnload(chunk);
    }

    public boolean contains(int chunkX, int chunkZ) {
        return level != null && org.kylebeep.legacyconnector.core.ReadyChunks.holder(level, chunkX, chunkZ) != null;
    }

    /** Whether the chunk is loaded to the end, so that it can be sent. */
    public boolean mcc$loaded(int x, int z) {
        return level != null && org.kylebeep.legacyconnector.core.ReadyChunks.ready(level, x, z);
    }

    /** The chunks' entries, one per chunk as in 1.12.2: what a mod did to one holds for who looks it up again. */
    private final org.kylebeep.legacyconnector.core.ChunkWatcherTable<PlayerChunkMapEntry> mcc$entries = new org.kylebeep.legacyconnector.core.ChunkWatcherTable<>();

    /** The chunk's watcher entry, or null when nobody watches it, also after a mod took the last player off. */
    public PlayerChunkMapEntry getEntry(int x, int z) {
        return contains(x, z) ? mcc$entry(x, z, false) : null;
    }

    public PlayerChunkMapEntry getOrCreateEntry(int chunkX, int chunkZ) {
        return level == null ? new PlayerChunkMapEntry(this, chunkX, chunkZ) : mcc$entry(chunkX, chunkZ, true);
    }

    private PlayerChunkMapEntry mcc$entry(int x, int z, boolean create) {
        return mcc$entries.get(level, x, z, create, () -> new PlayerChunkMapEntry(this, x, z), e -> e.getWatchingPlayers().isEmpty());
    }

    public boolean isPlayerWatchingChunk(EntityPlayerMP player, int chunkX, int chunkZ) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null || !mcc$watchers(chunkX, chunkZ).contains(sp)) return false;
        var entry = mcc$entries.known(chunkX, chunkZ);
        return entry == null || entry.containsPlayer(player);
    }

    /** Sends the block's new state to the players watching its chunk. */
    public void markBlockForUpdate(BlockPos pos) {
        // 1.12.2 ignored a position outside the world, modern chunk holders throw
        if (level != null && pos != null && !level.isOutsideBuildHeight(pos.getY())) level.getChunkSource().blockChanged(pos.mcc$modern());
    }

    public void addPlayer(EntityPlayerMP player) {
    }

    public void removePlayer(EntityPlayerMP player) {
    }

    public void updateMovingPlayer(EntityPlayerMP player) {
    }

    public void tick() {
    }

    public List<EntityPlayerMP> mcc$players(int x, int z) {
        List<EntityPlayerMP> out = new ArrayList<>();
        for (var sp : mcc$watchers(x, z)) {
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(sp) instanceof EntityPlayerMP mp) out.add(mp);
        }
        return out;
    }

    /** Phantom: how many chunks around a player are sent; redirected to {@link #mcc$get$playerViewRadius}. */
    @Deprecated
    public int playerViewRadius;
    private int mcc$viewRadius = -1;

    /** The value a mod wrote, else the server's view distance. */
    public static int mcc$get$playerViewRadius(PlayerChunkMap m) {
        if (m.mcc$viewRadius >= 0) return m.mcc$viewRadius;
        return m.level == null ? 0 : m.level.getServer().getPlayerList().getViewDistance();
    }

    /** Kept for the mod that wrote it: which chunks a player gets stays the server's setting. The server's own value puts back the plain answer. */
    public static void mcc$set$playerViewRadius(PlayerChunkMap m, int radius) {
        m.mcc$viewRadius = m.level != null && radius == m.level.getServer().getPlayerList().getViewDistance() ? -1 : radius;
    }

    /** The view distance is the server's setting. */
    public void setPlayerViewRadius(int radius) {
    }

    public static int getFurthestViewableBlock(int distance) {
        return distance * 16 - 16;
    }
}
