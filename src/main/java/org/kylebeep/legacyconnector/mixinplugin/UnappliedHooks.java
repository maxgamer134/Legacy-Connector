package org.kylebeep.legacyconnector.mixinplugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Hooks of translated mods that Mixin merged into their target without finding a place for them: the call or field they name still exists in 1.21.1, but
 * the hooked method no longer uses it, so the translation could not tell and Mixin (nothing is required of a translated hook) says nothing either. Read from
 * the finished class once, when it is transformed: a handler nothing in the class calls is lost.
 */
final class UnappliedHooks {
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";

    /** Mixin config, mixin (with dots), target and handler of every hook found lost, recorded outside the class transform ({@link LegacyMixinPlugin#recordDroppedInjections}). */
    static final Queue<String[]> LOST = new ConcurrentLinkedQueue<>();
    /** Handlers whose loss {@link LambdaSelector} already tells: target class and merged method name. */
    static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");

    private UnappliedHooks() {}

    /** {@code configs}: the translated mixins applied to {@code target} (names with dots) and their configs. */
    static void look(ClassNode target, Map<String, String> configs) {
        for (String[] hook : lost(target, configs)) if (!TOLD.contains(target.name + "." + hook[4])) LOST.add(hook);
    }

    /** {config, mixin, target, handler as the mod named it, merged method name} per handler without a caller. */
    static List<String[]> lost(ClassNode target, Map<String, String> configs) {
        List<String[]> out = new ArrayList<>();
        Map<String, Integer> refs = MixinSelfCheck.handlerRefs(target);
        if (!refs.containsValue(0)) return out;
        for (MethodNode m : target.methods) {
            Integer calls = refs.get(m.name);
            String mixin = calls == null || calls != 0 ? null : mergedFrom(m);
            String config = mixin == null ? null : configs.get(mixin);
            if (config == null) continue;
            var name = MixinSelfCheck.HANDLER.matcher(m.name);
            out.add(new String[] {config, mixin, target.name, name.matches() ? name.group(1) : m.name, m.name});
        }
        return out;
    }

    /** One line in the log for a 1.7.10 or 1.12.2 mod: the loader tells the same of its mixins on the game's classes ({@code LostMixins}). */
    static void log(String owner, String[] hook, ClassLoader classes) {
        String[] point = null;
        try (java.io.InputStream in = classes.getResourceAsStream(hook[1].replace('.', '/') + ".class")) {
            if (in != null) {
                ClassNode mixin = new ClassNode();
                new org.objectweb.asm.ClassReader(in).accept(mixin, org.objectweb.asm.ClassReader.SKIP_CODE);
                point = point(mixin, hook[3]);
            }
        } catch (java.io.IOException | RuntimeException e) {
            // the line then says less
        }
        String text = owner + ": mixin " + hook[1] + " does not change " + hook[2].substring(hook[2].lastIndexOf('/') + 1) + (point == null ? "" : "." + point[0]) + " ("
                + (point == null ? "" : point[1] + ", ") + "handler " + plain(hook[3]) + "): the method has no such point";
        if (point != null && !point[2].isEmpty()) LOG.info("Legacy Connector: {} (the mod marks it as optional)", text);
        else LOG.warn("Legacy Connector: {}", text);
    }

    /** {the methods it names, kind of change and points, "optional" when the mod allows that it finds nothing} of a mixin's handler, or null. */
    static String[] point(ClassNode mixin, String handler) {
        for (MethodNode m : mixin.methods) {
            if (!m.name.equals(handler)) continue;
            for (AnnotationNode a : HandlerAnnotations.of(m)) {
                if (!(value(a, "method") instanceof List<?> methods)) continue;
                List<String> names = new ArrayList<>(), points = new ArrayList<>();
                for (Object s : methods) names.add(name(String.valueOf(s)));
                Object at = value(a, "at");
                for (Object o : at instanceof List<?> l ? l : at == null ? List.of() : List.of(at)) {
                    if (o instanceof AnnotationNode p) points.add(value(p, "value") + (value(p, "target") instanceof String t ? " " + name(t) : ""));
                }
                boolean optional = value(a, "require") instanceof Integer n && n >= 0 ? n == 0 : value(a, "expect") != null;
                return new String[] {String.join(", ", names), "@" + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1)
                        + (points.isEmpty() ? "" : " at " + String.join(", ", points)), optional ? "optional" : ""};
            }
        }
        return null;
    }

    /** A member selector's name, without owner and descriptor. */
    private static String name(String selector) {
        int owner = selector.indexOf(';'), args = selector.indexOf('(');
        String s = selector.startsWith("L") && owner > 0 && (args < 0 || owner < args) ? selector.substring(owner + 1) : selector;
        int end = s.indexOf('(') >= 0 ? s.indexOf('(') : s.indexOf(':');
        return end > 0 ? s.substring(0, end) : s;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static String mergedFrom(MethodNode m) {
        if (m.visibleAnnotations == null) return null;
        for (AnnotationNode a : m.visibleAnnotations) {
            if (!MERGED.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) if ("mixin".equals(a.values.get(i))) return String.valueOf(a.values.get(i + 1));
        }
        return null;
    }

    /** The handler's name without what the layer's wrappers add to it. */
    static String plain(String handler) {
        int at = handler.indexOf("$mcc");
        return at > 0 ? handler.substring(0, at) : handler;
    }
}
