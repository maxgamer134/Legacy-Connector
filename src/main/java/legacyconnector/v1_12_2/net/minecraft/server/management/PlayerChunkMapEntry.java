package legacyconnector.v1_12_2.net.minecraft.server.management;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;

/** One chunk's watchers: a view over the modern chunk map (its players are read live). */
public class PlayerChunkMapEntry {
    private final PlayerChunkMap playerChunkMap;
    private final ChunkPos pos;

    /** Phantom field: reads are redirected to {@code mcc$get$players} (the players watching the chunk now). */
    @Deprecated
    public List<EntityPlayerMP> players;

    public PlayerChunkMapEntry(PlayerChunkMap mapIn, int chunkX, int chunkZ) {
        this.playerChunkMap = mapIn;
        this.pos = new ChunkPos(chunkX, chunkZ);
    }

    public static List<EntityPlayerMP> mcc$get$players(PlayerChunkMapEntry e) {
        return e.mcc$base$getWatchingPlayers();
    }

    /** Phantom field: reads are redirected to {@code mcc$get$chunk} (the watched chunk, null when not loaded). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk;

    public static legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk mcc$get$chunk(PlayerChunkMapEntry e) {
        return e.getChunk();
    }

    /** The watched chunk, null while it is not loaded. */
    public legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk getChunk() {
        var level = playerChunkMap.mcc$level();
        if (level == null) return null;
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        return world == null ? null : world.getChunkProvider().getLoadedChunk(pos.x, pos.z);
    }

    public ChunkPos getPos() {
        return pos;
    }

    public List<EntityPlayerMP> getWatchingPlayers() {
        return mcc$base$getWatchingPlayers();
    }

    /** The value of {@link #getWatchingPlayers()}, for the phantom field accessor (mods override the getter to read the field). */
    private List<EntityPlayerMP> mcc$base$getWatchingPlayers() {
        var left = mcc$takenOff.left(playerChunkMap.mcc$watchers(pos.x, pos.z), pos.mcc$modern());
        List<EntityPlayerMP> now = new java.util.ArrayList<>();
        for (EntityPlayerMP p : playerChunkMap.mcc$players(pos.x, pos.z)) if (left.contains(p.mcc$serverPlayer())) now.add(p);
        if (!now.equals(mcc$list)) {
            mcc$list.clear();
            mcc$list.addAll(now);
        }
        return mcc$list;
    }

    /** The one list of this entry, as in 1.12.2: who was given it before sees who comes and goes. */
    private final List<EntityPlayerMP> mcc$list = new java.util.ArrayList<>();
    /** The players a mod took off this entry whose own view still holds the chunk. */
    private final org.kylebeep.legacyconnector.core.TakenOffWatchers mcc$takenOff = new org.kylebeep.legacyconnector.core.TakenOffWatchers();

    public boolean containsPlayer(EntityPlayerMP player) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        return sp != null && playerChunkMap.mcc$watchers(pos.x, pos.z).contains(sp) && !mcc$takenOff.isOff(sp, pos.mcc$modern());
    }

    public boolean hasPlayerMatching(com.google.common.base.Predicate<EntityPlayerMP> predicate) {
        for (EntityPlayerMP p : getWatchingPlayers()) if (predicate.apply(p)) return true;
        return false;
    }

    /** Whether a watcher matching the predicate stands within {@code range} blocks (horizontally) of the chunk's centre. */
    public boolean hasPlayerMatchingInRange(double range, com.google.common.base.Predicate<EntityPlayerMP> predicate) {
        double cx = (pos.x << 4) + 8.0D;
        double cz = (pos.z << 4) + 8.0D;
        for (EntityPlayerMP p : getWatchingPlayers()) {
            var m = p.mcc$player();
            if (m == null || !predicate.apply(p)) continue;
            double dx = cx - m.getX();
            double dz = cz - m.getZ();
            if (dx * dx + dz * dz < range * range) return true;
        }
        return false;
    }

    /** Phantom field: {@link #isSentToPlayers()}; a mod that writes it decides for its entry object. */
    @Deprecated
    private boolean sentToPlayers;
    private Boolean mcc$sent;

    public static boolean mcc$get$sentToPlayers(PlayerChunkMapEntry e) {
        return e.mcc$base$sent();
    }

    public static void mcc$set$sentToPlayers(PlayerChunkMapEntry e, boolean value) {
        e.mcc$sent = value;
    }

    /**
     * The chunk was sent to its watchers (here: it is loaded and someone watches it). A chunk in a player's view that is still being made was not: 1.12.2's
     * spawners ask this before they read a chunk, and a read of an unmade one makes it while the server waits (#749).
     */
    public boolean isSentToPlayers() {
        return mcc$base$sent();
    }

    private boolean mcc$base$sent() {
        if (mcc$sent != null) return mcc$sent;
        if (!playerChunkMap.contains(pos.x, pos.z) || !playerChunkMap.mcc$loaded(pos.x, pos.z)) return false;
        // every watcher has a player view: whether there is one needs no list of views (a mod's own entry may answer the list itself)
        if (getClass() == PlayerChunkMapEntry.class) return !playerChunkMap.mcc$watchers(pos.x, pos.z).isEmpty();
        return !getWatchingPlayers().isEmpty();
    }

    public void sendPacket(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packetIn) {
        var modern = packetIn == null ? null : packetIn.mcc$modern();
        if (modern == null && packetIn instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity te) {
            modern = te.mcc$modern(playerChunkMap.mcc$level());
        }
        if (modern == null) return;
        for (var sp : playerChunkMap.mcc$watchers(pos.x, pos.z)) sp.connection.send(modern);
    }

    public void blockChanged(int x, int y, int z) {
        playerChunkMap.markBlockForUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((pos.x << 4) + x, y, (pos.z << 4) + z));
    }

    /** Sends the chunk to a player whose own view does not hold it and keeps it up to date there (a camera far away); the view's own chunks are the game's. */
    public void addPlayer(EntityPlayerMP player) {
        if (player != null) mcc$takenOff.back(player.mcc$serverPlayer());
        var sp = mcc$here(player);
        if (sp != null) org.kylebeep.legacyconnector.core.ExtraChunkTracking.watch(playerChunkMap.mcc$level().getChunkSource().chunkMap, sp, pos.mcc$modern());
    }

    /**
     * Takes a chunk of {@link #addPlayer} back; a chunk of the player's own view stays with the game and its client. As in 1.12.2 the player is off this entry's list
     * afterwards.
     */
    public void removePlayer(EntityPlayerMP player) {
        var sp = mcc$here(player);
        if (sp != null) org.kylebeep.legacyconnector.core.ExtraChunkTracking.unwatch(playerChunkMap.mcc$level().getChunkSource().chunkMap, sp, pos.mcc$modern());
        if (player != null && player.mcc$serverPlayer() != null) {
            mcc$takenOff.take(player.mcc$serverPlayer(), pos.mcc$modern());
            mcc$base$getWatchingPlayers();
        }
    }

    private net.minecraft.server.level.ServerPlayer mcc$here(EntityPlayerMP player) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        return sp != null && sp.connection != null && playerChunkMap.mcc$level() != null && sp.level() == playerChunkMap.mcc$level() ? sp : null;
    }

    public void update() {
    }
}
