package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.*;

/** 1.16's {@code AddEdgeLayer} and its three climate edge layers, 1.16's algorithms. */
public class AddEdgeLayer {
    public enum CoolWarm implements CastleTransformer {
        INSTANCE;

        @Override
        public int apply(Context context, int n, int e, int s, int w, int c) {
            return c != 1 || n != 3 && e != 3 && w != 3 && s != 3 && n != 4 && e != 4 && w != 4 && s != 4 ? c : 2;
        }
    }

    public enum HeatIce implements CastleTransformer {
        INSTANCE;

        @Override
        public int apply(Context context, int n, int e, int s, int w, int c) {
            return c != 4 || n != 1 && e != 1 && w != 1 && s != 1 && n != 2 && e != 2 && w != 2 && s != 2 ? c : 3;
        }
    }

    public enum IntroduceSpecial implements C0Transformer {
        INSTANCE;

        @Override
        public int apply(Context context, int value) {
            if (!Layers.isShallowOcean(value) && context.nextRandom(13) == 0) value |= 1 + context.nextRandom(15) << 8 & 3840;
            return value;
        }
    }
}
