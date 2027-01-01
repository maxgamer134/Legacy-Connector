package org.kylebeep.legacyconnector.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which jar a class came from that is in another jar's module. Java gives a package to one module only, so when two jars have classes in one package the
 * loader puts all of them into one jar or into the shared library, with a list of whose they are ({@code SplitPackageResolver.MOVED_CLASSES}).
 */
public final class MovedClasses {
    static final String LIST = "META-INF/legacyconnector/moved-classes.txt";
    private static final Map<Module, Map<String, String>> LISTS = new ConcurrentHashMap<>();
    private static final ClassValue<String> JAR = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            Module module = type.getModule();
            return module.isNamed() && type.getClassLoader() != null ? LISTS.computeIfAbsent(module, MovedClasses::read).get(listed(type)) : null;
        }
    };

    private MovedClasses() {}

    /** The file name of the jar a class was moved out of; null for a class that is in its own jar. */
    public static String jarOf(Class<?> type) {
        return JAR.get(type);
    }

    /** The modules of a layer that hold classes of other jars: jars that were given some, and the shared library. */
    public static java.util.List<Module> modules(ModuleLayer layer) {
        if (layer == null) return java.util.List.of();
        return layer.modules().stream().filter(m -> !LISTS.computeIfAbsent(m, MovedClasses::read).isEmpty()).sorted(java.util.Comparator.comparing(Module::getName)).toList();
    }

    /** A class made while the game runs (a lambda) is where the class it belongs to is. */
    private static String listed(Class<?> type) {
        return (type.isHidden() ? type.getNestHost() : type).getName().replace('.', '/');
    }

    private static Map<String, String> read(Module module) {
        Map<String, String> out = new HashMap<>();
        try (var in = module.getResourceAsStream(LIST)) {
            if (in == null) return Map.of();
            var lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = lines.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("The list of moved classes of {} can't be read", module.getName(), e);
        }
        return out;
    }
}
