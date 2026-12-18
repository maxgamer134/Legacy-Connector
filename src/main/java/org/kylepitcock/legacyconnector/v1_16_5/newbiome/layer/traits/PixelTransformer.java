package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

/** 1.16's {@code PixelTransformer}: one layer's value at a position. */
@FunctionalInterface
public interface PixelTransformer {
    int apply(int x, int z);
}
