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

    private static String mergedFrom(MethodNode m) {
        if (m.visibleAnnotations == null) return null;
        for (AnnotationNode a : m.visibleAnnotations) {
            if (!MERGED.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) if ("mixin".equals(a.values.get(i))) return String.valueOf(a.values.get(i + 1));
        }
        return null;
    }

    /**
     * Whether the run time calls the handler at the same place of the modern game ({@code mixin-hooks.txt}, written by the loader's VanillaMixinHooks). A hook
     * on a call an old class of the layer no longer makes, such as the sky, the rain and the snow of 1.12.2's renderers, is asked there, and only there.
     * {@code rows}: that list's lines.
     */
    static boolean carried(String[] hook, java.util.Collection<String> rows) {
        String mixin = hook[1].replace('.', '/'), named = plain(hook[3]);
        for (String row : rows) {
            String[] columns = row.split("\t", -1);
            if (columns.length < 3 || !columns[1].equals(mixin)) continue;
            String handler = plain(columns[2].startsWith("at$") ? columns[2].substring(3) : columns[2]);
            if (named.equals(handler) || named.endsWith("$" + handler)) return false; // Mixin puts the mod's id before the name
        }
        return false;
    }

    /** The lines of this launch's {@code mixin-hooks.txt}. */
    static List<String> carriedRows() {
        List<String> rows = new ArrayList<>();
        for (String file : System.getProperty("legacyconnector.coremodHooks", "").split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            if (!file.endsWith("mixin-hooks.txt")) continue;
            try {
                var path = java.nio.file.Path.of(file);
                if (java.nio.file.Files.isRegularFile(path)) rows.addAll(java.nio.file.Files.readAllLines(path));
            } catch (java.io.IOException | java.nio.file.InvalidPathException e) {
                // not readable: every hook without a caller stays counted
            }
        }
        return rows;
    }

    /** The handler's name without what the layer's wrappers add to it. */
    static String plain(String handler) {
        int at = handler.indexOf("$mcc");
        return at > 0 ? handler.substring(0, at) : handler;
    }
}
