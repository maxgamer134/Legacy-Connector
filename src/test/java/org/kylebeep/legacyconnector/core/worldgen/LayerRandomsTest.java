package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** An area of an old biome map does not depend on the questions asked before it ({@link LayerRandoms}). */
class LayerRandomsTest {
    abstract static class Layer {
        final long seed;

        Layer(long seed) {
            this.seed = seed;
        }

        abstract int[] ids(int x, int z, int w, int h);
    }

    /** Goes on drawing from its random, one number per block. */
    static final class Drawing extends Layer {
        final Random random;

        Drawing(long seed, Random random) {
            super(seed);
            this.random = random;
        }

        @Override
        int[] ids(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) out[i] = random.nextInt(1000);
            return out;
        }
    }

    /** Seeds its random for every block, as the old games' layers do. */
    static final class Seeding extends Layer {
        final Random random = new Random();

        Seeding(long seed) {
            super(seed);
        }

        @Override
        int[] ids(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) {
                random.setSeed(seed + (x + i % w) * 31L + (z + i / w) * 7919L);
                out[i] = random.nextInt(1000);
            }
            return out;
        }
    }

    /** Reaches its parents through an array. */
    static final class Sum extends Layer {
        final Layer[] parents;

        Sum(Layer... parents) {
            super(3);
            this.parents = parents;
        }

        @Override
        int[] ids(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            for (Layer p : parents) {
                if (p == null) continue;
                int[] ids = p.ids(x, z, w, h);
                for (int i = 0; i < out.length; i++) out[i] += ids[i];
            }
            return out;
        }
    }

    static final class Manager {
        final Layer top;

        Manager(Layer top) {
            this.top = top;
        }
    }

    private final LayerRandoms randoms = new LayerRandoms(Layer.class, l -> ((Layer) l).seed);

    private int[] ask(Manager m, int x, int z) {
        return randoms.area(m, m, x, z, 16, 16, () -> m.top.ids(x, z, 16, 16));
    }

    private static Manager world(long seed) {
        return new Manager(new Sum(new Seeding(seed), null, new Drawing(seed, new Random(seed))));
    }

    @Test void theOrderOfTheQuestionsDoesNotMatter() {
        Manager a = world(5), b = world(5);
        int[][] first = new int[20][], second = new int[20][];
        for (int i = 0; i < 20; i++) first[i] = ask(a, i * 16, -i * 32);
        for (int i = 19; i >= 0; i--) second[i] = ask(b, i * 16, -i * 32);
        for (int i = 0; i < 20; i++) assertArrayEquals(first[i], second[i]);
        assertArrayEquals(first[7], ask(a, 7 * 16, -7 * 32));
    }

    @Test void everyBlockAreaAndWorldHasItsOwnDraws() {
        Manager one = new Manager(new Drawing(5, new Random(5))), other = new Manager(new Drawing(6, new Random(6)));
        int[] here = ask(one, 0, 0);
        assertFalse(Arrays.stream(here).allMatch(i -> i == here[0]));
        assertFalse(Arrays.equals(here, ask(one, 16, 0)));
        assertFalse(Arrays.equals(here, ask(one, 0, 16)));
        assertFalse(Arrays.equals(ask(one, 16, 0), ask(one, 0, 16)));
        assertFalse(Arrays.equals(here, ask(other, 0, 0)));
    }

    @Test void aLayerThatSeedsItsRandomGetsTheNumbersItAlwaysGot() {
        Seeding plain = new Seeding(9);
        assertArrayEquals(plain.ids(48, -64, 16, 16), ask(new Manager(new Seeding(9)), 48, -64));
    }

    @Test void theLayersKeepTheirOwnRandom() {
        Random own = new Random(5);
        Drawing layer = new Drawing(5, own);
        Manager m = new Manager(layer);
        ask(m, 0, 0);
        assertSame(own, layer.random);
        assertEquals(new Random(5).nextInt(1000), own.nextInt(1000));
        assertThrows(IllegalStateException.class, () -> randoms.area(m, m, 0, 0, 1, 1, () -> {
            throw new IllegalStateException();
        }));
        assertSame(own, layer.random);
    }

    @Test void aRandomOfTheModsOwnClassStays() {
        Random own = new Random(5) {};
        Drawing layer = new Drawing(5, own);
        randoms.area(new Manager(new Sum(layer, new Drawing(1, new Random(1)))), this, 0, 0, 1, 1, () -> {
            assertSame(own, layer.random);
            return null;
        });
    }
}
