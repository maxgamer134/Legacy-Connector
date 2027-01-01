package org.kylebeep.legacyconnector.compat;

import net.minecraft.client.OptionInstance;

/** Where a distance slider of Sodium's or Embeddium's settings ends: where the game's own option does, when a mod widened that. */
public final class DistanceSliders {
    private DistanceSliders() {}

    public static int end(OptionInstance<Integer> option, int max) {
        return option.values() instanceof OptionInstance.IntRange range ? Math.max(max, range.maxInclusive()) : max;
    }
}
