package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code OceanLayer} (ocean temperatures), 1.16's algorithm. */
public enum OceanLayer implements AreaTransformer0 {
    INSTANCE;

    @Override
    public int applyPixel(Context context, int x, int z) {
        double d = context.getBiomeNoise().noise(x / 8.0, z / 8.0, 0.0, 0.0, 0.0);
        if (d > 0.4) return 44;
        if (d > 0.2) return 45;
        if (d < -0.4) return 10;
        return d < -0.2 ? 46 : 0;
    }
}
