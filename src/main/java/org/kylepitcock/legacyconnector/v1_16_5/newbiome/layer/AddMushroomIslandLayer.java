package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code AddMushroomIslandLayer} (mushroom islands), 1.16's algorithm. */
public enum AddMushroomIslandLayer implements BishopTransformer {
    INSTANCE;

    @Override
    public int apply(Context context, int a, int b, int c, int d, int e) {
        return Layers.isShallowOcean(e) && Layers.isShallowOcean(d) && Layers.isShallowOcean(a) && Layers.isShallowOcean(c) && Layers.isShallowOcean(b)
                && context.nextRandom(100) == 0 ? 14 : e;
    }
}
