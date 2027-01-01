package legacyconnector.v1_12_2.net.minecraft.world.biome;

/**
 * 1.12.2 per-chunk cache of a biome provider's per-block biomes (16x16 per chunk), dropped after 15 seconds unused. Thread-safe
 * (world generation runs on several threads).
 */
public class BiomeCache {
    private final BiomeProvider provider;
    // the two containers 1.12.2 kept, under its names: a mod puts its own map in by reflection and empties the list to forget the biomes
    private it.unimi.dsi.fastutil.longs.Long2ObjectMap<Block> cacheMap = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>(4096);
    private final java.util.List<Block> cache = new java.util.ArrayList<>();
    private long lastCleanupTime;

    public BiomeCache(BiomeProvider provider) {
        this.provider = provider;
    }

    private static long key(int cx, int cz) {
        return (long) cx & 4294967295L | ((long) cz & 4294967295L) << 32;
    }

    private Block entry(int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        long key = key(cx, cz);
        Block b;
        synchronized (cache) {
            b = cacheMap.get(key);
        }
        if (b == null) {
            Block made = new Block(cx, cz); // generated outside the lock: the provider runs the mod's layers
            synchronized (cache) {
                b = cacheMap.get(key);
                if (b == null) {
                    b = made;
                    cacheMap.put(key, b);
                    cache.add(b);
                }
            }
        }
        b.lastAccessTime = System.currentTimeMillis();
        return b;
    }

    public Biome getBiome(int x, int z, Biome defaultValue) {
        Biome b = entry(x, z).biomes[(x & 15) | (z & 15) << 4];
        return b == null ? defaultValue : b;
    }

    public void cleanupCache() {
        long now = System.currentTimeMillis();
        synchronized (cache) {
            if (now - lastCleanupTime < 7500L) return;
            lastCleanupTime = now;
            cache.removeIf(b -> {
                if (now - b.lastAccessTime <= 30000L) return false;
                cacheMap.remove(key(b.x, b.z));
                return true;
            });
        }
    }

    public Biome[] getCachedBiomes(int x, int z) {
        return entry(x, z).biomes;
    }

    public class Block {
        public final Biome[] biomes = new Biome[256];
        public final int x;
        public final int z;
        public volatile long lastAccessTime;

        public Block(int x, int z) {
            this.x = x;
            this.z = z;
            // the same biomes whatever was asked before (LayerRandoms)
            legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer.mcc$randoms.area(provider, provider, x << 4, z << 4, 16, 16,
                    () -> provider.getBiomes(biomes, x << 4, z << 4, 16, 16, false));
        }
    }
}
