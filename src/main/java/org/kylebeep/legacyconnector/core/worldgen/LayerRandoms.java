package org.kylebeep.legacyconnector.core.worldgen;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * Makes an old biome map answer the same biomes for an area however many areas were asked for before.
 *
 * <p>The layers of the old games draw from numbers seeded with the position. A mod's own layer may keep a {@code java.util.Random} instead and go on drawing
 * from it (ATG: the height a volcano starts at, one draw per block), so what stands at a place depends on how many questions came first. The old games asked
 * on one thread; here the 128 stronghold searches and the chunks ask on several, in another order in every start, and a stronghold moved with them.
 * While an area is worked out, the layers' plain randoms are others, seeded with the world's layers and the area. Each block still has a draw of its own.
 *
 * <p>A layer that seeds its random before it draws gets the numbers it always got. Randoms of a class of the mod's own are left alone: another object would
 * give other numbers for the same seed.
 */
public final class LayerRandoms {
    private final Class<?> layerType;
    private final ToLongFunction<Object> layerSeed;

    /**
     * @param layerType the old game's layer class
     * @param layerSeed what a layer was seeded with; the same in every start of a world
     */
    public LayerRandoms(Class<?> layerType, ToLongFunction<Object> layerSeed) {
        this.layerType = layerType;
        this.layerSeed = layerSeed;
    }

    /** Per class: the fields that hold layers or arrays of them. */
    private final ClassValue<List<Field>> layerFields = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                Field[] fields;
                try {
                    fields = c.getDeclaredFields();
                } catch (LinkageError e) {
                    continue; // names a class that is not there: its layers keep their randoms
                }
                for (Field f : fields) {
                    Class<?> t = f.getType().isArray() ? f.getType().getComponentType() : f.getType();
                    if (!layerType.isAssignableFrom(t) || Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
                        f.setAccessible(true);
                        out.add(f);
                    } catch (RuntimeException e) {
                        // not reachable: as before
                    }
                }
            }
            return out;
        }
    };

    /** The object and every layer it reaches, in the order of the fields. */
    private List<Object> reached(Object root) {
        List<Object> out = new ArrayList<>();
        Map<Object, Object> seen = new IdentityHashMap<>();
        add(root, out, seen);
        for (int i = 0; i < out.size(); i++) {
            Object from = out.get(i);
            for (Field f : layerFields.get(from.getClass())) {
                Object value = OwnRandoms.get(f, from);
                if (value != null && value.getClass().isArray()) {
                    for (int k = 0, n = Array.getLength(value); k < n; k++) add(Array.get(value, k), out, seen);
                } else {
                    add(value, out, seen);
                }
            }
        }
        return out;
    }

    private static void add(Object o, List<Object> out, Map<Object, Object> seen) {
        if (o != null && seen.put(o, o) == null) out.add(o);
    }

    /**
     * Works out the area {@code w * h} from (x, z) with the layers' randoms seeded for it.
     *
     * @param root the layer that is asked, or the biome manager holding the layers
     * @param lock held meanwhile, but only when there are randoms to exchange
     */
    public <T> T area(Object root, Object lock, int x, int z, int w, int h, Supplier<T> map) {
        return area(root, lock, lock, x, z, w, h, map);
    }

    /**
     * As above with two locks, taken in this order and again only when there are randoms to exchange: a map without them runs a mod's code, which may have
     * locks of its own, and must hold none of ours.
     */
    public <T> T area(Object root, Object lock, Object inner, int x, int z, int w, int h, Supplier<T> map) {
        List<Object> all = reached(root);
        if (all.stream().noneMatch(OwnRandoms::hasPlain)) return map.get();
        long seed = 0;
        for (Object o : all) if (layerType.isInstance(o)) seed = mix(seed + layerSeed.applyAsLong(o));
        seed = mix(mix(mix(mix(seed + x) + z) + w) + h);
        synchronized (lock) {
            synchronized (inner) {
                return OwnRandoms.runPlain(all, seed, map);
            }
        }
    }

    /** Neighbouring areas must not get seeds whose first draws resemble each other. */
    static long mix(long v) {
        v += 0x9E3779B97F4A7C15L;
        v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
        v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
        return v ^ v >>> 31;
    }
}
