package legacyconnector.v1_7_10.net.minecraft.world.biome;


/** Caches the biomes of 16x16 areas of a chunk manager, as vanilla's did (mods' managers read it per block). */
public class BiomeCache {
    private final WorldChunkManager chunkManager;
    // the two containers 1.7.10 kept, under its names: a mod may put its own map in by reflection and empty the list
    private legacyconnector.v1_7_10.net.minecraft.util.LongHashMap cacheMap = new legacyconnector.v1_7_10.net.minecraft.util.LongHashMap();
    private final java.util.List<BiomeCacheBlock> cache = new java.util.ArrayList<>();

    public BiomeCache(WorldChunkManager chunkManager) {
        this.chunkManager = chunkManager;
    }

    private static long key(int bx, int bz) {
        return (long) bx & 0xFFFFFFFFL | ((long) bz & 0xFFFFFFFFL) << 32;
    }

    private BiomeCacheBlock block(int x, int z) {
        int bx = x >> 4, bz = z >> 4;
        long key = key(bx, bz);
        synchronized (cache) {
            if (cacheMap.getValueByKey(key) instanceof BiomeCacheBlock known) return known;
        }
        BiomeCacheBlock made = new BiomeCacheBlock(this, bx, bz, chunkManager.mcc$cacheArea(bx << 4, bz << 4));
        synchronized (cache) {
            if (cacheMap.getValueByKey(key) instanceof BiomeCacheBlock known) return known;
            if (cache.size() > 4096) clear();
            cacheMap.add(key, made);
            cache.add(made);
        }
        return made;
    }

    private void clear() {
        for (BiomeCacheBlock b : cache) cacheMap.remove(key(b.xPosition, b.zPosition));
        cache.clear();
    }

    public BiomeGenBase[] getCachedBiomes(int x, int z) {
        return block(x, z).biomes;
    }

    /**
     * The block of the 16x16 area containing block position (x, z) (1.4 to 1.7 API; coordinates are block positions), the cached one as
     * vanilla returned it. Its rainfall (and the temperatures 1.4 to 1.6 kept) come from the chunk manager when a mod first asks for it.
     */
    public BiomeCacheBlock getBiomeCacheBlock(int x, int z) {
        BiomeCacheBlock block = block(x, z);
        block.mcc$fillClimate(chunkManager);
        block.lastAccessTime = System.currentTimeMillis();
        return block;
    }

    public BiomeGenBase getBiomeGenAt(int x, int z) {
        return getCachedBiomes(x, z)[x & 15 | (z & 15) << 4];
    }

    public void cleanupCache() {
        synchronized (cache) {
            if (cache.size() > 1024) clear();
        }
    }

    WorldChunkManager mcc$chunkManager() {
        return chunkManager;
    }
}
