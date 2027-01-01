package org.kylebeep.legacyconnector.core.worldgen;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Runs a legacy chunk generator's terrain code in the middle of its own population without moving the population's random numbers.
 *
 * <p>A legacy generator keeps one {@code Random} in a field: {@code generateChunk}/{@code provideChunk} seeds it for the terrain, {@code populate} seeds it for
 * the decoration and goes on drawing from it. When a populator reads a block far away, the layer may have to make that chunk's terrain first to answer
 * ({@code GenerationFarReads}); whether it has to depends on how far the other worker threads are. Without this class the terrain run seeded the random anew, and
 * everything the populator placed afterwards came out differently from one run to the next in the same world. The random fields hold other objects while the
 * terrain is made, and get their own back after it. What the populator took from the field before keeps its object.
 */
public final class OwnRandoms {
    private OwnRandoms() {}

    /** Per class: a class is asked again for every such chunk. */
    private static final ClassValue<List<Field>> FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() != Random.class || Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
                        f.setAccessible(true);
                        out.add(f);
                    } catch (RuntimeException e) {
                        // not reachable: this random is shared, as before
                    }
                }
            }
            return out;
        }
    };

    /** Runs {@code terrain} with other randoms, seeded with {@code seed}, in the generator's fields. The caller holds the generator's lock. */
    public static <T> T run(Object generator, long seed, Supplier<T> terrain) {
        return run(generator, () -> new Random(seed), terrain);
    }

    /** The same with randoms made by {@code randoms}, one per field. */
    static <T> T run(Object generator, Supplier<Random> randoms, Supplier<T> terrain) {
        List<Field> fields = FIELDS.get(generator.getClass());
        Object[] own = new Object[fields.size()];
        try {
            for (int i = 0; i < own.length; i++) {
                Object random = get(fields.get(i), generator);
                if (random == null || !set(fields.get(i), generator, randoms.get())) continue;
                own[i] = random;
            }
            return terrain.get();
        } finally {
            for (int i = 0; i < own.length; i++) {
                if (own[i] != null) set(fields.get(i), generator, own[i]);
            }
        }
    }

    /** Whether the object has a plain random in one of its fields. */
    static boolean hasPlain(Object owner) {
        for (Field f : FIELDS.get(owner.getClass())) {
            Object random = get(f, owner);
            if (random != null && random.getClass() == Random.class) return true;
        }
        return false;
    }

    /** Runs {@code map} with other randoms, each with a seed of its own drawn from {@code seed}, in the place of all plain ones of the owners. The caller holds their lock. */
    static <T> T runPlain(List<Object> owners, long seed, Supplier<T> map) {
        List<Runnable> back = new ArrayList<>();
        try {
            for (Object owner : owners) {
                for (Field f : FIELDS.get(owner.getClass())) {
                    Object random = get(f, owner);
                    if (random == null || random.getClass() != Random.class) continue;
                    seed = LayerRandoms.mix(seed);
                    if (set(f, owner, new Random(seed))) back.add(() -> set(f, owner, random));
                }
            }
            return map.get();
        } finally {
            back.forEach(Runnable::run);
        }
    }

    /** Whether the generator has randoms in its fields and all of them are plain ones (a subclass may give other numbers for a seed). */
    static boolean plain(Object generator) {
        boolean any = false;
        for (Field f : FIELDS.get(generator.getClass())) {
            Object random = get(f, generator);
            if (random == null) continue;
            if (random.getClass() != Random.class && random.getClass() != StepRandom.class) return false;
            any = true;
        }
        return any;
    }

    /** Seeds the generator's randoms where they are, but not {@code shared} (the world's, when a generator keeps that one). */
    static void seed(Object generator, long seed, Random shared) {
        for (Field f : FIELDS.get(generator.getClass())) {
            if (get(f, generator) instanceof Random random && random != shared && random.getClass() == Random.class) random.setSeed(seed);
        }
    }

    static Object get(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static boolean set(Field field, Object target, Object value) {
        try {
            field.set(target, value);
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }
}
