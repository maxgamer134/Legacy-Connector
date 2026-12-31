package org.kylebeep.legacyconnector.core.worldgen;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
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
 * How the calls of one generator of an old mod may run, from what is known of its code ({@link GenerationReader}): beside each other, each call with a copy of the fields the code fills before it reads them, or in the mod's
 * turn: no two calls of the same mod at once. What one generator leaves for the next one may still be of another chunk. What is not known, or not yet, takes
 * the turn.
 */
public final class GenerationPlan {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final GenerationPlan TURN = new GenerationPlan("nothing is known of its code", List.of(), List.of(), List.of());

    /** Why the calls take the mod's turn; null when they need not. */
    private volatile String turn;
    /** The other mods whose turns a call takes too: it shares a field with their code. */
    private List<ReentrantLock> others = List.of();
    /** Set by the first call, which has the turn. */
    private final List<Place> once;
    private final List<Place> copies;
    /** Randoms that run on from call to call, looked at in every call. */
    private final List<Place> randoms;
    /** The generators whose first call is through: a field that is set may still be filled. */
    private final java.util.Set<Object> setUp = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private GenerationPlan(String turn, List<Place> once, List<Place> copies, List<Place> randoms) {
        this.turn = turn;
        this.once = once;
        this.copies = copies;
        this.randoms = randoms;
    }

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(GenerationPlan::worldEnds);
    }

    /** The next world's first call sets up again what the mod may have emptied in between: it has the turn once more. */
    static void worldEnds() {
        for (Map<String, GenerationPlan> plans : PLANS.values()) for (GenerationPlan plan : plans.values()) plan.setUp.clear();
    }

    // ------------------------------------------------------------------ the table

    private static final Map<String, String[]> ROWS = new ConcurrentHashMap<>();
    /** How often a generator was asked for that nothing is known of. */
    private static final Map<String, java.util.concurrent.atomic.LongAdder> ASKED = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, GenerationPlan>> PLANS = new ConcurrentHashMap<>();

    static void know(String[] row) {
        if (row.length >= 8) ROWS.put(row[0].replace('/', '.') + " " + row[1], row);
    }

    static long asked(Collection<String> classes) {
        long out = 0;
        for (var e : ASKED.entrySet()) if (classes.contains(e.getKey())) out += e.getValue().sum();
        return out;
    }

    /** The plan for calls of {@code method} on objects of the class. */
    static GenerationPlan of(Class<?> type, String method) {
        Map<String, GenerationPlan> plans = PLANS.computeIfAbsent(type, k -> new ConcurrentHashMap<>());
        GenerationPlan known = plans.get(method);
        if (known != null) return known;
        String[] row = ROWS.get(type.getName() + " " + method);
        if (row == null) { // it may still come
            ASKED.computeIfAbsent(type.getName().replace('.', '/'), k -> new java.util.concurrent.atomic.LongAdder()).increment();
            return TURN;
        }
        return plans.computeIfAbsent(method, m -> {
            GenerationPlan plan = read(row, type);
            LOG.info("Old generator {}: {}", type.getName(), plan.turn == null ? "its calls run beside each other" : "one call at a time, " + plan.turn);
            return plan;
        });
    }

    static GenerationPlan read(String[] row, Class<?> type) {
        return read(row, type, type.getClassLoader());
    }

    /** @param loader of all old mods: it finds the other mods' classes by name */
    static GenerationPlan read(String[] row, Class<?> type, ClassLoader loader) {
        if (!row[2].equals("free")) {
            GenerationPlan plan = new GenerationPlan("shared: " + row[7], List.of(), List.of(), List.of());
            if (row.length > 8 && !row[8].isEmpty()) {
                List<ReentrantLock> others = new ArrayList<>();
                for (String name : row[8].split(";")) {
                    try {
                        others.add(LegacyModLocks.of(Class.forName(name.replace('/', '.'), false, loader)));
                    } catch (ClassNotFoundException | LinkageError e) {
                        LOG.warn("Old generator {} shares a field with the mod of {}, whose turn it cannot take: {}", type.getName(), name, e.toString());
                    }
                }
                plan.others = others;
            }
            return plan;
        }
        if (!row[5].isEmpty()) return new GenerationPlan("static scratch: " + row[5], List.of(), List.of(), List.of());
        try {
            List<Place> once = new ArrayList<>(), copies = new ArrayList<>();
            for (String at : row[3].split(";")) if (!at.isEmpty()) once.add(Place.of(at.substring(at.indexOf(' ') + 1), at.startsWith("static "), type.getClassLoader()));
            for (String at : row[4].split(";")) if (!at.isEmpty()) copies.add(Place.of(at, false, type.getClassLoader()));
            List<Place> randoms = new ArrayList<>();
            for (String at : row[6].split(";")) {
                if (at.isEmpty()) continue;
                if (at.startsWith("other ")) return new GenerationPlan("a random that runs on in an object that cannot be named: " + at.substring(6), List.of(), List.of(), List.of());
                randoms.add(Place.of(at.substring(at.indexOf(' ') + 1), at.startsWith("static "), type.getClassLoader()));
            }
            return new GenerationPlan(null, once, copies, randoms);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return new GenerationPlan("a field its code uses cannot be reached: " + e, List.of(), List.of(), List.of());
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

        /** What stands there, or null when nothing does yet. */
        Object value(Object generator) throws IllegalAccessException {
            Object at = generator;
            for (Field f : fields) {
                if (!Modifier.isStatic(f.getModifiers())) {
                    if (at == null) return null;
                    if (!f.getDeclaringClass().isInstance(at)) throw new IllegalArgumentException(at.getClass().getName() + " has no " + f.getName());
                }
                at = f.get(at);
            }
            return at;
        }

        /** Whether the first call has set it. */
        boolean set(Object generator) throws IllegalAccessException {
            Object at = value(generator);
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
        if (type.getName().endsWith(".MersenneTwister") || type.getName().startsWith("java.util.") && (o instanceof Collection || o instanceof Map || o instanceof java.util.BitSet)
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

    // ------------------------------------------------------------------ how many at once

    /** The threads in the calls of one class of generators. */
    private static final class Count {
        final java.util.Set<Thread> now = ConcurrentHashMap.newKeySet();
        final java.util.concurrent.atomic.AtomicInteger threads = new java.util.concurrent.atomic.AtomicInteger(), most = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.LongAdder calls = new java.util.concurrent.atomic.LongAdder();
    }

    private static final Map<Class<?>, Count> COUNTS = new ConcurrentHashMap<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            if (!COUNTS.isEmpty()) LOG.info("Old generators, calls and the most at the same time: {}", counts());
            COUNTS.clear();
        });
    }

    /** Runs a call and counts it; a call within a call of the same generator is no second one at work. */
    private static void counted(Object generator, Runnable call) {
        Count count = COUNTS.computeIfAbsent(generator.getClass(), k -> new Count());
        count.calls.increment();
        if (!count.now.add(Thread.currentThread())) {
            call.run();
            return;
        }
        try {
            count.most.accumulateAndGet(count.threads.incrementAndGet(), Math::max);
            call.run();
        } finally {
            count.threads.decrementAndGet();
            count.now.remove(Thread.currentThread());
        }
    }

    /** Per class of generators since the server started: its calls, and the most of them that ran at the same time. */
    static java.util.SortedMap<String, String> counts() {
        java.util.SortedMap<String, String> out = new java.util.TreeMap<>();
        COUNTS.forEach((type, count) -> out.put(type.getName(), count.calls.sum() + "/" + count.most.get()));
        return out;
    }

    // ------------------------------------------------------------------ calls

    /** Randoms that run on from call to call must be exactly java.util.Random, the only one made for several threads; a field of that type may hold a mod's own. */
    private void randoms(Object generator) {
        try {
            for (Place p : randoms) {
                Object random = p.value(generator);
                if (random != null && random.getClass() != java.util.Random.class) throw new NoCopy("its random is a " + random.getClass().getName());
            }
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new NoCopy("its random cannot be looked at: " + e);
        }
    }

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
        if (turn == null && !lock.isHeldByCurrentThread() && ready(generator) && PlacedCode.ready()) {
            boolean[] ran = new boolean[1];
            try {
                LegacyModLocks.beside(lock, () -> {
                    // Copied here and not before: the call may just have waited for the mod's own code, which changes the generator's settings or empties what the first
                    // call set up. The values are looked at first: a call that sets them up again takes the generator out before it begins, so what is copied half done is
                    // seen on the second look.
                    randoms(generator);
                    G mine = own(generator);
                    if (!once.isEmpty()) {
                        boolean there = set(mine);
                        java.lang.invoke.VarHandle.fullFence();
                        if (!there || !setUp.contains(generator)) return;
                    }
                    ran[0] = true;
                    counted(generator, () -> body.accept(mine));
                });
            } catch (NoCopy e) {
                turn = e.getMessage();
                LOG.info("Old generator {}: one call at a time after all, {}", generator.getClass().getName(), turn);
            }
            if (ran[0]) return;
            setUp.remove(generator);
            java.lang.invoke.VarHandle.fullFence();
        }
        if (!others.isEmpty() && lock != null) {
            List<ReentrantLock> all = new ArrayList<>(others);
            all.add(lock);
            LegacyModLocks.generation(all, level, cx, cz, () -> counted(generator, () -> body.accept(generator)));
            return;
        }
        LegacyModLocks.generation(lock, level, cx, cz, () -> {
            counted(generator, () -> body.accept(generator));
            if (turn == null && !once.isEmpty() && lock.getHoldCount() == 1 && set(generator)) setUp.add(generator);
        });
    }
}
