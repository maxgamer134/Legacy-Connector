package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Random;
import net.minecraft.util.random.Weight;
import net.minecraft.util.random.WeightedEntry;

/**
 * Minecraft 1.16's {@code net.minecraft.util.WeighedRandom}: weighted picks from a list of {@link WeighedRandomItem}s, which carry their weight in a
 * field mods read. 1.17 moved this to {@code WeightedRandom} with {@code Optional} results and a {@code Weight} object, so forward stage A1 renames
 * both classes here ({@code forward/1.16.5/mc-classes.tsv}). The items are {@link WeightedEntry}s too, so the host's weighted lists take them.
 */
public final class WeighedRandom1165 {
    private WeighedRandom1165() {}

    /** 1.16's {@code WeighedRandom.WeighedRandomItem}. */
    public static class WeighedRandomItem implements WeightedEntry {
        public final int weight;

        public WeighedRandomItem(int weight) {
            this.weight = weight;
        }

        @Override
        public Weight getWeight() {
            return Weight.of(weight);
        }
    }

    public static int getTotalWeight(List<? extends WeighedRandomItem> items) {
        int total = 0;
        for (WeighedRandomItem item : items) total += item.weight;
        return total;
    }

    public static <T extends WeighedRandomItem> T getRandomItem(Random random, List<T> items, int totalWeight) {
        if (totalWeight <= 0) throw new IllegalArgumentException("total weight " + totalWeight);
        return getWeightedItem(items, random.nextInt(totalWeight));
    }

    public static <T extends WeighedRandomItem> T getWeightedItem(List<T> items, int weight) {
        for (T item : items) {
            weight -= item.weight;
            if (weight < 0) return item;
        }
        return null;
    }

    public static <T extends WeighedRandomItem> T getRandomItem(Random random, List<T> items) {
        return getRandomItem(random, items, getTotalWeight(items));
    }
}
