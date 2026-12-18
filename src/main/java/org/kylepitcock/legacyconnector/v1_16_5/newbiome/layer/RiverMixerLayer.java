package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code RiverMixerLayer} (rivers into biomes), 1.16's algorithm. */
public enum RiverMixerLayer implements AreaTransformer2, DimensionOffset0Transformer {
    INSTANCE;

    @Override
    public int applyPixel(Context context, Area biomes, Area rivers, int x, int z) {
        int i = biomes.get(this.getParentX(x), this.getParentY(z));
        int j = rivers.get(this.getParentX(x), this.getParentY(z));
        if (Layers.isOcean(i)) return i;
        if (j == 7) {
            if (i == 12) return 11;
            return i != 14 && i != 15 ? j & 255 : 15;
        }
        return i;
    }
}
