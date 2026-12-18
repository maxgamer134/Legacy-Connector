package org.kylepitcock.legacyconnector.v1_16_5.newbiome.area;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.PixelTransformer;

/** 1.16's {@code LazyArea}: a layer's pixels computed on demand, with a bounded cache shared by the stack (as 1.16, synchronized on it). */
public final class LazyArea implements Area {
    private final PixelTransformer transformer;
    private final Long2IntLinkedOpenHashMap cache;
    private final int maxCache;

    public LazyArea(Long2IntLinkedOpenHashMap cache, int maxCache, PixelTransformer transformer) {
        this.cache = cache;
        this.maxCache = maxCache;
        this.transformer = transformer;
    }

    @Override
    public int get(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        synchronized (this.cache) {
            int cached = this.cache.get(key);
            if (cached != Integer.MIN_VALUE) return cached;
            int value = this.transformer.apply(x, z);
            this.cache.put(key, value);
            if (this.cache.size() > this.maxCache) {
                for (int i = 0; i < this.maxCache / 16; ++i) this.cache.removeFirstInt();
            }
            return value;
        }
    }

    public int getMaxCache() {
        return this.maxCache;
    }
}
