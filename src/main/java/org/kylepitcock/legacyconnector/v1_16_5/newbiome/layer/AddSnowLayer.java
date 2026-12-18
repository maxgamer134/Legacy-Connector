package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code AddSnowLayer} (climate zones), 1.16's algorithm. */
public enum AddSnowLayer implements C1Transformer {
    INSTANCE;

    @Override
    public int apply(Context context, int value) {
        if (Layers.isShallowOcean(value)) return value;
        int i = context.nextRandom(6);
        if (i == 0) return 4;
        return i == 1 ? 3 : 1;
    }
}
