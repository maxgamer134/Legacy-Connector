package org.kylepitcock.legacyconnector.v1_16_5.newbiome.context;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.LazyArea;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.PixelTransformer;

/**
 * 1.16's {@code LazyAreaContext} (MCP {@code LazyAreaLayerContext}): seeds each layer from the world seed and a salt, with 1.16's linear
 * congruential mixing, and its biome noise from a java.util.Random-equivalent source (same values as 1.16).
 */
public class LazyAreaContext implements BigContext<LazyArea> {
    private final Long2IntLinkedOpenHashMap cache;
    private final int maxCache;
    private final ImprovedNoise biomeNoise;
    private final long seed;
    private long rval;

    public LazyAreaContext(int maxCache, long seed, long salt) {
        this.seed = mixSeed(seed, salt);
        this.biomeNoise = new ImprovedNoise(new LegacyRandomSource(seed));
        this.cache = new Long2IntLinkedOpenHashMap(16, 0.25F);
        this.cache.defaultReturnValue(Integer.MIN_VALUE);
        this.maxCache = maxCache;
    }

    @Override
    public LazyArea createResult(PixelTransformer transformer) {
        return new LazyArea(this.cache, this.maxCache, transformer);
    }

    @Override
    public LazyArea createResult(PixelTransformer transformer, LazyArea parent) {
        return new LazyArea(this.cache, Math.min(1024, parent.getMaxCache() * 4), transformer);
    }

    @Override
    public LazyArea createResult(PixelTransformer transformer, LazyArea first, LazyArea second) {
        return new LazyArea(this.cache, Math.min(1024, Math.max(first.getMaxCache(), second.getMaxCache()) * 4), transformer);
    }

    @Override
    public void initRandom(long x, long z) {
        long l = this.seed;
        l = LinearCongruentialGenerator.next(l, x);
        l = LinearCongruentialGenerator.next(l, z);
        l = LinearCongruentialGenerator.next(l, x);
        l = LinearCongruentialGenerator.next(l, z);
        this.rval = l;
    }

    @Override
    public int nextRandom(int bound) {
        int i = (int) Math.floorMod(this.rval >> 24, (long) bound);
        this.rval = LinearCongruentialGenerator.next(this.rval, this.seed);
        return i;
    }

    @Override
    public ImprovedNoise getBiomeNoise() {
        return this.biomeNoise;
    }

    @Override
    public long getMixedSeed() {
        return this.seed;
    }

    private static long mixSeed(long seed, long salt) {
        long l = LinearCongruentialGenerator.next(salt, salt);
        l = LinearCongruentialGenerator.next(l, salt);
        l = LinearCongruentialGenerator.next(l, salt);
        long m = LinearCongruentialGenerator.next(seed, l);
        m = LinearCongruentialGenerator.next(m, l);
        return LinearCongruentialGenerator.next(m, l);
    }
}
