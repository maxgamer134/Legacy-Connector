package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RareBiomeLargeLayer} (MCP AddBambooForestLayer: bamboo jungle), 1.16's algorithm. */
public enum RareBiomeLargeLayer implements C1Transformer {
    INSTANCE;

    @Override
    public int apply(Context context, int value) {
        return context.nextRandom(10) == 0 && value == 21 ? 168 : value;
    }
}
