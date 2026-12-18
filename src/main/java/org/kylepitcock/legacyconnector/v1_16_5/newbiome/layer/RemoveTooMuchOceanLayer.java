package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RemoveTooMuchOceanLayer} (turns enclosed ocean to land), 1.16's algorithm. */
public enum RemoveTooMuchOceanLayer implements CastleTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int n, int e, int s, int w, int c) {
        return Layers.isShallowOcean(c) && Layers.isShallowOcean(n) && Layers.isShallowOcean(e) && Layers.isShallowOcean(w) && Layers.isShallowOcean(s)
                && context.nextRandom(2) == 0 ? 1 : c;
    }
}
