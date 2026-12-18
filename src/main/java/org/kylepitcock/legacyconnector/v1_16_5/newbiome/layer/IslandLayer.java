package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code IslandLayer} (first land and ocean), 1.16's algorithm. */
public enum IslandLayer implements AreaTransformer0, DimensionOffset0Transformer {
    INSTANCE;

    @Override
    public int applyPixel(Context context, int x, int z) {
        if (x == 0 && z == 0) return 1;
        return context.nextRandom(10) == 0 ? 1 : 0;
    }
}
