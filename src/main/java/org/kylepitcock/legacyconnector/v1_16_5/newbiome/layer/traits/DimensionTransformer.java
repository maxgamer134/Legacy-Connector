package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

/** 1.16's {@code DimensionTransformer}: where a layer reads its parent. */
public interface DimensionTransformer {
    int getParentX(int x);

    int getParentY(int z);
}
