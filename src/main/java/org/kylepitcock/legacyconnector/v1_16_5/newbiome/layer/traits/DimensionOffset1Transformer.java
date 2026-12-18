package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

/** 1.16's {@code DimensionOffset1Transformer}. */
public interface DimensionOffset1Transformer extends DimensionTransformer {
    @Override
    default int getParentX(int x) {
        return x - 1;
    }

    @Override
    default int getParentY(int z) {
        return z - 1;
    }
}
