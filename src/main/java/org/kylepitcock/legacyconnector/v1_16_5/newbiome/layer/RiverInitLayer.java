package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RiverInitLayer} (river noise), 1.16's algorithm. */
public enum RiverInitLayer implements C0Transformer {
    INSTANCE;

    @Override
    public int apply(Context context, int value) {
        return Layers.isShallowOcean(value) ? value : context.nextRandom(299999) + 2;
    }
}
