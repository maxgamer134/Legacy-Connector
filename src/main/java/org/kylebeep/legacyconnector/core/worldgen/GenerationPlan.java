package org.kylebeep.legacyconnector.core.worldgen;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How the calls of one generator of an old mod may run, from what its translated jar says of its code ({@code META-INF/legacyconnector/generation-state.tsv},
 * written by the loader's {@code GenerationTable}): beside each other, each call with a copy of the fields the code fills before it reads them, or in the mod's
 * turn, as the old game made one chunk at a time. What the file does not say takes the turn.
 */
public final class GenerationPlan {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    static final String TABLE = "META-INF/legacyconnector/generation-state.tsv";
    private static final GenerationPlan TURN = new GenerationPlan("nothing is known of its code", List.of(), List.of());

    /** Why the calls take the mod's turn; null when they need not. */
    private volatile String turn;
    /** Set by the first call, which has the turn. */
    private final List<Place> once;
    private final List<Place> copies;
    /** The generators whose first call is through: a field that is set may still be filled. */
    private final java.util.Set<Object> setUp = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private GenerationPlan(String turn, List<Place> once, List<Place> copies) {
        this.turn = turn;
        this.once = once;
        this.copies = copies;
    }

    // ------------------------------------------------------------------ the table

    private static final Map<Module, Map<String, String[]>> TABLES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, GenerationPlan>> PLANS = new ConcurrentHashMap<>();

    /** The plan for calls of {@code method} on objects of the class. */
    static GenerationPlan of(Class<?> type, String method) {
        return PLANS.computeIfAbsent(type, k -> new ConcurrentHashMap<>()).computeIfAbsent(method, m -> {
            String[] row = TABLES.computeIfAbsent(type.getModule(), GenerationPlan::table).get(type.getName() + " " + method);
            GenerationPlan plan = row == null ? TURN : read(row, type);
            if (row != null) LOG.info("Old generator {}: {}", type.getName(), plan.turn == null ? "its calls run beside each other" : "one call at a time, " + plan.turn);
            return plan;
        });
    }

    private static Map<String, String[]> table(Module module) {
        Map<String, String[]> out = new ConcurrentHashMap<>();
        try (InputStream in = module.getResourceAsStream(TABLE)) {
            if (in == null) return out;
            BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = lines.readLine()) != null;) {
                String[] row = line.split("\t", -1);
                if (row.length >= 8) out.put(row[0].replace('/', '.') + " " + row[1], row);
            }
        } catch (IOException e) {
            LOG.warn("The generation code of {} is not known, its generators take turns: {}", module.getName(), e.toString());
        }
        return out;
    }

    static GenerationPlan read(String[] row, Class<?> type) {
        if (!row[2].equals("free")) return new GenerationPlan("shared: " + row[7], List.of(), List.of());
        if (!row[5].isEmpty()) return new GenerationPlan("static scratch: " + row[5], List.of(), List.of());
        try {
            List<Place> once = new ArrayList<>(), copies = new ArrayList<>();
            for (String at : row[3].split(";")) if (!at.isEmpty()) once.add(Place.of(at.substring(at.indexOf(' ') + 1), at.startsWith("static "), type.getClassLoader()));
            for (String at : row[4].split(";")) if (!at.isEmpty()) copies.add(Place.of(at, false, type.getClassLoader()));
            return new GenerationPlan(null, once, copies);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return new GenerationPlan("a field its code uses cannot be reached: " + e, List.of(), List.of());
        }
    }

    // ------------------------------------------------------------------ places

    /** A field, seen from the generator or from a class: through which fields, and what of the last one is meant. */
    record Place(List<Field> fields, String inner, boolean isStatic) {
        static Place of(String path, boolean isStatic, ClassLoader loader) throws ReflectiveOperationException {
            List<Field> fields = new ArrayList<>();
            String inner = "";
            for (String step : path.split(">")) {
                if (!inner.isEmpty()) throw new NoSuchFieldException(path);
                if (step.equals("[]") || step.equals("{}") || step.equals("#seed")) {
                    inner = step;
                    continue;
                }
                int dot = step.lastIndexOf('.');
                Field f = Class.forName(step.substring(0, dot).replace('/', '.'), false, loader).getDeclaredField(step.substring(dot + 1));
                if (Modifier.isStatic(f.getModifiers()) != (isStatic && fields.isEmpty())) throw new NoSuchFieldException(path);
                f.setAccessible(true);
                fields.add(f);
            }
            return new Place(fields, inner, isStatic);
        }

        /** Whether the first call has set it. */
        boolean set(Object generator) throws IllegalAccessException {
            Object at = generator;
            for (Field f : fields) {
                if (at == null && !Modifier.isStatic(f.getModifiers()) || at != null && !f.getDeclaringClass().isInstance(at) && !Modifier.isStatic(f.getModifiers())) return false;
                at = f.get(at);
            }
            return !(at == null || at.equals(Boolean.FALSE) || at instanceof Number n && n.doubleValue() == 0 || at instanceof Character c && c == 0);
        }
    }

    // ------------------------------------------------------------------ copies

    private static final sun.misc.Unsafe UNSAFE;

    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** What a call cannot have a copy of. */
    private static final class NoCopy extends RuntimeException {
        NoCopy(String why) {
            super(why, null, false, false);
        }
    }

    private static List<Field> state(Class<?> type) {
        return FIELDS.computeIfAbsent(type, t -> {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = t; c != null && c != Object.class; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) out.add(f);
            return out;
        });
    }

    private static final Map<Class<?>, List<Field>> FIELDS = new ConcurrentHashMap<>();

    /** The same object once more, with the same values in its fields. */
    @SuppressWarnings("removal")
    private static Object twin(Object o) {
        Class<?> type = o.getClass();
        if (type.isHidden() || type.isRecord() || type.getModule() == Object.class.getModule()) throw new NoCopy("no copy of " + type.getName() + " can be made");
        try {
            Object twin = UNSAFE.allocateInstance(type);
            for (Field f : state(type)) {
                long at = UNSAFE.objectFieldOffset(f);
                Class<?> t = f.getType();
                if (t == int.class) UNSAFE.putInt(twin, at, UNSAFE.getInt(o, at));
                else if (t == boolean.class) UNSAFE.putBoolean(twin, at, UNSAFE.getBoolean(o, at));
                else if (t == double.class) UNSAFE.putDouble(twin, at, UNSAFE.getDouble(o, at));
                else if (t == float.class) UNSAFE.putFloat(twin, at, UNSAFE.getFloat(o, at));
                else if (t == long.class) UNSAFE.putLong(twin, at, UNSAFE.getLong(o, at));
                else if (t == byte.class) UNSAFE.putByte(twin, at, UNSAFE.getByte(o, at));
                else if (t == short.class) UNSAFE.putShort(twin, at, UNSAFE.getShort(o, at));
                else if (t == char.class) UNSAFE.putChar(twin, at, UNSAFE.getChar(o, at));
                else UNSAFE.putObject(twin, at, UNSAFE.getObject(o, at));
            }
            return twin;
        } catch (InstantiationException e) {
            throw new NoCopy("no copy of " + type.getName() + " can be made");
        }
    }

    /** An array, a collection or a random of the same kind: the call fills, clears or seeds it before it reads it, so what is in the first one does not matter. */
    private static Object empty(Object o) {
        Class<?> type = o.getClass();
        if (type.isArray()) return Array.newInstance(type.getComponentType(), Array.getLength(o));
        if (type == java.util.Random.class) return new java.util.Random();
        if (type.getName().startsWith("java.util.") && (o instanceof Collection || o instanceof Map || o instanceof java.util.BitSet)
                && !(o instanceof java.util.SortedMap<?, ?> m && m.comparator() != null) && !(o instanceof java.util.SortedSet<?> s && s.comparator() != null)) {
            try {
                return type.getConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                // below
            }
        }
        throw new NoCopy("no copy of " + type.getName() + " can be made");
    }

    /** The generator as one call uses it: with fields of its own for what the call fills. */
    @SuppressWarnings({"unchecked", "removal"})
    private <G> G own(G generator) {
        if (copies.isEmpty()) return generator;
        Map<Object, Object> made = new IdentityHashMap<>();
        G root = (G) twin(generator);
        made.put(generator, root);
        List<Object> twins = new ArrayList<>(List.of(root));
        for (Place p : copies) {
            Object at = generator;
            for (int i = 0; i < p.fields().size() && at != null; i++) {
                Field f = p.fields().get(i);
                boolean last = i == p.fields().size() - 1;
                if (last && p.inner().isEmpty()) break; // the holder has a twin
                long offset = UNSAFE.objectFieldOffset(f);
                Object holder = made.get(at), next = UNSAFE.getObject(at, offset);
                if (next == null) break; // the call makes it
                Object mine = made.get(next);
                if (mine == null) {
                    mine = last ? empty(next) : twin(next);
                    made.put(next, mine);
                    if (!last) twins.add(mine);
                }
                UNSAFE.putObject(holder, offset, mine);
                at = next;
            }
        }
        // whatever else in the copies leads to an object that has a copy leads to the copy
        for (Object twin : twins) for (Field f : state(twin.getClass())) {
            if (f.getType().isPrimitive()) continue;
            long offset = UNSAFE.objectFieldOffset(f);
            Object mine = made.get(UNSAFE.getObject(twin, offset));
            if (mine != null) UNSAFE.putObject(twin, offset, mine);
        }
        return root;
    }

    // ------------------------------------------------------------------ calls

    private boolean ready(Object generator) {
        return once.isEmpty() || setUp.contains(generator);
    }

    /** Whether everything the first call sets is there; asked with the turn in hand. */
    private boolean set(Object generator) {
        try {
            for (Place p : once) if (!p.set(generator)) return false;
            return true;
        } catch (IllegalAccessException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Runs one call of a generator for chunk {@code cx, cz}: beside others where its code allows it, else in the mod's turn. {@code body} is handed the
     * object to call, which may be a copy.
     */
    public static <G> void run(ReentrantLock lock, G generator, String method, net.minecraft.server.level.ServerLevel level, int cx, int cz, Consumer<G> body) {
        GenerationPlan plan = lock == null || !LegacyConfig.parallelLegacyGeneration() ? TURN : of(generator.getClass(), method);
        plan.call(lock, generator, level, cx, cz, body);
    }

    <G> void call(ReentrantLock lock, G generator, net.minecraft.server.level.ServerLevel level, int cx, int cz, Consumer<G> body) {
        if (turn == null && !lock.isHeldByCurrentThread() && ready(generator)) {
            G mine = null;
            try {
                mine = own(generator);
            } catch (NoCopy e) {
                turn = e.getMessage();
                LOG.info("Old generator {}: one call at a time after all, {}", generator.getClass().getName(), turn);
            }
            if (mine != null) {
                G called = mine;
                LegacyModLocks.beside(lock, () -> body.accept(called));
                return;
            }
        }
        LegacyModLocks.generation(lock, level, cx, cz, () -> {
            body.accept(generator);
            if (turn == null && !once.isEmpty() && lock.getHoldCount() == 1 && set(generator)) setUp.add(generator);
        });
    }
}
