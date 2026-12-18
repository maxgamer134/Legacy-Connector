package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.AreaTransformer1;

/** 1.16's {@code ZoomLayer} (normal and fuzzy), 1.16's algorithm. */
public enum ZoomLayer implements AreaTransformer1 {
    NORMAL,
    FUZZY {
        @Override
        protected int modeOrRandom(BigContext<?> context, int a, int b, int c, int d) {
            return context.random(a, b, c, d);
        }
    };

    @Override
    public int getParentX(int x) {
        return x >> 1;
    }

    @Override
    public int getParentY(int z) {
        return z >> 1;
    }

    @Override
    public int applyPixel(BigContext<?> context, Area area, int x, int z) {
        int i = area.get(this.getParentX(x), this.getParentY(z));
        context.initRandom(x >> 1 << 1, z >> 1 << 1);
        int j = x & 1;
        int k = z & 1;
        if (j == 0 && k == 0) return i;
        int l = area.get(this.getParentX(x), this.getParentY(z + 1));
        int m = context.random(i, l);
        if (j == 0 && k == 1) return m;
        int n = area.get(this.getParentX(x + 1), this.getParentY(z));
        int o = context.random(i, n);
        if (j == 1 && k == 0) return o;
        int p = area.get(this.getParentX(x + 1), this.getParentY(z + 1));
        return this.modeOrRandom(context, i, n, l, p);
    }

    protected int modeOrRandom(BigContext<?> context, int a, int b, int c, int d) {
        if (b == c && c == d) return b;
        if (a == b && a == c) return a;
        if (a == b && a == d) return a;
        if (a == c && a == d) return a;
        if (a == b && c != d) return a;
        if (a == c && b != d) return a;
        if (a == d && b != c) return a;
        if (b == c && a != d) return b;
        if (b == d && a != c) return b;
        return c == d && a != b ? c : context.random(a, b, c, d);
    }
}
