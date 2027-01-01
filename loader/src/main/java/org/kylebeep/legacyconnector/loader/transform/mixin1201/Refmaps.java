package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The refmaps of a 1.20.1 jar, read for one thing: the old descriptor of a mixin target the annotation names without one. The refmap value of an
 * annotation string is the SRG form {@code m_41651_(Lnet/minecraft/...;)V} (or with an owner); its descriptor is the 1.20.1 signature of the target, which
 * lets a handler that captured only a prefix of the parameters be matched to the 1.21.1 overload exactly. The refmaps themselves are removed from the
 * configs (the annotations carry Mojang names), so the repaired annotations and the (absent) refmap always agree.
 */
public final class Refmaps {
    private Refmaps() {}

    /**
     * Mixin class to annotation string to the whole refmap value ({@code m_121453_(desc)V}, {@code Lowner;m_1_:Ltype;}): the SRG member an annotation
     * with an implied name ({@code @Invoker} without a value: the name comes from the method name) resolved to in 1.20.1.
     */
    public static Map<String, Map<String, String>> parseNames(Map<String, byte[]> resources) {
        Map<String, Map<String, String>> out = new HashMap<>();
        for (byte[] file : files(resources)) {
            try {
                JsonObject root = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject mappings = root.has("mappings") && root.get("mappings").isJsonObject() ? root.getAsJsonObject("mappings") : null;
                if (mappings == null) continue;
                for (var cls : mappings.entrySet()) {
                    if (!cls.getValue().isJsonObject()) continue;
                    Map<String, String> m = out.computeIfAbsent(cls.getKey().replace('.', '/'), k -> new HashMap<>());
                    for (var sel : cls.getValue().getAsJsonObject().entrySet()) {
                        if (sel.getValue().isJsonPrimitive()) m.putIfAbsent(sel.getKey(), sel.getValue().getAsString());
                    }
                }
            } catch (RuntimeException ignored) {
                // not a refmap we understand
            }
        }
        return out;
    }

    /**
     * A member spec as Mixin reads it: it drops all whitespace of one before parsing it or asking the refmap (whose keys carry none), and mods write
     * {@code "eat (Lnet/minecraft/world/level/Level;)V"}. Regular expressions ({@code /.../}, {@code name=/.../}) and {@code @} selectors stay as written.
     */
    public static String spec(String text) {
        if (text.chars().noneMatch(Character::isWhitespace) || text.startsWith("@") || text.indexOf("=/") >= 0) return text;
        String t = text.strip();
        return t.startsWith("/") || t.endsWith("/") ? text : text.replaceAll("\\s", "");
    }

    /** {@link #spec} for the {@code method} selectors and {@code target}s of an annotation, its nested ones included; the number of texts changed. */
    public static int specs(org.objectweb.asm.tree.AnnotationNode a) {
        if (a == null || a.values == null) return 0;
        int n = 0;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            boolean member = a.values.get(i).equals("method") || a.values.get(i).equals("target");
            Object v = a.values.get(i + 1);
            if (v instanceof org.objectweb.asm.tree.AnnotationNode inner) n += specs(inner);
            else if (member && v instanceof String s && !spec(s).equals(s)) {
                a.values.set(i + 1, spec(s));
                n++;
            } else if (v instanceof List<?> l) {
                List<Object> out = new ArrayList<>(l.size());
                int before = n;
                for (Object o : l) {
                    if (o instanceof org.objectweb.asm.tree.AnnotationNode inner) n += specs(inner);
                    Object now = member && o instanceof String s ? spec(s) : o;
                    if (!now.equals(o)) n++;
                    out.add(now);
                }
                if (n > before) a.values.set(i + 1, out);
            }
        }
        return n;
    }

    /** Mixin class (internal name) to annotation string to old method descriptor. */
    public static Map<String, Map<String, String>> parse(Map<String, byte[]> resources) {
        Map<String, Map<String, String>> out = new HashMap<>();
        for (byte[] file : files(resources)) {
            try {
                JsonObject root = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject mappings = root.has("mappings") && root.get("mappings").isJsonObject() ? root.getAsJsonObject("mappings") : null;
                if (mappings == null) continue;
                for (var cls : mappings.entrySet()) {
                    if (!cls.getValue().isJsonObject()) continue;
                    Map<String, String> m = out.computeIfAbsent(cls.getKey().replace('.', '/'), k -> new HashMap<>());
                    for (var sel : cls.getValue().getAsJsonObject().entrySet()) {
                        JsonElement v = sel.getValue();
                        if (!v.isJsonPrimitive()) continue;
                        String text = v.getAsString();
                        int paren = text.indexOf('(');
                        if (paren < 0 || text.indexOf(':') >= 0 && text.indexOf(':') < paren) continue;
                        m.putIfAbsent(sel.getKey(), text.substring(paren));
                    }
                }
            } catch (RuntimeException ignored) {
                // not a refmap we understand: no hints from it
            }
        }
        return out;
    }

    /**
     * The jar's refmaps, the ones its configs name first (the first entry of an annotation string counts). Another one is read too, unless it holds Fabric's
     * intermediary names: a multi-loader mod's Forge jar may carry the refmap of its Fabric build beside its own, and {@code method_11007(Lnet/minecraft/class_2487;)V}
     * says nothing here (the hook on {@code saveAdditional} kept its old parameters and Mixin refused the whole class).
     */
    private static List<byte[]> files(Map<String, byte[]> resources) {
        Set<String> named = configRefmaps(resources);
        List<byte[]> out = new ArrayList<>(), others = new ArrayList<>();
        for (var e : resources.entrySet()) {
            if (named.contains(e.getKey())) out.add(e.getValue());
            else if (e.getKey().endsWith("refmap.json") && !INTERMEDIARY.matcher(new String(e.getValue(), StandardCharsets.UTF_8)).find()) others.add(e.getValue());
        }
        out.addAll(others);
        return out;
    }

    private static final Pattern INTERMEDIARY = Pattern.compile("net/minecraft/class_\\d+");

    /**
     * The refmap files the jar's mixin configs name ({@code "refmap": "refmap.defaultoptions.json"}). Mixin reads the file a config names, whatever its
     * name; most build scripts call it {@code <mod>.refmap.json}, but a config may name any file, and a refmap that is not read leaves the
     * annotations in the names the mod was compiled with (a 1.16 mod's MCP names), which no 1.21.1 member has.
     */
    static Set<String> configRefmaps(Map<String, byte[]> resources) {
        Set<String> out = new HashSet<>();
        for (var e : resources.entrySet()) {
            if (!e.getKey().endsWith(".json")) continue;
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (!text.contains("refmap")) continue;
            try {
                JsonElement root = JsonParser.parseString(text);
                if (!root.isJsonObject()) continue;
                JsonElement r = root.getAsJsonObject().get("refmap");
                if (r != null && r.isJsonPrimitive()) out.add(r.getAsString());
            } catch (RuntimeException ignored) {
                // not JSON we understand
            }
        }
        return out;
    }
}
