package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RareBiomeSpotLayer} (MCP RareBiomeLayer: sunflower plains), 1.16's algorithm. */
public enum RareBiomeSpotLayer implements C1Transformer {
    INSTANCE;

    @Override
    public int apply(Context context, int value) {
        return context.nextRandom(57) == 0 && value == 1 ? 129 : value;
    }
}
