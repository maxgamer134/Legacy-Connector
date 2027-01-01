package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Makes values of a type out of what the original offers by itself: constants, constructors, static methods, getters of what can be made already. A type
 * nothing offers without a world (a level, an entity, a server) has no input, and the members that need it are listed so.
 */
final class Inputs {
    private static final int[] INTS = {0, 1, 2, 3, 4, 5, 7, 8, 15, 16, 31, 64, 100, 255, -1, -5, 1000};
    private static final double[] DECIMALS = {0, 1, 0.5, 0.25, -1, 2, 3.75, 10, -0.5, 90, 180, 0.1};
    private static final String[] TEXTS = {"", "a", "stone", "minecraft:stone", "Hello World", "12", "{}", "test:some/path", "red", "minecraft:dirt", "x_1"};
    private static final int DEPTH = 4;
    /** A kind with so many known ones is registered (items, enchantments): one made here would be registered nowhere. */
    private static final int REGISTERED = 20;

    private interface Maker {
        Expr make(int depth);
    }

    private final Map<Class<?>, List<Maker>> makers = new HashMap<>();
    private final Map<Class<?>, List<Expr>> constants = new LinkedHashMap<>();
    private final Map<Class<?>, List<Method>> getters = new HashMap<>(), factories = new HashMap<>();
    private final Map<Class<?>, List<Class<?>>> below = new HashMap<>();
    private final Map<Class<?>, Integer> failed = new HashMap<>();
    private final java.util.function.Function<String, String> names;
    private final java.util.function.Predicate<Executable> allowed;
    Random random = new Random(1);

    Inputs(List<Class<?>> game, java.util.function.Function<String, String> names, java.util.function.Predicate<Executable> allowed) {
        this.names = names;
        this.allowed = allowed;
        for (Class<?> c : game) {
            if (!open(c)) continue;
            for (Class<?> up : above(c)) below.computeIfAbsent(up, k -> new ArrayList<>()).add(c);
            for (Method m : methods(c)) {
                if (!Modifier.isPublic(m.getModifiers()) || m.isSynthetic() || m.getReturnType().isPrimitive() || !allowed.test(m) || unseeded(m)) continue;
                boolean isStatic = Modifier.isStatic(m.getModifiers());
                if (!isStatic && m.getParameterCount() > 0 || m.getReturnType() == c && !isStatic) continue;
                (isStatic ? factories : getters).computeIfAbsent(m.getReturnType(), k -> new ArrayList<>()).add(m);
            }
        }
    }

    /** A new source of chance without a seed: each start draws something else. */
    static boolean unseeded(java.lang.reflect.Member m) {
        return m instanceof Executable e && e.getParameterCount() == 0
                && (m instanceof Method f ? Modifier.isStatic(f.getModifiers()) && f.getReturnType().getSimpleName().endsWith("Random")
                || Modifier.isStatic(f.getModifiers()) && f.getReturnType().getSimpleName().equals("RandomSource") : e.getDeclaringClass().getSimpleName().endsWith("Random"));
    }

    void constant(Field f, Expr e) {
        for (Class<?> up : above(f.getType())) constants.computeIfAbsent(up, k -> new ArrayList<>()).add(e);
    }

    static boolean open(Class<?> c) {
        for (; c != null; c = c.getDeclaringClass()) if (!Modifier.isPublic(c.getModifiers())) return false;
        return true;
    }

    static Method[] methods(Class<?> c) {
        try {
            Method[] m = c.getDeclaredMethods();
            Arrays.sort(m, java.util.Comparator.comparing(Method::toString));
            return m;
        } catch (LinkageError e) {
            return new Method[0];
        }
    }

    /** The class itself and everything above it, without Object. */
    static Set<Class<?>> above(Class<?> c) {
        Set<Class<?>> out = new LinkedHashSet<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) out.add(k);
        for (Class<?> k : List.copyOf(out)) faces(k, out);
        return out;
    }

    private static void faces(Class<?> c, Set<Class<?>> out) {
        for (Class<?> i : c.getInterfaces()) if (out.add(i)) faces(i, out);
    }

    List<Expr> all(Type[] types, int depth) {
        List<Expr> out = new ArrayList<>();
        for (Type t : types) {
            Expr e = make(t, depth);
            if (e == null) return null;
            out.add(e);
        }
        return out;
    }

    /** An input of this type, or null when none can be made. */
    Expr make(Type t, int depth) {
        if (depth > DEPTH) return null;
        Class<?> c = raw(t);
        if (c.isPrimitive() || c == String.class || c == CharSequence.class || Number.class.isAssignableFrom(c) && c.getName().startsWith("java.lang.") || c == Boolean.class || c == Character.class) return plain(c);
        if (c == Object.class || c == Comparable.class || c == java.io.Serializable.class) return random.nextBoolean() ? plain(String.class) : plain(Integer.class);
        if (c.isArray()) {
            Type part = t instanceof GenericArrayType g ? g.getGenericComponentType() : c.getComponentType();
            List<Expr> parts = some(part, depth);
            return parts == null ? null : Expr.array(c.getComponentType(), parts);
        }
        if (c.isEnum()) {
            Object[] all = c.getEnumConstants();
            if (all.length == 0 || !open(c)) return null;
            try {
                Field f = c.getField(((Enum<?>) all[random.nextInt(all.length)]).name());
                return Expr.field(f, f.getName());
            } catch (NoSuchFieldException e) {
                return null;
            }
        }
        if (c.getName().startsWith("java.")) return library(c, t, depth);
        if (c.getSimpleName().equals("NonNullList") && t instanceof ParameterizedType p) {
            // what it holds is known here and not to its own makers
            for (Method m : methods(c)) {
                if (!Modifier.isStatic(m.getModifiers()) || !Modifier.isPublic(m.getModifiers()) || m.getParameterCount() != 2 || m.getParameterTypes()[1] != Object[].class) continue;
                Expr empty = make(p.getActualTypeArguments()[0], depth + 1);
                List<Expr> held = some(p.getActualTypeArguments()[0], depth + 1);
                return empty == null || held == null ? null : Expr.call(m, names.apply(m.getName()), null, List.of(empty, Expr.array(Object.class, held)));
            }
        }
        int misses = failed.getOrDefault(c, 0);
        if (misses > 30) return null;
        List<Maker> all = makers.computeIfAbsent(c, this::makersOf);
        List<Expr> fixed = constants.getOrDefault(c, List.of());
        for (int i = 0; i < 6 && (!all.isEmpty() || !fixed.isEmpty()); i++) {
            Expr e = !fixed.isEmpty() && (all.isEmpty() || fixed.size() >= REGISTERED || random.nextBoolean()) ? fixed.get(random.nextInt(fixed.size())) : all.get(random.nextInt(all.size())).make(depth + 1);
            if (e != null && works(e)) return e;
        }
        if (depth == 0) failed.put(c, misses + 1);
        return null;
    }

    private static boolean works(Expr e) {
        try {
            return e.value().get() != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private List<Maker> makersOf(Class<?> c) {
        List<Maker> out = new ArrayList<>();
        addOwn(c, out);
        // a block's own first state: the numbers of states and items are others in each version
        if (isState(c)) for (Method m : getters.getOrDefault(c, List.of())) {
            if (m.getParameterCount() > 0 || !m.getDeclaringClass().getSimpleName().equals("Block")) continue;
            for (int i = 0; i < 6; i++) out.add(depth -> {
                Expr on = make(m.getDeclaringClass(), depth);
                return on == null ? null : call(m, on, depth);
            });
        }
        for (Method m : factories.getOrDefault(c, List.of())) out.add(depth -> call(m, null, depth));
        if (out.size() < 3) {
            for (Method m : getters.getOrDefault(c, List.of())) {
                if (m.getDeclaringClass().isAssignableFrom(c)) continue;
                out.add(depth -> {
                    Expr on = make(m.getDeclaringClass(), depth);
                    return on == null ? null : call(m, on, depth);
                });
                if (out.size() > 12) break;
            }
        }
        if (out.size() < 3) for (Class<?> sub : below.getOrDefault(c, List.of())) {
            if (sub != c) addOwn(sub, out);
            if (out.size() > 12) break;
        }
        return out;
    }

    private void addOwn(Class<?> c, List<Maker> out) {
        if (Modifier.isAbstract(c.getModifiers())) return;
        Constructor<?>[] all;
        try {
            all = c.getDeclaredConstructors();
        } catch (LinkageError e) {
            return;
        }
        Arrays.sort(all, java.util.Comparator.comparing(Constructor::toString));
        for (Constructor<?> k : all) {
            if (!Modifier.isPublic(k.getModifiers()) || k.isSynthetic() || !allowed.test(k) || unseeded(k)) continue;
            out.add(depth -> {
                List<Expr> args = all(types(k), depth);
                if (args != null) fit(k, args);
                return args == null ? null : Expr.make(k, args);
            });
        }
    }

    private static boolean isState(Class<?> c) {
        return c.getName().equals("net.minecraft.world.level.block.state.BlockState");
    }

    private final Map<Class<?>, Optional<Expr>> fitting = new HashMap<>();

    /** A block entity stands in a block of its own kind: today's game refuses any other. */
    private void fit(Constructor<?> k, List<Expr> args) {
        int at = Arrays.asList(k.getParameterTypes()).stream().map(Inputs::isState).toList().indexOf(true);
        if (at < 0 || above(k.getDeclaringClass()).stream().noneMatch(c -> c.getSimpleName().equals("BlockEntity"))) return;
        Optional<Expr> state = fitting.get(k.getDeclaringClass());
        if (state == null) {
            state = Optional.empty();
            Class<?> type = k.getParameterTypes()[at];
            List<Method> first = getters.getOrDefault(type, List.of()).stream().filter(m -> m.getParameterCount() == 0 && m.getDeclaringClass().getSimpleName().equals("Block")).toList();
            for (Method m : first) for (Expr block : constants.getOrDefault(m.getDeclaringClass(), List.of())) {
                if (state.isPresent()) break;
                Expr one = Expr.call(m, names.apply(m.getName()), block, List.of());
                args.set(at, one);
                if (fits(Expr.make(k, args), one)) state = Optional.of(one);
            }
            fitting.put(k.getDeclaringClass(), state);
        }
        if (state.isPresent()) args.set(at, state.get());
    }

    private static boolean fits(Expr made, Expr state) {
        try {
            Object entity = made.value().get(), in = state.value().get();
            for (Method m : entity.getClass().getMethods()) {
                if (m.getParameterCount() > 0 || !m.getReturnType().getSimpleName().equals("BlockEntityType")) continue;
                Object type = m.invoke(entity);
                for (Method is : m.getReturnType().getMethods()) {
                    if (is.getReturnType() == boolean.class && is.getParameterCount() == 1 && isState(is.getParameterTypes()[0])) return (boolean) is.invoke(type, in);
                }
            }
        } catch (Throwable t) {
            // not this block
        }
        return false;
    }

    private Expr call(Method m, Expr on, int depth) {
        List<Expr> args = all(types(m), depth);
        return args == null ? null : Expr.call(m, names.apply(m.getName()), on, args);
    }

    /** The generic types where the class file still has all of them. */
    static Type[] types(Executable e) {
        try {
            Type[] g = e.getGenericParameterTypes();
            return g.length == e.getParameterCount() ? g : e.getParameterTypes();
        } catch (RuntimeException | LinkageError x) {
            return e.getParameterTypes();
        }
    }

    private List<Expr> some(Type part, int depth) {
        List<Expr> out = new ArrayList<>();
        for (int n = random.nextInt(3); n >= 0; n--) {
            Expr e = make(part, depth + 1);
            if (e == null) return null;
            out.add(e);
        }
        return out;
    }

    private Expr plain(Class<?> c) {
        int i = INTS[random.nextInt(INTS.length)];
        double d = DECIMALS[random.nextInt(DECIMALS.length)];
        return switch (c.getSimpleName()) {
            case "boolean" -> Expr.plain(c, random.nextBoolean());
            case "char" -> Expr.plain(c, "aZ1 _:\u00a7".charAt(random.nextInt(7)));
            case "byte" -> Expr.plain(c, (byte) i);
            case "short" -> Expr.plain(c, (short) i);
            case "int" -> Expr.plain(c, i);
            case "long" -> Expr.plain(c, (long) i * (random.nextInt(4) == 0 ? 1000003L : 1));
            case "float" -> Expr.plain(c, (float) d);
            case "double" -> Expr.plain(c, d);
            case "String", "CharSequence" -> Expr.plain(String.class, TEXTS[random.nextInt(TEXTS.length)]);
            case "Boolean" -> boxed(boolean.class, c);
            case "Character" -> boxed(char.class, c);
            case "Byte" -> boxed(byte.class, c);
            case "Short" -> boxed(short.class, c);
            case "Long" -> boxed(long.class, c);
            case "Float" -> boxed(float.class, c);
            case "Double" -> boxed(double.class, c);
            default -> boxed(int.class, Integer.class);
        };
    }

    private Expr boxed(Class<?> primitive, Class<?> box) {
        try {
            return Expr.call(box.getMethod("valueOf", primitive), "valueOf", null, List.of(plain(primitive)));
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private Expr library(Class<?> c, Type t, int depth) {
        Type[] parts = t instanceof ParameterizedType p ? p.getActualTypeArguments() : new Type[0];
        Type first = parts.length > 0 ? parts[0] : String.class, last = parts.length > 0 ? parts[parts.length - 1] : String.class;
        try {
            if (c == java.util.UUID.class) return Expr.make(c.getConstructor(long.class, long.class), List.of(Expr.plain(long.class, 81985529216486895L), plain(long.class)));
            if (c == Random.class) return Expr.make(c.getConstructor(long.class), List.of(plain(long.class)));
            if (c == java.util.BitSet.class) return Expr.make(c.getConstructor(), List.of());
            if (c == java.util.Locale.class) return Expr.field(c.getField("ROOT"), "ROOT");
            if (c == Optional.class) {
                if (random.nextInt(3) == 0) return Expr.call(c.getMethod("empty"), "empty", null, List.of());
                Expr e = make(first, depth + 1);
                return e == null ? null : Expr.call(c.getMethod("of", Object.class), "of", null, List.of(e));
            }
            if (c == List.class || c == Collection.class || c == Iterable.class || c == ArrayList.class || c == Set.class || c == LinkedHashSet.class || c == java.util.stream.Stream.class) {
                List<Expr> all = some(first, depth);
                if (all == null) return null;
                if (c == java.util.stream.Stream.class) return Expr.gathered(c, c, "of", all);
                Class<?> made = Set.class.isAssignableFrom(c) ? LinkedHashSet.class : ArrayList.class;
                return Expr.make(made.getConstructor(Collection.class), List.of(Expr.gathered(List.class, Arrays.class, "asList", all)));
            }
            if (c == Map.class || c == HashMap.class) {
                Expr k = make(first, depth + 1), v = make(last, depth + 1);
                if (k == null || v == null) return null;
                return Expr.make(HashMap.class.getConstructor(Map.class), List.of(Expr.call(Map.class.getMethod("of", Object.class, Object.class), "of", null, List.of(k, v))));
            }
            if (original.calls.Fn.of(c.getName(), null) != null) {
                Expr answer = make(c.getName().matches(".*\\.(Supplier|Callable|Function|BiFunction|IntFunction)") ? last : String.class, depth + 1);
                return answer == null ? null : Expr.function(c, answer);
            }
        } catch (NoSuchMethodException | NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
        return null;
    }

    static Class<?> raw(Type t) {
        if (t instanceof Class<?> c) return c;
        if (t instanceof ParameterizedType p) return raw(p.getRawType());
        if (t instanceof GenericArrayType g) return raw(g.getGenericComponentType()).arrayType();
        if (t instanceof WildcardType w) return raw(w.getLowerBounds().length > 0 ? w.getLowerBounds()[0] : w.getUpperBounds()[0]);
        if (t instanceof java.lang.reflect.TypeVariable<?> v) return raw(v.getBounds()[0]);
        return Object.class;
    }
}
