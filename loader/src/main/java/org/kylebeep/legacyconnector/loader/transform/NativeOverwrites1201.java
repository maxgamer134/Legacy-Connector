package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Game methods an installed native mod replaces with {@code @Overwrite} (Sodium: {@code LevelRenderer.setupRender}). Mixin lets another mixin hook such a method
 * at its start and its returns only, unless its priority is higher; at any other point it refuses the whole mixin class ("cannot inject into ... merged by
 * ...") and every other hook of the class goes with it. The one hook that cannot be is left out here.
 */
final class NativeOverwrites1201 {
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final byte[] MARK = OVERWRITE.getBytes(StandardCharsets.US_ASCII);
    private static final int DEFAULT_PRIORITY = 1000;

    private static List<Path> readFor;
    /** Game class to its replaced methods ({@code name + descriptor}) and the priority they were replaced with. */
    private static Map<String, Map<String, Integer>> replaced = Map.of();

    private NativeOverwrites1201() {}

    /** Takes the hooks out that Mixin would refuse the class for; one {@code target.method TAB injector} each. */
    static List<String> drop(ClassNode node, List<String> targets) {
        List<String> out = new ArrayList<>();
        int priority = priority(node, DEFAULT_PRIORITY);
        for (String target : targets) {
            Map<String, Integer> methods = methods(target);
            if (methods.isEmpty()) continue;
            for (MethodNode m : node.methods) {
                for (List<AnnotationNode> list : lists(m)) {
                    for (AnnotationNode a : List.copyOf(list)) {
                        if (!InjectorCopy.isInjector(a) || atTheEdges(a)) continue;
                        List<String> keep = new ArrayList<>(), all = InjectorCopy.selectors(a);
                        for (String s : all) {
                            if (hit(s, target, methods, priority) == null) keep.add(s);
                            else out.add(target + "." + bare(s) + "\t" + a.desc.substring(a.desc.lastIndexOf('/') + 1));
                        }
                        if (keep.size() == all.size()) continue;
                        // a mixin of several classes keeps the hook for the others
                        if (keep.isEmpty() && targets.size() == 1) list.remove(a);
                        else if (!keep.isEmpty()) set(a, keep);
                        else out.removeIf(x -> x.startsWith(target + "."));
                    }
                }
            }
        }
        return out;
    }

    private static String bare(String selector) {
        return selector.startsWith("L") && selector.indexOf(';') > 0 && selector.indexOf(';') < (selector.indexOf('(') < 0 ? selector.length() : selector.indexOf('('))
                ? selector.substring(selector.indexOf(';') + 1) : selector;
    }

    private static String hit(String selector, String target, Map<String, Integer> methods, int priority) {
        String s = bare(selector);
        if (!s.equals(selector) && !selector.startsWith("L" + target + ";")) return null;
        for (var e : methods.entrySet()) {
            boolean same = s.indexOf('(') >= 0 ? e.getKey().equals(s) : e.getKey().startsWith(s + "(");
            if (same && e.getValue() >= priority) return e.getKey();
        }
        return null;
    }

    /** Whether every point of the injector is one Mixin allows in a replaced method (a method wrapper has none). */
    private static boolean atTheEdges(AnnotationNode a) {
        if (a.desc.endsWith("/WrapMethod;")) return true;
        Object at = value(a, "at");
        List<?> points = at instanceof List<?> l ? l : at == null ? List.of() : List.of(at);
        if (points.isEmpty()) return false;
        for (Object p : points) {
            Object v = p instanceof AnnotationNode n ? value(n, "value") : null;
            String name = v == null ? "" : String.valueOf(v);
            if (name.indexOf(':') >= 0) name = name.substring(0, name.indexOf(':'));
            if (!name.equals("HEAD") && !name.equals("RETURN") && !name.equals("TAIL")) return false;
        }
        return true;
    }

    /** The replaced methods of a game class. */
    static Map<String, Integer> methods(String target) {
        Map<String, Integer> m = all().getOrDefault(target, Map.of());
        if (TranslationDeps.active()) TranslationDeps.record("native-overwrites", target, m::toString);
        return m;
    }

    /** The current answer to a recorded question of kind {@code native-overwrites}. */
    static String answer(String target) {
        return all().getOrDefault(target, Map.of()).toString();
    }

    private static synchronized Map<String, Map<String, Integer>> all() {
        List<Path> jars = NativeClasses1201.jars();
        if (jars == readFor) return replaced;
        Map<String, Map<String, Integer>> out = new HashMap<>();
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Map<String, Integer> mixins = new HashMap<>();
                List<ZipEntry> nested = new ArrayList<>();
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (config(e.getName())) read(bytes(zip, e), mixins);
                    else if (NativeClasses1201.nestedJar(zip, e.getName())) nested.add(e);
                }
                if (mixins.keySet().stream().anyMatch(NativeOverwrites1201::wholePackage)) {
                    for (var en = zip.entries(); en.hasMoreElements(); ) {
                        String n = en.nextElement().getName();
                        if (!n.endsWith(".class")) continue;
                        n = n.substring(0, n.length() - 6);
                        Integer priority = applied(n, mixins);
                        if (priority != null) mixins.putIfAbsent(n, priority);
                    }
                }
                for (var mixin : mixins.entrySet()) {
                    ZipEntry e = zip.getEntry(mixin.getKey() + ".class");
                    if (e != null) note(bytes(zip, e), mixin.getValue(), out);
                }
                for (ZipEntry e : nested) nested(zip, e, out);
            } catch (IOException | RuntimeException ignored) {
                // an unreadable jar is FML's to report
            }
        }
        readFor = jars;
        return replaced = out;
    }

    private static void nested(ZipFile zip, ZipEntry jar, Map<String, Map<String, Integer>> out) throws IOException {
        Map<String, Integer> mixins = new HashMap<>();
        Map<String, byte[]> marked = new HashMap<>();
        ArchiveBudget budget = ArchiveBudget.inMemory();
        try (var in = new ZipInputStream(zip.getInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                String n = e.getName();
                if (config(n)) read(budget.read(in), mixins);
                else if (n.endsWith(".class") && n.toLowerCase(java.util.Locale.ROOT).contains("mixin")) {
                    byte[] b = budget.read(in);
                    if (marked(b)) marked.put(n.substring(0, n.length() - 6), b);
                }
            }
        }
        for (var e : marked.entrySet()) {
            Integer priority = applied(e.getKey(), mixins);
            if (priority != null) note(e.getValue(), priority, out);
        }
    }

    /** The priority a mixin class is applied with when it names none; null when no config of the jar applies it. */
    private static Integer applied(String mixin, Map<String, Integer> mixins) {
        Integer listed = mixins.get(mixin);
        if (listed != null) return listed;
        for (var e : mixins.entrySet()) if (wholePackage(e.getKey()) && mixin.startsWith(e.getKey())) return e.getValue();
        return null;
    }

    private static boolean wholePackage(String key) {
        return key.endsWith("/");
    }

    private static byte[] bytes(ZipFile zip, ZipEntry e) throws IOException {
        try (InputStream in = zip.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    private static boolean config(String entry) {
        return entry.endsWith(".json") && entry.indexOf('/') < 0 && entry.contains("mixin");
    }

    /**
     * The mixin classes a config lists, with the priority they have when they name none; the package itself ({@link #wholePackage}) when it lists none
     * and names a plugin, which then finds them itself (Embeddium).
     */
    private static void read(byte[] json, Map<String, Integer> mixins) {
        try {
            JsonObject o = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!o.has("package")) return;
            String pkg = o.get("package").getAsString().replace('.', '/') + "/";
            int priority = o.has("mixinPriority") ? o.get("mixinPriority").getAsInt() : DEFAULT_PRIORITY;
            boolean listed = false;
            for (String side : List.of("mixins", "client", "server")) {
                if (o.get(side) instanceof JsonArray l) for (JsonElement e : l) {
                    mixins.put(pkg + e.getAsString().replace('.', '/'), priority);
                    listed = true;
                }
            }
            if (!listed && o.has("plugin")) mixins.put(pkg, priority);
        } catch (RuntimeException ignored) {
            // not a mixin config
        }
    }

    private static boolean marked(byte[] b) {
        outer:
        for (int i = 0, end = b.length - MARK.length; i <= end; i++) {
            for (int k = 0; k < MARK.length; k++) if (b[i + k] != MARK[k]) continue outer;
            return true;
        }
        return false;
    }

    private static void note(byte[] mixin, int defaultPriority, Map<String, Map<String, Integer>> out) {
        if (!marked(mixin)) return;
        ClassNode node = new ClassNode();
        new ClassReader(NativeClasses1201.named(mixin)).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        int priority = priority(node, defaultPriority);
        Set<String> methods = new HashSet<>();
        for (MethodNode m : node.methods) for (List<AnnotationNode> l : lists(m)) for (AnnotationNode a : l) if (a.desc.equals(OVERWRITE)) methods.add(m.name + m.desc);
        for (String t : InjectorCopy.targets(node))
            for (String m : methods) out.computeIfAbsent(t, k -> new TreeMap<>()).merge(m, priority, Math::max);
    }

    private static int priority(ClassNode node, int fallback) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) {
            if (l == null) continue;
            for (AnnotationNode a : l) if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") && value(a, "priority") instanceof Integer p) return p;
        }
        return fallback;
    }

    private static List<List<AnnotationNode>> lists(MethodNode m) {
        List<List<AnnotationNode>> out = new ArrayList<>();
        if (m.visibleAnnotations != null) out.add(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) out.add(m.invisibleAnnotations);
        return out;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static void set(AnnotationNode a, List<String> selectors) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, new ArrayList<Object>(selectors));
    }
}
