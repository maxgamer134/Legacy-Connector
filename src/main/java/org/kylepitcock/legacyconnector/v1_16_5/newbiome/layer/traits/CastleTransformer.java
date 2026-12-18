package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;

/** 1.16's {@code CastleTransformer}: a pixel from its four orthogonal neighbours and itself. */
public interface CastleTransformer extends AreaTransformer1, DimensionOffset1Transformer {
    int apply(Context context, int north, int east, int south, int west, int center);

    @Override
    default int applyPixel(BigContext<?> context, Area area, int x, int z) {
        return this.apply(context, area.get(this.getParentX(x + 1), this.getParentY(z + 0)), area.get(this.getParentX(x + 2), this.getParentY(z + 1)),
                area.get(this.getParentX(x + 1), this.getParentY(z + 2)), area.get(this.getParentX(x + 0), this.getParentY(z + 1)),
                area.get(this.getParentX(x + 1), this.getParentY(z + 1)));
    }
}
