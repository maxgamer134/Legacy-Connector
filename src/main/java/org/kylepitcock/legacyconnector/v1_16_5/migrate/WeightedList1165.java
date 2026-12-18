package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.util.RandomSource;

/**
 * Minecraft 1.16's {@code WeightedList} (a list of weighted entries that brains shuffle and draw from). 1.17 cut it down to {@code ShufflingList},
 * without {@code getOne}; forward stage A1 renames the class here.
 */
public class WeightedList1165<U> {
    protected final List<WeightedEntry<U>> entries;
    private final Random random = new Random();

    public WeightedList1165() {
        this(Lists.newArrayList());
    }

    private WeightedList1165(List<WeightedEntry<U>> entries) {
        this.entries = Lists.newArrayList(entries);
    }

    public static <U> Codec<WeightedList1165<U>> codec(Codec<U> codec) {
        return WeightedEntry.codec(codec).listOf().xmap(WeightedList1165::new, l -> l.entries);
    }

    public WeightedList1165<U> add(U data, int weight) {
        entries.add(new WeightedEntry<>(data, weight));
        return this;
    }

    public WeightedList1165<U> shuffle() {
        return shuffle(random);
    }

    public WeightedList1165<U> shuffle(Random random) {
        entries.forEach(e -> e.setRandom(random.nextFloat()));
        entries.sort(Comparator.comparingDouble(WeightedEntry::getRandWeight));
        return this;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public Stream<U> stream() {
        return entries.stream().map(WeightedEntry::getData);
    }

    public U getOne(Random random) {
        return shuffle(random).stream().findFirst().orElseThrow(RuntimeException::new);
    }

    public U getOne(RandomSource random) {
        return getOne(new Random(random.nextLong()));
    }

    @Override
    public String toString() {
        return "WeightedList[" + entries + "]";
    }

    public static class WeightedEntry<T> {
        private final T data;
        private final int weight;
        private double randWeight;

        WeightedEntry(T data, int weight) {
            this.weight = weight;
            this.data = data;
        }

        private double getRandWeight() {
            return randWeight;
        }

        private void setRandom(float random) {
            this.randWeight = -Math.pow(random, 1.0F / weight);
        }

        public T getData() {
            return data;
        }

        public int getWeight() {
            return weight;
        }

        @Override
        public String toString() {
            return weight + ":" + data;
        }

        public static <E> Codec<WeightedEntry<E>> codec(Codec<E> codec) {
            return RecordCodecBuilder.create(i -> i.group(codec.fieldOf("data").forGetter(WeightedEntry::getData),
                    Codec.INT.fieldOf("weight").forGetter(WeightedEntry::getWeight)).apply(i, WeightedEntry::new));
        }
    }
}
