package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;

/** 1.16's {@code AreaTransformer1}: a layer with one parent. */
public interface AreaTransformer1 extends DimensionTransformer {
    default <R extends Area> AreaFactory<R> run(BigContext<R> context, AreaFactory<R> parent) {
        return () -> {
            R area = parent.make();
            return context.createResult((x, z) -> {
                context.initRandom(x, z);
                return this.applyPixel(context, area, x, z);
            }, area);
        };
    }

    int applyPixel(BigContext<?> context, Area area, int x, int z);
}
