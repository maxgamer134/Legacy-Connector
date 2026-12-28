package org.kylebeep.legacyconnector.compat.kubejs;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * KubeJS 2001 (Minecraft 1.20.1) scripts of a pack, hosted by the layer: their Forge tag literals in the {@code c:} spelling the data went to.
 *
 * <p>The loader moves every {@code forge:} tag of a legacy jar's data to its NeoForge convention name ({@code forge:pollen} becomes {@code c:pollen},
 * {@code forge:ingots/iron} stays {@code c:ingots/iron}, a few paths are renamed). A pack script written for 1.20.1 that reads a recipe's JSON and compares
 * the tag with {@code "forge:pollen"} then never matches. The script's text is translated in memory as it is read (like a mod jar at load; the file on
 * disk is never written): a string literal that is exactly {@code "#forge:x"}, or exactly {@code "forge:x"} where {@code x} is not one of Forge's own
 * non-tag ids ({@code forge:nbt}, {@code forge:mod_loaded}, {@code forge:conditional}...), becomes the tag name the data converter gives it (the same
 * table, through {@code ConventionTags1201}). A literal is judged by its use as well as its text: the value of an object key that names a resource, not
 * a tag ({@code parent: "forge:item/default"} of a generated model, {@code loader:}, {@code type:}, {@code texture:}...), stays as written (the layer
 * answers Forge's model parents and loaders under their Forge names). A counted ingredient ({@code "4x #forge:x"}) keeps its count. A template literal
 * that is one tag built from parts ({@code `#forge:ores/${metal}`}, as 1.20.1 packs' ore and unification scripts write them) gets its fixed category
 * in the {@code c:} spelling; where the table renames whole paths under that category ({@code forge:ingots/brick} is {@code c:bricks/normal}), the
 * template asks those few at run time, so every value reads as the data converter would read it. A literal that only begins a tag
 * ({@code "#forge:ingots/" + metal}) or names a Forge id is left alone and logged. Every rewrite is logged once with its file and line. Off with {@code compat.kubejs.legacyScriptTags = false}.
 *
 * <p>{@link #translate} is the hook: call it with a script's location and its source lines once they are read.
 */
public final class LegacyScriptTags {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/KubeJS scripts");

    /** Forge 1.20.1's own ids under {@code forge:} that are not tags (types, conditions, loaders, ingredients, fluids, attributes): never rewritten. */
    static final Set<String> FORGE_IDS = Set.of(
            "conditional", "mod_loaded", "item_exists", "tag_empty", "not", "and", "or", "true", "false",
            "nbt", "partial_nbt", "compound", "difference", "intersection", "empty",
            "bucket", "milk", "flowing_milk", "fluid_container",
            "obj", "composite", "multi-layer", "item-layers", "separate-transforms", "elements",
            "can_tool_perform_action", "loot_table_id",
            "add_features", "remove_features", "add_spawns", "remove_spawns", "add_spawn_costs", "remove_spawn_costs", "add_carvers", "remove_carvers", "none",
            "step_height_addition", "entity_gravity", "swim_speed", "block_reach", "entity_reach", "reach_distance", "attack_range", "nametag_distance");

    private static final Pattern TAG_PATH = Pattern.compile("[a-z0-9_.\\-]+(/[a-z0-9_.\\-]+)*");
    private static final Pattern COUNTED = Pattern.compile("(\\d+x\\s+)(#forge:.*)");
    /** A template literal that is one tag built from fixed parts and {@code ${...}} expressions (no braces or backquotes inside an expression). */
    private static final Pattern TEMPLATE_TAG = Pattern.compile("(#?)forge:((?:[a-z0-9_.\\-/]|\\$\\{[^{}`]+\\})+)");
    private static final Pattern TEMPLATE_PART = Pattern.compile("\\$\\{([^{}`]+)\\}");
    private static final Pattern STATIC_PREFIX = Pattern.compile("[a-z0-9_.\\-]+/[a-z0-9_.\\-/]*");
    private static final String PROBE = "lcprobe";
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    /** Object keys whose value is a resource id, never a tag: model JSON written by a script ({@code parent}, {@code loader}, textures), a type. */
    static final Set<String> RESOURCE_KEYS = Set.of("parent", "loader", "type", "render_type", "model", "texture", "particle", "base", "id");
    private static final Pattern KEY_BEFORE = Pattern.compile("(?:^|[{,(\\s])[\"']?([A-Za-z_][\\w-]*)[\"']?\\s*:\\s*$");
    private static final Pattern LAYER_KEY = Pattern.compile("layer\\d+");

    private LegacyScriptTags() {
    }

    /** Whether the translation is on (the config key; default on). */
    public static boolean enabled() {
        return LegacyConfig.compat("kubejs.legacyScriptTags", true);
    }

    /** Translates a 1.20.1 script's source lines in place; {@code location} names the script in the log. Returns the literals rewritten. */
    public static int translate(String location, String[] lines) {
        if (lines == null || !enabled()) return 0;
        // the scripts' literals now name the converted (c:) tags: KubeJS's recipe hook sees the recipes' tags under those names too, or a script
        // that compares a recipe's tag with its literal ("forge:pollen", read as "c:pollen") never matches the legacy view's "forge:pollen"
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecipeJson1201.modernTagsFor(KUBEJS_CLASSES);
        return translate(location, lines, LegacyScriptTags::mapTag, org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201::wholePathsUnder);
    }

    /**
     * KubeJS 1802 (Minecraft 1.18.2) keeps no source lines on its {@code ScriptFileInfo}: {@code ScriptFile.load} reads the whole script into one string and
     * evaluates it. That string, translated as {@link #translate(String, String[])} translates lines; the same string when nothing was rewritten.
     */
    public static String translateSource(String location, String source) {
        return translateSource(source, lines -> translate(location, lines));
    }

    static String translateSource(String source, java.util.function.ToIntFunction<String[]> translateLines) {
        if (source == null) return null;
        String[] lines = source.split("\n", -1);
        return translateLines.applyAsInt(lines) == 0 ? source : String.join("\n", lines);
    }

    private static final ClassValue<java.lang.reflect.Field> LINES = new ClassValue<>() {
        @Override
        protected java.lang.reflect.Field computeValue(Class<?> type) {
            try {
                java.lang.reflect.Field f = type.getField("lines");
                return f.getType() == String[].class ? f : null;
            } catch (NoSuchFieldException e) {
                return null;
            }
        }
    };

    /** Whether a {@code ScriptFileInfo} class keeps the script's source lines (KubeJS 1902 and 2001), so its preload hook translates them. */
    public static boolean keepsLines(Class<?> scriptFileInfo) {
        return LINES.get(scriptFileInfo) != null;
    }

    /** The source lines of a {@code ScriptFileInfo} (KubeJS 1902 and 2001), or null (1802 has none). */
    public static String[] linesOf(Object scriptFileInfo) {
        java.lang.reflect.Field f = LINES.get(scriptFileInfo.getClass());
        try {
            return f == null ? null : (String[]) f.get(scriptFileInfo);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** The internal-name prefix of KubeJS's classes (its recipe hook is a mixin among them). */
    static final String KUBEJS_CLASSES = "dev/latvian/mods/kubejs/";

    private static String mapTag(String forgeId) {
        net.minecraft.resources.Identifier r = net.minecraft.resources.Identifier.tryParse(forgeId);
        if (r == null) return null;
        return org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201.map(r).toString();
    }

    static int translate(String location, String[] lines, UnaryOperator<String> map) {
        return translate(location, lines, map, prefix -> java.util.Map.of());
    }

    /**
     * The scanner: string literals outside comments, across lines (block comments and multi-line template literals carry over). {@code map} gives a
     * {@code forge:} tag's {@code c:} name; {@code wholePaths} the paths under a fixed prefix that the table renames as a whole (forge path to c path).
     */
    static int translate(String location, String[] lines, UnaryOperator<String> map, java.util.function.Function<String, java.util.Map<String, String>> wholePaths) {
        int rewritten = 0;
        boolean inBlockComment = false;
        char openTemplate = 0;
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            if (line == null || (line.indexOf("forge:") < 0 && line.indexOf("/*") < 0 && line.indexOf('`') < 0 && !inBlockComment && openTemplate == 0)) continue;
            StringBuilder out = null;
            int i = 0;
            int copied = 0;
            int n = line.length();
            while (i < n) {
                char ch = line.charAt(i);
                if (inBlockComment) {
                    int end = line.indexOf("*/", i);
                    if (end < 0) {
                        i = n;
                        break;
                    }
                    inBlockComment = false;
                    i = end + 2;
                    continue;
                }
                if (openTemplate != 0) {
                    // the rest of a template literal begun on an earlier line: skipped, never rewritten
                    int end = closing(line, i, openTemplate);
                    if (end < 0) {
                        i = n;
                        break;
                    }
                    openTemplate = 0;
                    i = end + 1;
                    continue;
                }
                if (ch == '/' && i + 1 < n && line.charAt(i + 1) == '/') break;
                if (ch == '/' && i + 1 < n && line.charAt(i + 1) == '*') {
                    inBlockComment = true;
                    i += 2;
                    continue;
                }
                if (ch == '"' || ch == '\'' || ch == '`') {
                    int end = closing(line, i + 1, ch);
                    if (end < 0) {
                        if (ch == '`') openTemplate = '`';
                        break;
                    }
                    String body = line.substring(i + 1, end);
                    String replacement = resourceKey(line.substring(0, i)) != null ? keptAsResource(location, li + 1, body, line.substring(0, i))
                            : literal(location, li + 1, body, ch == '`', map, wholePaths);
                    if (replacement != null) {
                        if (out == null) out = new StringBuilder(n + 8);
                        out.append(line, copied, i + 1).append(replacement);
                        copied = end;
                        rewritten++;
                    }
                    i = end + 1;
                    continue;
                }
                i++;
            }
            if (out != null) {
                out.append(line, copied, n);
                lines[li] = out.toString();
            }
        }
        return rewritten;
    }

    /** The object key a literal is the value of, when it names a resource ({@link #RESOURCE_KEYS}, a texture layer), else null. */
    static String resourceKey(String before) {
        java.util.regex.Matcher m = KEY_BEFORE.matcher(before);
        if (!m.find()) return null;
        String key = m.group(1);
        return RESOURCE_KEYS.contains(key) || LAYER_KEY.matcher(key).matches() ? key : null;
    }

    /** A literal used as a resource id: kept (null), logged once when it names {@code forge:}. */
    private static String keptAsResource(String location, int line, String body, String before) {
        if (body.contains("forge:")) log(location, line, "left alone (a resource id, the value of '" + resourceKey(before) + "'): '" + body + "'");
        return null;
    }

    /** The index of the quote closing a literal begun before {@code from}, or -1 (escapes skipped). */
    private static int closing(String line, int from, char quote) {
        for (int i = from; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
                continue;
            }
            if (c == quote) return i;
        }
        return -1;
    }

    /** The new text of a literal's body, or null to keep it. */
    private static String literal(String location, int line, String body, boolean template, UnaryOperator<String> map,
            java.util.function.Function<String, java.util.Map<String, String>> wholePaths) {
        int at = body.indexOf("forge:");
        if (at < 0) return null;
        // a template literal without an expression is a plain string
        if (template && body.indexOf("${") < 0) template = false;
        if (template) return templateTag(location, line, body, map, wholePaths);
        // KubeJS's counted ingredient string ("4x #forge:dusts/lead"): the count stays, the tag after it is read as a whole tag literal
        java.util.regex.Matcher counted = COUNTED.matcher(body);
        if (!template && counted.matches()) {
            String tag = literal(location, line, counted.group(2), false, map, wholePaths);
            return tag == null ? null : counted.group(1) + tag;
        }
        boolean hash = body.startsWith("#forge:");
        if (template || !(hash || body.startsWith("forge:"))) {
            log(location, line, "left alone (not a whole tag literal): '" + body + "'");
            return null;
        }
        String path = body.substring(hash ? 7 : 6);
        if (!TAG_PATH.matcher(path).matches()) {
            log(location, line, "left alone (not a whole tag name): '" + body + "'");
            return null;
        }
        if (!hash && FORGE_IDS.contains(path)) {
            log(location, line, "left alone (a Forge id, not a tag): '" + body + "'");
            return null;
        }
        String mapped = map.apply("forge:" + path);
        if (mapped == null || mapped.equals("forge:" + path)) return null;
        String result = (hash ? "#" : "") + mapped;
        log(location, line, "'" + body + "' -> '" + result + "'");
        return result;
    }

    /**
     * A template literal that is one tag ({@code `#forge:ores/${m}`}, {@code `forge:storage_blocks/raw_${m}`}): the fixed part up to the first
     * expression names the category, which must be whole (it has a {@code /}); it is mapped as the table maps any path under it. The paths under it
     * that the table renames as a whole are asked at run time by a small function around the rest, so a value naming one of them gets its own name.
     */
    private static String templateTag(String location, int line, String body, UnaryOperator<String> map,
            java.util.function.Function<String, java.util.Map<String, String>> wholePaths) {
        java.util.regex.Matcher m = TEMPLATE_TAG.matcher(body);
        if (!m.matches()) {
            log(location, line, "left alone (a template literal, not one tag): '" + body + "'");
            return null;
        }
        String hash = m.group(1);
        String path = m.group(2);
        int expr = path.indexOf("${");
        String prefix = path.substring(0, expr);
        if (!STATIC_PREFIX.matcher(prefix).matches()) {
            log(location, line, "left alone (a template literal whose category is not fixed): '" + body + "'");
            return null;
        }
        String probe = map.apply("forge:" + prefix + PROBE);
        if (probe == null || !probe.startsWith("c:") || !probe.endsWith(PROBE)) {
            log(location, line, "left alone (no c: name for the category): '" + body + "'");
            return null;
        }
        String mappedPrefix = probe.substring(2, probe.length() - PROBE.length());
        String rest = path.substring(expr);
        java.util.Map<String, String> renamed = wholePaths.apply(prefix);
        String result;
        if (renamed == null || renamed.isEmpty()) {
            result = hash + "c:" + mappedPrefix + rest;
        } else {
            StringBuilder table = new StringBuilder("{");
            for (var e : new java.util.TreeMap<>(renamed).entrySet()) {
                if (!e.getKey().startsWith(prefix)) continue;
                if (table.length() > 1) table.append(',');
                table.append(jsString(e.getKey().substring(prefix.length()))).append(':').append(jsString(e.getValue()));
            }
            table.append('}');
            result = hash + "c:${(function(r){var t=" + table + ";return Object.prototype.hasOwnProperty.call(t,r)?t[r]:" + jsString(mappedPrefix)
                    + "+r;})(" + concatenation(rest) + ")}";
        }
        log(location, line, "`" + body + "` -> `" + result + "`");
        return result;
    }

    /** The rest of a template tag ({@code ${m}_ore}) as a JavaScript string expression ({@code ""+(m)+"_ore"}). */
    private static String concatenation(String rest) {
        StringBuilder out = new StringBuilder("\"\"");
        java.util.regex.Matcher m = TEMPLATE_PART.matcher(rest);
        int from = 0;
        while (m.find()) {
            if (m.start() > from) out.append('+').append(jsString(rest.substring(from, m.start())));
            out.append("+(").append(m.group(1)).append(')');
            from = m.end();
        }
        if (from < rest.length()) out.append('+').append(jsString(rest.substring(from)));
        return out.toString();
    }

    private static String jsString(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static void log(String location, int line, String what) {
        if (LOGGED.add(location + ":" + line + ":" + what)) LOG.info("{}:{}: Forge tag literal {}", location, line, what);
    }
}
