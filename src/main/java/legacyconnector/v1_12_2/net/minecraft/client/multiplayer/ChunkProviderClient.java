package legacyconnector.v1_12_2.net.minecraft.client.multiplayer;

import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;

/**
 * The client world's chunks ({@code WorldClient.getChunkProvider()}): the chunks the server sent. Chunks come and go with the server's
 * packets, so loading and unloading by hand changes nothing.
 */
public class ChunkProviderClient implements legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider {
    private final legacyconnector.v1_12_2.net.minecraft.world.World world;

    public ChunkProviderClient(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        this.world = world;
    }

    @Override
    public Chunk getLoadedChunk(int x, int z) {
        return world.mcc$serverChunkProvider().getLoadedChunk(x, z);
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        return world.mcc$serverChunkProvider().provideChunk(x, z);
    }

    /** The chunk if the server sent it, else an empty one (as 1.12's client did). */
    public Chunk loadChunk(int x, int z) {
        return provideChunk(x, z);
    }

    public void unloadChunk(int x, int z) {
    }

    @Override
    public boolean tick() {
        return false;
    }

    @Override
    public String makeString() {
        return "MultiplayerChunkCache: " + world.mcc$level().getChunkSource().getLoadedChunksCount();
    }

    @Override
    public boolean isChunkGeneratedAt(int x, int z) {
        return getLoadedChunk(x, z) != null;
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the chunks by packed position (redirected to {@link #mcc$get$loadedChunks}); a view that answers lookups from the game's client chunk cache. */
    @Deprecated
    public it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> loadedChunks;

    public static it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> mcc$get$loadedChunks(ChunkProviderClient p) {
        long now = p.world.mcc$level().getGameTime();
        if (p.mcc$loaded == null || p.mcc$loadedAt != now) {
            p.mcc$loaded = p.mcc$collect();
            p.mcc$loadedAt = now;
        }
        return p.mcc$loaded;
    }

    private it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> mcc$loaded;
    private long mcc$loadedAt;

    /** The chunks around the player the client holds, for mods that walk the map (Mahou Tsukai's ley lines, every frame: collected once a tick). */
    private it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> mcc$collect() {
        ChunkProviderClient p = this;
        var out = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Chunk>() {
            @Override
            public Chunk get(long key) {
                return p.getLoadedChunk((int) key, (int) (key >>> 32));
            }

            @Override
            public boolean containsKey(long key) {
                return get(key) != null;
            }
        };
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.player == null) return out;
        int radius = mc.options.getEffectiveRenderDistance() + 3;
        var center = mc.player.chunkPosition();
        for (int x = center.x() - radius; x <= center.x() + radius; x++) {
            for (int z = center.z() - radius; z <= center.z() + radius; z++) {
                Chunk chunk = getLoadedChunk(x, z);
                if (chunk != null) out.put(x & 0xFFFFFFFFL | (long) z << 32, chunk);
            }
        }
        return out;
    }
}
