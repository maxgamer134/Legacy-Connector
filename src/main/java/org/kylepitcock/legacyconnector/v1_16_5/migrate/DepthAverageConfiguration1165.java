package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import org.kylepitcock.legacyconnector.v1_17_1.world.DecoratorConfiguration1171;

/** 1.16's {@code DepthAverageConfigation} (sic, Mojang's name): the baseline and spread of {@code DEPTH_AVERAGE} (lapis), placed as a triangle. */
public class DepthAverageConfiguration1165 implements DecoratorConfiguration1171 {
    public final int baseline;
    public final int spread;

    public DepthAverageConfiguration1165(int baseline, int spread) {
        this.baseline = baseline;
        this.spread = spread;
    }
}
