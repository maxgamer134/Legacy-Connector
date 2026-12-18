package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code AddIslandLayer} (grows land into ocean), 1.16's algorithm. */
public enum AddIslandLayer implements BishopTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int a, int b, int c, int d, int e) {
        if (!Layers.isShallowOcean(e) || Layers.isShallowOcean(d) && Layers.isShallowOcean(c) && Layers.isShallowOcean(a) && Layers.isShallowOcean(b)) {
            if (!Layers.isShallowOcean(e) && (Layers.isShallowOcean(d) || Layers.isShallowOcean(a) || Layers.isShallowOcean(c) || Layers.isShallowOcean(b))
                    && context.nextRandom(5) == 0) {
                if (Layers.isShallowOcean(d)) return e == 4 ? 4 : d;
                if (Layers.isShallowOcean(a)) return e == 4 ? 4 : a;
                if (Layers.isShallowOcean(c)) return e == 4 ? 4 : c;
                if (Layers.isShallowOcean(b)) return e == 4 ? 4 : b;
            }
            return e;
        }
        int i = 1;
        int j = 1;
        if (!Layers.isShallowOcean(d) && context.nextRandom(i++) == 0) j = d;
        if (!Layers.isShallowOcean(c) && context.nextRandom(i++) == 0) j = c;
        if (!Layers.isShallowOcean(a) && context.nextRandom(i++) == 0) j = a;
        if (!Layers.isShallowOcean(b) && context.nextRandom(i++) == 0) j = b;
        if (context.nextRandom(3) == 0) return j;
        return j == 4 ? 4 : e;
    }
}
