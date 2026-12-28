package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The mixins of a class of which {@link SelfCallCollisions} renamed a method. They name it in text ({@code @Inject(method = "setCursorPosition")}), which on
 * Forge meant the mod's own method and would now find the game's override beside it or nothing. A text the refmap resolved to an SRG id meant the game's
 * method and stays.
 */
final class MixinsOfRenamed {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/";

    /** Mixin class to the renamed methods ({@code name+desc}) of each class it targets, for the mixins that have one. */
    private final Map<String, Map<String, Set<String>>> renamedOf = new HashMap<>();
    private final Map<String, ClassNode> nodes;
    private final PeerView peers;
    private final Function<String, String> srgName;
    private final Supplier<Map<String, Map<String, String>>> refmaps;
    private Map<String, Map<String, String>> refmap;

    /** What of the other jars' renames is asked here. */
    interface PeerView {
        ClassInfo peer(String cls);

        /** The methods its translation renames ({@code name+desc}). */
        Set<String> renamedBy(ClassInfo info);
    }

    MixinsOfRenamed(Map<String, ClassNode> nodes, Set<String> renamed, PeerView peers, Function<String, String> srgName,
            Supplier<Map<String, Map<String, String>>> refmaps) {
        this.nodes = nodes;
        this.peers = peers;
        this.srgName = srgName;
        this.refmaps = refmaps;
        for (ClassNode n : nodes.values()) {
            Map<String, Set<String>> found = new HashMap<>();
            for (String target : targets(n)) {
                Set<String> of = new HashSet<>();
                ClassNode own = nodes.get(target);
                if (own != null) {
                    for (MethodNode m : own.methods) if (renamed.contains(target + "." + m.name + m.desc)) of.add(m.name + m.desc);
                } else {
                    ClassInfo info = peers.peer(target);
                    if (info != null) of.addAll(peers.renamedBy(info));
                }
                if (!of.isEmpty()) found.put(target, of);
            }
            if (!found.isEmpty()) renamedOf.put(n.name, found);
        }
    }

    /** The mixins concerned. */
    Set<String> classes() {
        return renamedOf.keySet();
    }

    /** Their shadows and overwrites of a renamed method, as {@code mixin.name+desc}. */
    Set<String> members() {
        Set<String> out = new HashSet<>();
        for (var e : renamedOf.entrySet()) {
            for (MethodNode m : nodes.get(e.getKey()).methods) {
                if (annotation(m, "Shadow;") == null && annotation(m, "Overwrite;") == null || !named(e.getValue(), m.name + m.desc)) continue;
                out.add(e.getKey() + "." + m.name + m.desc);
            }
        }
        return out;
    }

    /** The class with the texts of its annotations following the renames; unchanged when it is no mixin concerned. */
    byte[] follow(String mixin, byte[] data) {
        Map<String, Set<String>> found = renamedOf.get(mixin);
        if (found == null) return data;
        ClassNode n = new ClassNode();
        new ClassReader(data).accept(n, 0);
        boolean changed = false;
        for (MethodNode m : n.methods) {
            AnnotationNode invoker = annotation(m, "gen/Invoker;");
            if (invoker != null) changed |= invoker(mixin, m, invoker, found);
            for (List<AnnotationNode> all : lists(m)) for (AnnotationNode a : all) if (a != invoker) changed |= texts(mixin, a, found);
        }
        if (!changed) return data;
        ClassWriter writer = new ClassWriter(0);
        n.accept(writer);
        return writer.toByteArray();
    }

    private boolean invoker(String mixin, MethodNode m, AnnotationNode a, Map<String, Set<String>> found) {
        int at = a.values == null ? -1 : a.values.indexOf("value");
        String name = at >= 0 && a.values.get(at + 1) instanceof String s && !s.isEmpty() ? s : null;
        if (name == null) {
            // Mixin's rule for an invoker without a name: callSetX, invokeSetX
            java.util.regex.Matcher implied = java.util.regex.Pattern.compile("(?:call|invoke)([A-Z])(.*)").matcher(m.name);
            if (!implied.matches()) return false;
            name = implied.group(1).toLowerCase(java.util.Locale.ROOT) + implied.group(2);
        }
        if (name.indexOf('(') >= 0 || !named(found, name + m.desc) || theGames(mixin, name)) return false;
        if (a.values == null) a.values = new ArrayList<>();
        if (at >= 0) {
            a.values.set(at + 1, name + SelfCallCollisions.SUFFIX);
        } else {
            a.values.add("value");
            a.values.add(name + SelfCallCollisions.SUFFIX);
        }
        return true;
    }

    /** The {@code method} selectors and point {@code target}s of an annotation, its nested ones included. */
    private boolean texts(String mixin, AnnotationNode a, Map<String, Set<String>> found) {
        if (a.values == null) return false;
        boolean changed = false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            boolean text = "method".equals(a.values.get(i)) || "target".equals(a.values.get(i));
            Object v = a.values.get(i + 1);
            if (v instanceof AnnotationNode nested) {
                changed |= texts(mixin, nested, found);
            } else if (text && v instanceof String s) {
                String to = selector(mixin, s, found);
                if (to != null) a.values.set(i + 1, to);
                changed |= to != null;
            } else if (v instanceof List<?> list) {
                List<Object> out = new ArrayList<>(list);
                for (int k = 0; k < out.size(); k++) {
                    if (out.get(k) instanceof AnnotationNode nested) changed |= texts(mixin, nested, found);
                    String to = text && out.get(k) instanceof String s ? selector(mixin, s, found) : null;
                    if (to != null) out.set(k, to);
                    changed |= to != null;
                }
                a.values.set(i + 1, out);
            }
        }
        return changed;
    }

    /** {@code name}, {@code name(desc)}, {@code Lowner;name(desc)} or {@code owner.name(desc)} naming a renamed method, with the new name; else null. */
    private String selector(String mixin, String text, Map<String, Set<String>> found) {
        int paren = text.indexOf('(');
        String head = paren < 0 ? text : text.substring(0, paren);
        int nameAt = Math.max(head.lastIndexOf(';'), head.lastIndexOf('.')) + 1;
        String name = head.substring(nameAt).strip();
        if (name.isEmpty() || !name.chars().allMatch(Character::isJavaIdentifierPart)) return null;
        Map<String, Set<String>> of = found;
        if (nameAt > 0) {
            String owner = head.substring(0, nameAt - 1).strip().replace('.', '/');
            if (head.charAt(nameAt - 1) == ';' && owner.startsWith("L")) owner = owner.substring(1);
            if (!found.containsKey(owner)) return null;
            of = Map.of(owner, found.get(owner));
        }
        if (paren >= 0 ? !named(of, name + text.substring(paren).replaceAll("\\s", "")) : !everyNamed(of, name)) return null;
        if (theGames(mixin, text)) return null;
        return text.substring(0, nameAt) + name + SelfCallCollisions.SUFFIX + (paren < 0 ? "" : text.substring(paren));
    }

    /** True when the refmap resolved the text to a method of the game. */
    private boolean theGames(String mixin, String text) {
        if (refmap == null) refmap = refmaps.get();
        Map<String, String> of = refmap.getOrDefault(mixin, Map.of());
        String to = of.get(text);
        if (to == null) to = of.get(text.replaceAll("\\s", ""));
        if (to == null) return false;
        String head = to.indexOf('(') < 0 ? to : to.substring(0, to.indexOf('('));
        return srgName.apply(head.substring(head.lastIndexOf(';') + 1)) != null;
    }

    private static boolean named(Map<String, Set<String>> found, String method) {
        for (Set<String> of : found.values()) if (of.contains(method)) return true;
        return false;
    }

    /** True when each target concerned has only renamed methods of that name: a name alone cannot tell which of two it means. */
    private boolean everyNamed(Map<String, Set<String>> found, String name) {
        boolean any = false;
        for (var e : found.entrySet()) {
            long renamed = e.getValue().stream().filter(m -> m.startsWith(name + "(")).count();
            if (renamed == 0) continue;
            ClassNode own = nodes.get(e.getKey());
            ClassInfo info = own == null ? peers.peer(e.getKey()) : null;
            // the peer's class is known as its own pass left it: what still has the plain name was not renamed
            long kept = own != null ? own.methods.stream().filter(m -> m.name.equals(name)).count() - renamed
                    : info == null ? 0 : info.methods.keySet().stream().filter(m -> m.startsWith(name + "(") && !e.getValue().contains(m)).count();
            if (kept > 0) return false;
            any = true;
        }
        return any;
    }

    private static Set<String> targets(ClassNode n) {
        Set<String> out = new HashSet<>();
        if (n.invisibleAnnotations == null) return out;
        for (AnnotationNode a : n.invisibleAnnotations) {
            if (!a.desc.equals(MIXIN + "Mixin;") || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if (!(a.values.get(i + 1) instanceof List<?> list)) continue;
                for (Object o : list) {
                    if (o instanceof Type t) out.add(t.getInternalName());
                    else if (o instanceof String s) out.add(s.replace('.', '/'));
                }
            }
        }
        return out;
    }

    private static AnnotationNode annotation(MethodNode m, String type) {
        for (List<AnnotationNode> all : lists(m)) for (AnnotationNode a : all) if (a.desc.equals(MIXIN + type)) return a;
        return null;
    }

    private static List<List<AnnotationNode>> lists(MethodNode m) {
        return List.of(m.visibleAnnotations == null ? List.of() : m.visibleAnnotations, m.invisibleAnnotations == null ? List.of() : m.invisibleAnnotations);
    }
}
