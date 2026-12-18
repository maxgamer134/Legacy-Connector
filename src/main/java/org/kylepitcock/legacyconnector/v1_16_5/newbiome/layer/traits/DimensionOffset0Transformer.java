package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

/** 1.16's {@code DimensionOffset0Transformer}. */
public interface DimensionOffset0Transformer extends DimensionTransformer {
    @Override
    default int getParentX(int x) {
        return x;
    }

    @Override
    default int getParentY(int z) {
        return z;
    }
}
