package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.12.2 mixin on a legacy API class some of whose hooks name a method the API class does not have: those hooks are taken out of the mixin and the
 * others apply. The mixin stays out as a whole when that could leave half of something that belongs together:
 * <ul>
 * <li>an {@code @Overwrite} without its method, a hook the mod marks as required ({@code require}, or {@code defaultRequire} of its config for all that do not say) or
 * puts in a {@code @Group};</li>
 * <li>a hook without its method that sets a field of the mod the rest reads, shares an object in a field of the mixin with the rest, or is called by the rest;</li>
 * <li>a hook without its method that opens or closes something without doing the other itself (matrix, attribute and profiler stacks).</li>
 * </ul>
 * What the hooks run is followed through the mod's own classes and the interfaces the mixin adds. Not recognised: hooks of two mixins that belong together, and
 * an object of another class that both change.
 */
final class MixinHooksLeftOut {
    private static final String GROUP = "Lorg/spongepowered/asm/mixin/injection/Group;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    /** Calls that open and close the same thing. */
    private static final Map<String, String> PAIRS = Map.of("pushMatrix", "popMatrix", "glPushMatrix", "glPopMatrix", "pushAttrib", "popAttrib", "glPushAttrib", "glPopAttrib",
            "startSection", "endSection");

    private final ClassNode mixin;
    /** All classes of the jar, by name. */
    private final Map<String, ClassNode> classes;
    private final Set<String> shadowed = new HashSet<>();

    private MixinHooksLeftOut(ClassNode mixin, Map<String, ClassNode> classes) {
        this.mixin = mixin;
        this.classes = classes;
        for (var f : mixin.fields) if (has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW)) shadowed.add(f.name);
    }

    /** Takes the hooks without a method out of the (translated) mixin and names them; empty, with the mixin unchanged, when it has none or must stay whole. */
    static List<String> take(ClassNode mixin, Hierarchy hierarchy, Map<String, ClassNode> classes) {
        return take(mixin, hierarchy, classes, 0);
    }

    /** {@code defaultRequire}: the config's, which a hook without a {@code require} of its own has. */
    static List<String> take(ClassNode mixin, Hierarchy hierarchy, Map<String, ClassNode> classes, int defaultRequire) {
        List<String> targets = MixinInterfaceParts.targets(mixin);
        if ((mixin.access & Opcodes.ACC_INTERFACE) != 0 || targets.size() != 1 || !hierarchy.isShim(targets.get(0))) return List.of();
        ClassInfo target = hierarchy.find(targets.get(0));
        if (target == null || !LegacyMixinConfigs.shadowsExist(mixin, target.name, hierarchy)) return List.of();
        List<MethodNode> out = new ArrayList<>();
        boolean stays = false;
        for (MethodNode m : mixin.methods) {
            String missing = LegacyMixinConfigs.missingTarget(m, target);
            if (missing == null) {
                stays |= LegacyMixinConfigs.changes(m);
                continue;
            }
            if (has(m.visibleAnnotations, m.invisibleAnnotations, OVERWRITE) || has(m.visibleAnnotations, m.invisibleAnnotations, GROUP) || required(m, defaultRequire)) return List.of();
            out.add(m);
        }
        if (out.isEmpty() || !stays || !new MixinHooksLeftOut(mixin, classes).standsWithout(out)) return List.of();
        List<String> names = new ArrayList<>();
        for (MethodNode m : out) names.add(m.name + " (" + LegacyMixinConfigs.missingTarget(m, target) + ")");
        mixin.methods.removeAll(out);
        return names;
    }

    private boolean standsWithout(List<MethodNode> out) {
        List<Code> gone = new ArrayList<>(), rest = new ArrayList<>();
        for (MethodNode m : out) gone.add(new Code(mixin, m));
        // private methods that are no hooks run only when one of the others calls them
        for (MethodNode m : mixin.methods) {
            if (!out.contains(m) && !m.name.startsWith("<") && ((m.access & Opcodes.ACC_PRIVATE) == 0 || LegacyMixinConfigs.changes(m))) rest.add(new Code(mixin, m));
        }
        Set<Code> restRuns = reached(rest), goneRuns = reached(gone);
        for (Code c : gone) if (restRuns.contains(c)) return false;
        Set<String> restReads = new HashSet<>(), goneWrites = new HashSet<>();
        for (Code c : restRuns) fields(c, restReads, null);
        for (Code c : goneRuns) fields(c, null, goneWrites);
        for (String f : restReads) if (goneWrites.contains(f)) return false;
        for (Code c : gone) {
            Map<String, Integer> open = new java.util.HashMap<>();
            for (Code r : reached(List.of(c))) {
                for (var insn : r.method.instructions) {
                    if (!(insn instanceof MethodInsnNode call)) continue;
                    if (PAIRS.containsKey(call.name)) open.merge(call.name, 1, Integer::sum);
                    for (var p : PAIRS.entrySet()) if (p.getValue().equals(call.name)) open.merge(p.getKey(), -1, Integer::sum);
                }
            }
            for (int n : open.values()) if (n != 0) return false;
        }
        return true;
    }

    private record Code(ClassNode in, MethodNode method) {}

    /** The methods and every method of the mixin and of the mod's other classes their code runs. */
    private Set<Code> reached(List<Code> from) {
        Set<Code> seen = new java.util.LinkedHashSet<>(from);
        var todo = new java.util.ArrayDeque<>(from);
        while (!todo.isEmpty()) {
            for (var insn : todo.poll().method.instructions) {
                if (insn instanceof MethodInsnNode call) add(call.owner, call.name + call.desc, seen, todo);
                else if (insn instanceof InvokeDynamicInsnNode dynamic) {
                    for (Object arg : dynamic.bsmArgs) if (arg instanceof Handle h && h.getTag() > Opcodes.H_PUTSTATIC) add(h.getOwner(), h.getName() + h.getDesc(), seen, todo);
                }
            }
        }
        return seen;
    }

    private void add(String owner, String key, Set<Code> seen, java.util.Deque<Code> todo) {
        Set<String> walked = new HashSet<>();
        // a call through an interface the mixin adds runs the mixin's method
        for (String c = mixin.interfaces.contains(owner) ? mixin.name : owner; c != null && walked.add(c); ) {
            ClassNode node = c.equals(mixin.name) ? mixin : classes.get(c);
            if (node == null) return;
            for (MethodNode m : node.methods) {
                if (!key.equals(m.name + m.desc)) continue;
                Code code = new Code(node, m);
                if (seen.add(code)) todo.add(code);
                return;
            }
            c = node.superName;
        }
    }

    /** The fields of the mixin and of the mod's classes the code reads, and those it writes; an object of the mixin's own that it uses counts as written. */
    private void fields(Code code, Set<String> reads, Set<String> writes) {
        for (var insn : code.method.instructions) {
            if (!(insn instanceof FieldInsnNode f)) continue;
            boolean own = f.owner.equals(mixin.name);
            if (own ? shadowed.contains(f.name) : !classes.containsKey(f.owner)) continue;
            boolean read = f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.GETSTATIC;
            int sort = Type.getType(f.desc).getSort();
            boolean shared = own && (sort == Type.OBJECT || sort == Type.ARRAY) && !f.desc.equals("Ljava/lang/String;");
            if (read && reads != null) reads.add(f.owner + "." + f.name);
            if ((!read || shared) && writes != null) writes.add(f.owner + "." + f.name);
        }
    }

    private static boolean required(MethodNode m, int defaultRequire) {
        for (List<AnnotationNode> list : lists(m.visibleAnnotations, m.invisibleAnnotations)) {
            for (AnnotationNode a : list) {
                if (!LegacyMixinConfigs.injector(a.desc)) continue;
                int require = -1;
                for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if ("require".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer n) require = n;
                if ((require < 0 ? defaultRequire : require) > 0) return true;
            }
        }
        return false;
    }

    private static boolean has(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        for (List<AnnotationNode> list : lists(visible, invisible)) for (AnnotationNode a : list) if (a.desc.equals(desc)) return true;
        return false;
    }

    private static List<List<AnnotationNode>> lists(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        return List.of(visible == null ? List.of() : visible, invisible == null ? List.of() : invisible);
    }
}
