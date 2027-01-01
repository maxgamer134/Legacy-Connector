package org.kylebeep.legacyconnector.loader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One tolerant reader for the parts of a {@code mods.toml} / {@code neoforge.mods.toml} the loader needs (mod ids, dependencies). The files are hand written
 * and templates ship with comments everywhere: {@code [[mods]] #mandatory}, {@code modId = "x" # comment}, {@code modId='x'}, keys with any spacing, values in
 * multi-line strings and multi-line arrays, commented-out keys. A line-based reader per call site broke on each of these in turn (a native mod with
 * {@code [[mods]] #mandatory} was invisible, #519); everything that needs ids goes through here.
 */
public final class ModsToml {
    private ModsToml() {}

    /** A table: {@code name} without brackets ({@code mods}, {@code dependencies.citadel}), the scalar string/boolean values of its keys (unquoted). */
    public record Table(String name, boolean array, Map<String, String> values) {}

    /**
     * All tables; keys before the first header are in a table named "". The file is read by night-config (the TOML library FML itself reads mods.toml with, on the
     * game's class path); when it rejects the file or is not visible to the loader, the tolerant line reader below answers, as before.
     */
    public static List<Table> parse(String toml) {
        List<Table> viaLibrary;
        try {
            viaLibrary = NightConfigReader.parse(toml);
        } catch (LinkageError e) {
            viaLibrary = null; // the reader class itself does not link without night-config (offline tools: gap survey, link check)
        }
        return viaLibrary != null ? viaLibrary : parseTolerant(toml);
    }

    /** The line-based reader for the hand-written files a strict parser rejects (a stray {@code [[mods]] #mandatory}-style header, unquoted values...). */
    public static List<Table> parseTolerant(String toml) {
        String text = toml.replaceAll("(?s)'''.*?'''|\"\"\".*?\"\"\"", "\"\"");
        List<Table> out = new ArrayList<>();
        Table cur = new Table("", false, new LinkedHashMap<>());
        out.add(cur);
        int depth = 0; // inside a multi-line array
        for (String raw : text.split("\\R")) {
            String line = stripComment(raw).strip();
            if (line.isEmpty()) continue;
            if (depth > 0) {
                depth += bracketDelta(line);
                continue;
            }
            if (line.startsWith("[")) {
                boolean array = line.startsWith("[[");
                int end = line.indexOf(array ? "]]" : "]");
                if (end < 0) continue;
                String name = line.substring(array ? 2 : 1, end).replace(" ", "").replace("\t", "");
                cur = new Table(name, array, new LinkedHashMap<>());
                out.add(cur);
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).strip();
            if (key.length() >= 2 && (key.startsWith("\"") && key.endsWith("\"") || key.startsWith("'") && key.endsWith("'"))) key = key.substring(1, key.length() - 1);
            String value = line.substring(eq + 1).strip();
            if (value.startsWith("[")) {
                depth = bracketDelta(value);
                continue;
            }
            if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"") || value.startsWith("'") && value.endsWith("'"))) value = value.substring(1, value.length() - 1);
            cur.values().putIfAbsent(key, value);
        }
        return out;
    }

    /** Ids of the {@code [[mods]]} tables, in order (case kept). */
    public static List<String> modIds(String toml) {
        List<String> out = new ArrayList<>();
        for (Table t : parse(toml)) if (t.name().equals("mods") && t.values().containsKey("modId")) out.add(t.values().get("modId"));
        return out;
    }

    /** Ids named by the dependency tables ({@code [[dependencies.x]]}), in order, repeats kept. */
    public static List<String> dependencyIds(String toml) {
        List<String> out = new ArrayList<>();
        for (Table t : parse(toml)) if (t.name().startsWith("dependencies") && t.values().containsKey("modId")) out.add(t.values().get("modId"));
        return out;
    }

    /** Dependency id (lower case) to mandatory: Forge {@code mandatory = true}, NeoForge {@code type = "required"}. */
    public static Map<String, Boolean> dependencies(String toml) {
        return dependencies(toml, null);
    }

    /** As {@link #dependencies(String)}, one that is mandatory on the other side alone ({@code side = "CLIENT"} on a server) counted as optional; null: either side. */
    public static Map<String, Boolean> dependencies(String toml, Boolean client) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Table t : parse(toml)) {
            if (!t.name().startsWith("dependencies") || !t.values().containsKey("modId")) continue;
            boolean mandatory = "true".equalsIgnoreCase(t.values().get("mandatory")) || "required".equalsIgnoreCase(t.values().get("type"));
            if (client != null && (client ? "SERVER" : "CLIENT").equalsIgnoreCase(t.values().get("side"))) mandatory = false;
            out.merge(t.values().get("modId").toLowerCase(Locale.ROOT), mandatory, (a, b) -> a || b);
        }
        return out;
    }

    /** Every {@code modId} the file mentions: declared mods and dependencies. */
    public static List<String> allModIds(String toml) {
        List<String> out = new ArrayList<>();
        for (Table t : parse(toml)) if (t.values().containsKey("modId")) out.add(t.values().get("modId"));
        return out;
    }

    private static String stripComment(String line) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == '\\' && quote == '"') i++;
                else if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') quote = c;
            else if (c == '#') return line.substring(0, i);
        }
        return line;
    }

    private static int bracketDelta(String s) {
        int d = 0;
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) { if (c == quote) quote = 0; }
            else if (c == '"' || c == '\'') quote = c;
            else if (c == '[') d++;
            else if (c == ']') d--;
        }
        return d;
    }

    /** night-config, loaded on first use; null from {@link #parse} when it cannot be linked or the text does not parse. */
    private static final class NightConfigReader {
        static List<Table> parse(String toml) {
            try {
                com.electronwill.nightconfig.core.Config root = new com.electronwill.nightconfig.toml.TomlParser().parse(toml);
                List<Table> out = new ArrayList<>();
                walk("", root, false, out);
                return out;
            } catch (LinkageError | RuntimeException e) {
                return null; // library not visible from the loader's layer, or a file it will not read
            }
        }

        @SuppressWarnings("unchecked")
        private static void walk(String name, com.electronwill.nightconfig.core.UnmodifiableConfig config, boolean array, List<Table> out) {
            Table table = new Table(name, array, new LinkedHashMap<>());
            out.add(table);
            List<Map.Entry<String, Object>> children = new ArrayList<>();
            for (var entry : config.entrySet()) {
                Object v = entry.getValue();
                if (v instanceof com.electronwill.nightconfig.core.UnmodifiableConfig || v instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof com.electronwill.nightconfig.core.UnmodifiableConfig) {
                    children.add(Map.entry(entry.getKey(), v));
                } else if (v instanceof String || v instanceof Boolean || v instanceof Number) {
                    table.values().putIfAbsent(entry.getKey(), v.toString());
                }
            }
            for (var child : children) {
                String childName = name.isEmpty() ? child.getKey() : name + "." + child.getKey();
                if (child.getValue() instanceof com.electronwill.nightconfig.core.UnmodifiableConfig c) walk(childName, c, false, out);
                else for (Object o : (List<Object>) child.getValue()) if (o instanceof com.electronwill.nightconfig.core.UnmodifiableConfig c) walk(childName, c, true, out);
            }
        }
    }
}
