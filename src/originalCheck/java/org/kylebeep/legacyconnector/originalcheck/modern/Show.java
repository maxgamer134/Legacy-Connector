package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Writes an answer as text that means the same on both sides. An object of the game is described by the getters of its class, which the generated jar
 * calls itself: on our side they are translated like a mod's own calls.
 */
final class Show {
    private static final int DEPTH = 2, LIST = 40;
    /** Marks what was compared by its kind alone. */
    static final String OPAQUE = "\u00a7some ";

    interface View {
        boolean is(Object o) throws Throwable;

        Object get(int getter, Object o) throws Throwable;
    }

    record Kind(String name, String[] getters, View view) {}

    private final List<Kind> kinds = new ArrayList<>();
    private final Map<Class<?>, Kind> known = new HashMap<>();
    private final Map<Object, String> constants = new IdentityHashMap<>();
    /** Getters this side has no answer for ("class.getter"), and those left out because the other side has none. */
    final Set<String> lacking = new java.util.TreeSet<>(), left = new HashSet<>();

    /** The most special classes first. */
    void kind(String name, String[] getters, View view) {
        kinds.add(new Kind(name, getters, view));
    }

    void constant(String name, Object value) {
        if (value != null) constants.putIfAbsent(value, name);
    }

    String text(Object v) {
        return text(v, 0);
    }

    static String why(Throwable t) {
        StackTraceElement[] at = t.getStackTrace();
        return t + java.util.Arrays.stream(at).filter(e -> !e.getClassName().startsWith("java.") && !e.getClassName().startsWith("jdk.")).limit(4)
                .map(e -> " < " + e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName()).collect(java.util.stream.Collectors.joining());
    }

    static String thrown(Throwable t) {
        String n = t.getClass().getName();
        return "throws " + (n.startsWith("java.") ? n : "a " + n.substring(n.lastIndexOf('.') + 1));
    }

    private String text(Object v, int depth) {
        if (v == null || v instanceof Boolean || v instanceof Integer || v instanceof Short || v instanceof Byte) return String.valueOf(v);
        // the version of the game stands in what it saves
        if (v instanceof String s && s.contains("DataVersion")) v = s.replaceAll("DataVersion:\\d+", "DataVersion:now");
        if (v instanceof String s) return '"' + s.replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r") + '"';
        if (v instanceof Float f) return f + "F";
        if (v instanceof Double || v instanceof java.math.BigDecimal || v instanceof java.math.BigInteger) return String.valueOf(v);
        if (v instanceof Long l) return l + "L";
        if (v instanceof Character c) return "'" + (c < 32 ? "#" + (int) c : c) + "'";
        String constant = constants.get(v);
        if (constant != null) return constant;
        if (v instanceof Enum<?> e) return e.name();
        if (v instanceof Class<?> c) return "class " + c.getSimpleName();
        if (v instanceof Throwable t) return thrown(t).substring(7) + " " + t.getMessage();
        if (v instanceof Optional<?> o) return o.isEmpty() ? "no value" : "value " + text(o.get(), depth);
        String name = v.getClass().getName();
        if (v.getClass().isArray()) {
            List<String> out = new ArrayList<>();
            int n = Array.getLength(v);
            for (int i = 0; i < n && i < 2048; i++) out.add(text(Array.get(v, i), depth + 1));
            return out + "#" + n;
        }
        if (name.startsWith("java.util.Random")) return "Random->" + ((java.util.Random) v).nextLong();
        if (name.endsWith("DataResult$Success") || name.endsWith("DataResult$Error") || name.endsWith(".DataResult")) return library(v, "result", depth);
        if (name.startsWith("com.mojang.datafixers.util.Pair")) return "(" + library(v, "getFirst", depth) + ", " + library(v, "getSecond", depth) + ")";
        Kind kind = kindOf(v);
        if (kind != null && depth > DEPTH) return OPAQUE + kind.name;
        if (kind != null && kind.getters.length > 0) return view(kind, v, depth);
        if (v instanceof Map<?, ?> m) {
            TreeMap<String, String> sorted = new TreeMap<>();
            for (var e : m.entrySet()) sorted.put(text(e.getKey(), depth + 1), text(e.getValue(), depth + 1));
            return sorted.toString();
        }
        if (v instanceof Map.Entry<?, ?> e) return text(e.getKey(), depth + 1) + "=" + text(e.getValue(), depth + 1);
        if (v instanceof java.util.stream.Stream<?> s) v = s.limit(LIST).iterator();
        if (v instanceof java.util.stream.IntStream s) v = s.limit(LIST).iterator();
        if ((v instanceof Iterable<?> || v instanceof java.util.Iterator<?>) && !name.startsWith("com.google.gson.")) {
            var it = v instanceof Iterable<?> i ? i.iterator() : (java.util.Iterator<?>) v;
            List<String> out = new ArrayList<>();
            while (out.size() < LIST && it.hasNext()) out.add(text(it.next(), depth + 1));
            if (v instanceof Set<?>) Collections.sort(out);
            return out + (v instanceof Collection<?> c ? "#" + c.size() : "");
        }
        if (kind != null) return OPAQUE + kind.name;
        if (name.contains("$$Lambda") || name.startsWith("original.calls.")) return OPAQUE + "function";
        try {
            if (v.getClass().getMethod("toString").getDeclaringClass() != Object.class) {
                String s = v.toString();
                if (!s.matches("(?s).*@[0-9a-f]{4,}.*") && !s.contains("$$Lambda")) return v.getClass().getSimpleName() + ":" + text(s, depth);
            }
        } catch (NoSuchMethodException | RuntimeException e) {
            // described by its kind
        }
        return OPAQUE + (name.startsWith("net.minecraft") || name.startsWith("net.neoforged") || name.startsWith("org.kylebeep") ? "object" : v.getClass().getSimpleName());
    }

    private String library(Object v, String getter, int depth) {
        try {
            var m = v.getClass().getMethod(getter);
            m.setAccessible(true);
            return text(m.invoke(v), depth);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return OPAQUE + v.getClass().getSimpleName();
        }
    }

    private Kind kindOf(Object v) {
        // one class for all kinds of texts today: what it is stands in the text
        if (v.getClass().getSimpleName().equals("MutableComponent")) return kindOf(v, v.getClass());
        return known.computeIfAbsent(v.getClass(), c -> kindOf(v, c));
    }

    private Kind kindOf(Object v, Class<?> c) {
        Kind first = null;
        for (Kind k : kinds) {
            try {
                if (!k.view.is(v)) continue;
                // two old classes that are one today: the one of its own name, or the one that says more
                if (k.name.equals(c.getSimpleName())) return k;
                if (first == null || c.getName().startsWith("net.minecraft.world.phys.") && k.getters.length > first.getters.length) first = k;
            } catch (Throwable e) {
                lacking.add(k.name + ".instanceof");
            }
        }
        return first;
    }

    private String view(Kind kind, Object v, int depth) {
        StringBuilder out = new StringBuilder(kind.name).append('{');
        for (int i = 0; i < kind.getters.length; i++) {
            String key = kind.name + "." + kind.getters[i];
            if (left.contains(key)) continue;
            String answer;
            try {
                answer = text(kind.view.get(i, v), depth + 1);
            } catch (Throwable e) {
                if (e instanceof LinkageError || e.getClass().getSimpleName().equals("SoftLinkException")) {
                    lacking.add(key);
                    continue;
                }
                answer = thrown(e);
            }
            out.append(out.charAt(out.length() - 1) == '{' ? "" : " ").append(kind.getters[i]).append('=').append(answer);
        }
        return out.append('}').toString();
    }
}
