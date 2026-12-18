package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code SmoothLayer} (smooths single pixels), 1.16's algorithm. */
public enum SmoothLayer implements CastleTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int n, int e, int s, int w, int c) {
        boolean ew = e == w;
        boolean ns = n == s;
        if (ew == ns) {
            if (ew) return context.nextRandom(2) == 0 ? w : n;
            return c;
        }
        return ew ? w : n;
    }
}
