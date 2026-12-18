package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;

/** 1.16's {@code C0Transformer}: a pixel from the parent's value alone. */
public interface C0Transformer extends AreaTransformer1, DimensionOffset0Transformer {
    int apply(Context context, int value);

    @Override
    default int applyPixel(BigContext<?> context, Area area, int x, int z) {
        return this.apply(context, area.get(this.getParentX(x), this.getParentY(z)));
    }
}
