package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code AddDeepOceanLayer} (deep oceans), 1.16's algorithm. */
public enum AddDeepOceanLayer implements CastleTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int n, int e, int s, int w, int c) {
        if (Layers.isShallowOcean(c)) {
            int i = 0;
            if (Layers.isShallowOcean(n)) ++i;
            if (Layers.isShallowOcean(e)) ++i;
            if (Layers.isShallowOcean(w)) ++i;
            if (Layers.isShallowOcean(s)) ++i;
            if (i > 3) {
                if (c == 44) return 47;
                if (c == 45) return 48;
                if (c == 0) return 24;
                if (c == 46) return 49;
                if (c == 10) return 50;
                return 24;
            }
        }
        return c;
    }
}
