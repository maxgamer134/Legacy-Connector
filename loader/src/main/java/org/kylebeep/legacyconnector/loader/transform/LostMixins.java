package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Tells at every start which changes of a 1.7.10 or 1.12.2 mod's mixins do nothing: the mod, the mixin, the class and method it aims at and the kind of point.
 * They are known when the jar is translated and wait in the translated jar, as later starts use that again. What Mixin itself finds no place for, in the code of
 * another mod, is told by the run time ({@code mixinplugin/UnappliedHooks}).
 */
public final class LostMixins {
    /** One line per lost change, in the columns of {@link Lost}. */
    static final String RESOURCE = "META-INF/legacyconnector/mixins-lost.txt";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String INJECTION = "Lorg/spongepowered/asm/mixin/injection/", EXTRAS = "Lcom/llamalad7/mixinextras/injector/";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");

    /** {@code optional}: the mod itself allows that it finds nothing. */
    record Lost(String mod, String mixin, String handler, String targets, String methods, String point, boolean optional, String reason) {
        Lost because(String why) {
            return new Lost(mod, mixin, handler, targets, methods, point, optional, why);
        }

        String line() {
            return String.join("\t", mod, mixin, handler, targets, methods, point, optional ? "optional" : "", reason);
        }

        static Lost of(String line) {
            String[] c = line.split("\t", -1);
            return c.length != 8 ? null : new Lost(c[0], c[1], c[2], c[3], c[4], c[5], !c[6].isEmpty(), c[7]);
        }

        String text() {
            return mod + ": mixin " + mixin + " does not change " + targets + "." + methods + " (" + point + ", handler " + handler + "): " + reason;
        }
    }

    private final String mod;
    /** By {@code <translated mixin>.<handler>}; the reason is still empty. */
    private final Map<String, Lost> known = new HashMap<>();
    private final Map<String, Lost> lost = new TreeMap<>();
    private final java.util.Set<String> running = new java.util.HashSet<>();

    /** Reads every change the mixins make, before any of them is taken out. */
    LostMixins(String mod, Collection<ClassNode> classes) {
        this.mod = mod;
        for (ClassNode c : classes) {
            List<String> targets = MixinInterfaceParts.targets(c);
            if (targets.isEmpty()) continue;
            String on = String.join(", ", targets.stream().map(t -> t.substring(t.lastIndexOf('/') + 1)).toList());
            for (MethodNode m : c.methods) {
                AnnotationNode a = change(m);
                if (a == null) continue;
                known.put(c.name + "." + m.name, new Lost(mod, c.name.replace('/', '.'), m.name, on, methods(m, a), point(a), optional(a), ""));
            }
        }
    }

    /** A change that is not carried over, by the translated name of its mixin; the first reason counts. */
    void lost(String mixin, String handler, String reason) {
        Lost l = known.get(mixin + "." + handler);
        if (l != null) lost.putIfAbsent(mixin + "." + handler, new Lost(mod, l.mixin, l.handler, l.targets, l.methods, l.point, l.optional, reason));
    }

    /** A handler that a place of the run time calls, whatever becomes of its mixin. */
    void runs(String mixin, String handler) {
        running.add(mixin + "." + handler);
    }

    /**
     * The mixins that are left out as a whole although their target is there: every change of theirs is told with what the whole mixin is left out for, often
     * one method that another change of it names. {@code dropped}: names with dots, {@code chosenOut}: those the mod itself does not want here.
     */
    void leftOut(Map<String, ClassNode> nodes, Collection<String> dropped, Hierarchy hierarchy, boolean shimTargets, java.util.function.Predicate<ClassNode> chosenOut) {
        for (String name : dropped) {
            ClassNode mixin = nodes.get(name.replace('.', '/'));
            if (mixin == null) continue;
            String why = whole(mixin, nodes, hierarchy, shimTargets);
            if (why == null || chosenOut.test(mixin)) continue;
            for (String key : List.copyOf(known.keySet())) {
                if (!key.startsWith(mixin.name + ".") || running.contains(key)) continue;
                Lost l = lost.get(key);
                lost(mixin.name, key.substring(mixin.name.length() + 1), "");
                lost.computeIfPresent(key, (k, n) -> n.because((l == null ? "" : l.reason + "; ") + "the whole mixin is left out: " + why));
            }
        }
    }

    /** What the whole mixin is left out for, or null when nothing it aims at is there. */
    private static String whole(ClassNode mixin, Map<String, ClassNode> nodes, Hierarchy hierarchy, boolean shimTargets) {
        boolean there = false;
        for (String target : MixinInterfaceParts.targets(mixin)) {
            if (!nodes.containsKey(target) && !hierarchy.isLocal(target) && !hierarchy.isPeer(target)) {
                if (!shimTargets || !hierarchy.isShim(target)) continue;
                String simple = target.substring(target.lastIndexOf('/') + 1);
                for (MethodNode m : mixin.methods) {
                    AnnotationNode a = change(m);
                    if (a == null) continue;
                    for (String s : methods(m, a).split(", ")) {
                        if (hierarchy.find(target).methods.keySet().stream().noneMatch(k -> k.startsWith(s + "("))) return simple + " has no method " + s + " (handler " + m.name + ")";
                    }
                }
                if (!LegacyMixinConfigs.shadowsExist(mixin, target, hierarchy)) return simple + " lacks a field or method it takes over";
            }
            there = true;
        }
        return there ? "it names a class that is not there or needs a mixin that is not applied" : null;
    }

    List<Lost> all() {
        return List.copyOf(lost.values());
    }

    void write(Map<String, byte[]> resources) {
        if (lost.isEmpty()) return;
        StringBuilder text = new StringBuilder();
        for (Lost l : lost.values()) text.append(l.line()).append('\n');
        resources.put(RESOURCE, text.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** One line per lost change of these translated jars: a warning, or an information where the mod allows it. Never throws. */
    public static void log(List<Path> jars) {
        int warned = 0, told = 0;
        for (Path jar : jars) {
            for (Lost l : read(jar)) {
                if (l.optional) LOG.info("Legacy Connector: {} (the mod marks it as optional)", l.text());
                else LOG.warn("Legacy Connector: {}", l.text());
                if (l.optional) told++;
                else warned++;
            }
        }
        if (warned + told > 0) LOG.info("Legacy Connector: {} change(s) by old mods' mixins do nothing, {} of them optional", warned + told, told);
    }

    static List<Lost> read(Path jar) {
        List<Lost> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry(RESOURCE);
            if (entry == null) return out;
            try (var in = zip.getInputStream(entry)) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    Lost l = Lost.of(line);
                    if (l != null) out.add(l);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: the lost mixin changes of {} could not be read: {}", jar.getFileName(), e.toString());
        }
        return out;
    }

    private static AnnotationNode change(MethodNode m) {
        for (List<AnnotationNode> l : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) {
                if (a.desc.equals(OVERWRITE) || a.desc.startsWith(INJECTION) && !a.desc.endsWith("/Surrogate;") && !a.desc.endsWith("/Group;") || a.desc.startsWith(EXTRAS)) return a;
            }
        }
        return null;
    }

    private static String methods(MethodNode m, AnnotationNode a) {
        if (a.desc.equals(OVERWRITE)) return m.name;
        List<String> names = new ArrayList<>();
        for (Object o : VanillaMixinHooks.list(VanillaMixinHooks.value(a, "method"))) {
            String s = VanillaMixinHooks.strip(String.valueOf(o).trim());
            int end = s.indexOf('(');
            s = end < 0 ? s : s.substring(0, end);
            if (!names.contains(s)) names.add(s);
        }
        return names.isEmpty() ? "?" : String.join(", ", names);
    }

    /** The kind of change and its points: {@code @Redirect at INVOKE getBlock}. */
    static String point(AnnotationNode a) {
        StringBuilder out = new StringBuilder("@").append(a.desc, a.desc.lastIndexOf('/') + 1, a.desc.length() - 1);
        List<String> points = new ArrayList<>();
        for (Object o : VanillaMixinHooks.list(VanillaMixinHooks.value(a, "at"))) {
            if (!(o instanceof AnnotationNode at)) continue;
            String point = String.valueOf(VanillaMixinHooks.value(at, "value"));
            if (VanillaMixinHooks.value(at, "target") instanceof String t) {
                String member = VanillaMixinHooks.strip(t);
                int end = member.indexOf('(') >= 0 ? member.indexOf('(') : member.indexOf(':');
                point += " " + (end > 0 ? member.substring(0, end) : member);
            }
            if (!points.contains(point)) points.add(point);
        }
        if (!points.isEmpty()) out.append(" at ").append(String.join(", ", points));
        return out.toString();
    }

    /** {@code require = 0}, or only an {@code expect}, which Mixin checks for the mod's author alone. */
    static boolean optional(AnnotationNode a) {
        Object require = VanillaMixinHooks.value(a, "require");
        return require instanceof Integer n && n >= 0 ? n == 0 : VanillaMixinHooks.value(a, "expect") != null;
    }
}
