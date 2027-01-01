package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code Class.getDeclaredClasses()} of a Forge class of the shim in the order Forge's own class answered, from
 * {@code legacyconnector/v<version>/nested-order.txt} ({@code tools/gen_nested_order.py}). The shim declares fewer of them in another order, and a mod that wants
 * a private nested class takes it by its position ({@code ModelLoader.class.getDeclaredClasses()[8]}, the wrapper of plain models). A class of the table the
 * shim does not declare keeps its slot ({@link Absent}: nothing is an instance of it), so every later position still names the right class; classes the
 * shim has on top come last.
 */
final class LegacyNestedOrder {
    /** Stands for a nested class of Forge's that the layer does not have. */
    private static final class Absent {
        private Absent() {}
    }

    private static final String[][] SHIMS = {{"legacyconnector.v1_12_2.", "v1_12_2"}, {"legacyconnector.v1_7_10.", "v1_7_10"}};

    private static final Map<String, Map<String, String[]>> TABLES = new HashMap<>();

    private static final ClassValue<Class<?>[]> ORDERED = new ClassValue<>() {
        @Override
        protected Class<?>[] computeValue(Class<?> type) {
            Class<?>[] declared = type.getDeclaredClasses();
            for (String[] shim : SHIMS) {
                if (!type.getName().startsWith(shim[0])) continue;
                String[] order = table(shim[1]).get(type.getName().substring(shim[0].length()).replace('.', '/'));
                return order == null ? declared : reorder(declared, order);
            }
            return declared;
        }
    };

    private LegacyNestedOrder() {}

    static Class<?>[] declaredClasses(Class<?> type) {
        return type.getName().startsWith("legacyconnector.v1_") ? ORDERED.get(type).clone() : type.getDeclaredClasses();
    }

    static Class<?>[] reorder(Class<?>[] declared, String[] order) {
        Map<String, Class<?>> byName = new LinkedHashMap<>();
        for (Class<?> c : declared) byName.put(c.getSimpleName(), c);
        List<Class<?>> out = new ArrayList<>();
        for (String name : order) {
            Class<?> c = byName.remove(name);
            out.add(c == null ? Absent.class : c);
        }
        out.addAll(byName.values());
        return out.toArray(Class<?>[]::new);
    }

    private static synchronized Map<String, String[]> table(String version) {
        return TABLES.computeIfAbsent(version, v -> {
            Map<String, String[]> out = new HashMap<>();
            try (InputStream in = LegacyNestedOrder.class.getResourceAsStream("/legacyconnector/" + v + "/nested-order.txt")) {
                if (in == null) return out;
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String[] names = line.trim().split(" ");
                    if (names.length > 1) out.put(names[0], Arrays.copyOfRange(names, 1, names.length));
                }
            } catch (IOException e) {
                return out; // the JVM's order
            }
            return out;
        });
    }
}
