package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;

/** 1.16's {@code AreaTransformer2}: a layer that merges two parents. */
public interface AreaTransformer2 extends DimensionTransformer {
    default <R extends Area> AreaFactory<R> run(BigContext<R> context, AreaFactory<R> first, AreaFactory<R> second) {
        return () -> {
            R a = first.make();
            R b = second.make();
            return context.createResult((x, z) -> {
                context.initRandom(x, z);
                return this.applyPixel(context, a, b, x, z);
            }, a, b);
        };
    }

    int applyPixel(Context context, Area first, Area second, int x, int z);
}
