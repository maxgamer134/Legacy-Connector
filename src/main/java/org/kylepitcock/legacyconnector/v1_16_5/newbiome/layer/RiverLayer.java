package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RiverLayer} (rivers on noise edges), 1.16's algorithm. */
public enum RiverLayer implements CastleTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int n, int e, int s, int w, int c) {
        int i = riverFilter(c);
        return i == riverFilter(w) && i == riverFilter(n) && i == riverFilter(e) && i == riverFilter(s) ? -1 : 7;
    }

    private static int riverFilter(int value) {
        return value >= 2 ? 2 + (value & 1) : value;
    }
}
