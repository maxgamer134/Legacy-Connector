package org.kylebeep.legacyconnector.core;

import java.util.function.IntUnaryOperator;

/** Wear by hits so large that asking the enchantments about every point takes minutes. */
public final class LargeHits {
    /** The points of a hit that enchantments are asked about one by one. */
    public static final int POINTS = 1 << 16;

    private LargeHits() {}

    /**
     * What enchantments leave of a hit. They roll for every point, billions of times for a hit meant to destroy anything ({@code Integer.MAX_VALUE}):
     * of a larger hit they roll for {@link #POINTS}, and the rest fares as those did.
     */
    public static int left(int amount, IntUnaryOperator enchantments) {
        if (amount <= POINTS) return enchantments.applyAsInt(amount);
        long left = enchantments.applyAsInt(POINTS);
        return (int) Math.min(Integer.MAX_VALUE, amount * left / POINTS);
    }
}
