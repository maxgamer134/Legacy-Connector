package org.kylepitcock.legacyconnector.v1_16_5.newbiome.context;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.PixelTransformer;

/** 1.16's {@code BigContext} (MCP {@code IExtendedNoiseRandom}): a context that makes areas and seeds itself per pixel. */
public interface BigContext<R extends Area> extends Context {
    void initRandom(long x, long z);

    R createResult(PixelTransformer transformer);

    default R createResult(PixelTransformer transformer, R parent) {
        return createResult(transformer);
    }

    default R createResult(PixelTransformer transformer, R first, R second) {
        return createResult(transformer);
    }

    default int random(int a, int b) {
        return nextRandom(2) == 0 ? a : b;
    }

    default int random(int a, int b, int c, int d) {
        int i = nextRandom(4);
        if (i == 0) return a;
        if (i == 1) return b;
        return i == 2 ? c : d;
    }

    long getMixedSeed();
}
