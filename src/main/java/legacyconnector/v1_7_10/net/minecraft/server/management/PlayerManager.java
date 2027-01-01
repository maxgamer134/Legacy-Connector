package legacyconnector.v1_7_10.net.minecraft.server.management;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge;

/**
 * The chunk watchers of a world, over the modern chunk map: mods send a packet to everyone who sees a chunk, mark
 * blocks for resending and read who watches a chunk.
 */
public class PlayerManager {
    private final ServerLevel level;

    /** 1.7.10's constructor from a world (a mod's own manager for a world: it acts on that world's real level). */
    public PlayerManager(legacyconnector.v1_7_10.net.minecraft.world.WorldServer world) {
        this((ServerLevel) world.mcc$fullLevel());
    }

    public PlayerManager(ServerLevel level) {
        this.level = level;
    }

    public legacyconnector.v1_7_10.net.minecraft.world.WorldServer getWorldServer() {
        return (legacyconnector.v1_7_10.net.minecraft.world.WorldServer) legacyconnector.v1_7_10.net.minecraft.world.WorldServer.mcc$wrap(level);
    }

    /** The chunks' watcher objects, one per chunk as in 1.7.10: what a mod did to one holds for who looks it up again. */
    private final org.kylebeep.legacyconnector.core.ChunkWatcherTable<PlayerInstance> mcc$instances = new org.kylebeep.legacyconnector.core.ChunkWatcherTable<>();

    /** The watchers of a chunk; without {@code create} null when nobody watches it, also after a mod took the last player off. */
    public PlayerInstance getOrCreateChunkWatcher(int chunkX, int chunkZ, boolean create) {
        if (!create && org.kylebeep.legacyconnector.core.ReadyChunks.holder(level, chunkX, chunkZ) == null) return null;
        return mcc$instances.get(level, chunkX, chunkZ, create, () -> new PlayerInstance(chunkX, chunkZ), i -> PlayerInstance.mcc$get$playersWatchingChunk(i).isEmpty());
    }

    public boolean func_152621_a(int chunkX, int chunkZ) {
        return !level.getChunkSource().chunkMap.getPlayers(new ChunkPos(chunkX, chunkZ), false).isEmpty();
    }

    /** Resends the block to every player who sees it (on the next chunk update). */
    public void markBlockForUpdate(int x, int y, int z) {
        // 1.7.10 ignored a position outside the world, modern chunk holders throw
        if (!level.isOutsideBuildHeight(y)) level.getChunkSource().blockChanged(new BlockPos(x, y, z));
    }

    /** How far players see, in blocks, for a view distance in chunks. */
    public static int getFurthestViewableBlock(int distance) {
        return distance * 16 - 16;
    }

    public void updatePlayerInstances() {
    }

    public void addPlayer(EntityPlayerMP player) {
    }

    /** Set when {@code updatePlayerPertinentChunks} ran (the modern game moves the player's chunk view; coremod hooks decide whether it does). */
    public static final ThreadLocal<Boolean> MCC_UPDATED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public void updatePlayerPertinentChunks(EntityPlayerMP player) {
        MCC_UPDATED.set(Boolean.TRUE);
    }

    public void filterChunkLoadQueue(EntityPlayerMP player) {
    }

    public void func_152622_a(int viewDistance) {
    }

    /** The players watching one chunk. */
    public class PlayerInstance {
        private final int chunkX;
        private final int chunkZ;

        /** Phantom: redirected to {@code mcc$get$playersWatchingChunk}. */
        @Deprecated
        public List playersWatchingChunk;

        PlayerInstance(int chunkX, int chunkZ) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        /** The one list of this watcher, as in 1.7.10: who was given it before sees who comes and goes. */
        private final List<EntityPlayerMP> mcc$list = new ArrayList<>();
        /** The players a mod took off this watcher whose own view still holds the chunk. */
        private final org.kylebeep.legacyconnector.core.TakenOffWatchers mcc$takenOff = new org.kylebeep.legacyconnector.core.TakenOffWatchers();

        /**
         * Everybody who has the chunk. That is one chunk more on each side than 1.7.10's square of the view distance: the client holds that border today, and what a mod
         * sends to this list has to reach it.
         */
        public static List mcc$get$playersWatchingChunk(PlayerInstance instance) {
            var pos = new ChunkPos(instance.chunkX, instance.chunkZ);
            List<EntityPlayerMP> now = new ArrayList<>();
            for (var p : instance.mcc$takenOff.left(instance.mcc$level().getChunkSource().chunkMap.getPlayers(pos, false), pos)) {
                now.add((EntityPlayerMP) EntityBridge.wrap(p));
            }
            if (!now.equals(instance.mcc$list)) {
                instance.mcc$list.clear();
                instance.mcc$list.addAll(now);
            }
            return instance.mcc$list;
        }

        ServerLevel mcc$level() {
            return level;
        }

        private ChunkHolder mcc$holder() {
            return org.kylebeep.legacyconnector.core.ReadyChunks.holder(level, chunkX, chunkZ);
        }

        public void sendToAllPlayersWatchingChunk(legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
            if (packet instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket proxy) {
                FmlChannelBridge.sendToChunkWatchers(proxy, level, new ChunkPos(chunkX, chunkZ));
            } else if (packet != null) {
                for (var p : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(chunkX, chunkZ), false)) {
                    new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer((EntityPlayerMP) EntityBridge.wrap(p)).sendPacket(packet);
                }
            }
        }

        /** Marks a block (chunk-local coordinates) as changed. */
        public void flagChunkForUpdate(int x, int y, int z) {
            ChunkHolder holder = mcc$holder();
            if (holder != null && !level.isOutsideBuildHeight(y)) holder.blockChanged(new BlockPos((chunkX << 4) + x, y, (chunkZ << 4) + z));
        }

        /** Sends the blocks changed in this chunk to its watchers now. */
        public void sendChunkUpdate() {
            ChunkHolder holder = mcc$holder();
            if (holder == null) return;
            var chunk = holder.getTickingChunk();
            if (chunk != null) holder.broadcastChanges(chunk);
        }

        /** Sends the chunk to a player whose own view does not hold it and keeps it up to date there (a camera far away); the view's own chunks are the game's. */
        public void addPlayer(EntityPlayerMP player) {
            if (player != null) mcc$takenOff.back(player.mcc$serverPlayer());
            var here = mcc$here(player);
            if (here != null) org.kylebeep.legacyconnector.core.ExtraChunkTracking.watch(level.getChunkSource().chunkMap, here, new ChunkPos(chunkX, chunkZ));
        }

        /**
         * Takes a chunk of {@link #addPlayer} back; a chunk of the player's own view stays with the game and its client. As in the original (read in 1.4.7 and 1.7.10) the
         * player is off this watcher's list afterwards: a mod that clears a chunk takes off the first one until nobody is left.
         */
        public void removePlayer(EntityPlayerMP player) {
            var here = mcc$here(player);
            if (here != null) org.kylebeep.legacyconnector.core.ExtraChunkTracking.unwatch(level.getChunkSource().chunkMap, here, new ChunkPos(chunkX, chunkZ));
            if (player != null && player.mcc$serverPlayer() != null) {
                mcc$takenOff.take(player.mcc$serverPlayer(), new ChunkPos(chunkX, chunkZ));
                mcc$get$playersWatchingChunk(this);
            }
        }

        private net.minecraft.server.level.ServerPlayer mcc$here(EntityPlayerMP player) {
            var here = player == null ? null : player.mcc$serverPlayer();
            return here != null && here.connection != null && here.level() == level ? here : null;
        }

        public void processChunk() {
        }
    }

    public boolean isPlayerWatchingChunk(EntityPlayerMP player, int chunkX, int chunkZ) {
        var pos = new ChunkPos(chunkX, chunkZ);
        var sp = player.mcc$serverPlayer();
        if (!level.getChunkSource().chunkMap.getPlayers(pos, false).contains(sp)) return false;
        var watcher = mcc$instances.known(chunkX, chunkZ);
        return watcher == null || !watcher.mcc$takenOff.isOff(sp, pos);
    }

    public void removePlayer(EntityPlayerMP player) {
    }

    private int mcc$viewRadius = -1;

    /** Phantom: how many chunks around a player are sent; kept when a mod writes it, the server's setting stays. */
    @Deprecated
    public int playerViewRadius;

    public static int mcc$get$playerViewRadius(PlayerManager e) {
        if (e.mcc$viewRadius >= 0) return e.mcc$viewRadius;
        return e.level == null ? 0 : e.level.getServer().getPlayerList().getViewDistance();
    }

    public static void mcc$set$playerViewRadius(PlayerManager e, int v) {
        e.mcc$viewRadius = v;
    }
}
