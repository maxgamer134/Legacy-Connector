package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;

/** 1.16's {@code AreaTransformer0}: a layer without a parent. */
public interface AreaTransformer0 {
    default <R extends Area> AreaFactory<R> run(BigContext<R> context) {
        return () -> context.createResult((x, z) -> {
            context.initRandom(x, z);
            return this.applyPixel(context, x, z);
        });
    }

    int applyPixel(Context context, int x, int z);
}
