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
 * <li>an {@code @Overwrite} without its method, a hook the mod marks as required ({@code require}) or puts in a {@code @Group};</li>
 * <li>a hook without its method that sets a field of the mixin the rest reads, shares an object in such a field with the rest, or is called by the rest;</li>
 * <li>a hook without its method that opens or closes something without doing the other itself (matrix, attribute and profiler stacks).</li>
 * </ul>
 * Two hooks that work together only through a class of the mod's own are not recognised.
 */
final class MixinHooksLeftOut {
    private static final String GROUP = "Lorg/spongepowered/asm/mixin/injection/Group;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    /** Calls that open and close the same thing. */
    private static final Map<String, String> PAIRS = Map.of("pushMatrix", "popMatrix", "glPushMatrix", "glPopMatrix", "pushAttrib", "popAttrib", "glPushAttrib", "glPopAttrib",
            "startSection", "endSection");

    private final ClassNode mixin;
    private final Set<String> shadowed = new HashSet<>();

    private MixinHooksLeftOut(ClassNode mixin) {
        this.mixin = mixin;
        for (var f : mixin.fields) if (has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW)) shadowed.add(f.name);
    }

    /** Takes the hooks without a method out of the (translated) mixin and names them; empty, with the mixin unchanged, when it has none or must stay whole. */
    static List<String> take(ClassNode mixin, Hierarchy hierarchy) {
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
            if (has(m.visibleAnnotations, m.invisibleAnnotations, OVERWRITE) || has(m.visibleAnnotations, m.invisibleAnnotations, GROUP) || required(m)) return List.of();
            out.add(m);
        }
        if (out.isEmpty() || !stays || !new MixinHooksLeftOut(mixin).standsWithout(out)) return List.of();
        List<String> names = new ArrayList<>();
        for (MethodNode m : out) names.add(m.name + " (" + LegacyMixinConfigs.missingTarget(m, target) + ")");
        mixin.methods.removeAll(out);
        return names;
    }

    private boolean standsWithout(List<MethodNode> out) {
        // what only the hooks left out run goes with them; a helper the rest calls too counts on both sides
        Set<MethodNode> rest = new HashSet<>();
        for (MethodNode m : mixin.methods) if (!out.contains(m) && !m.name.startsWith("<") && ((m.access & Opcodes.ACC_PRIVATE) == 0 || LegacyMixinConfigs.changes(m))) rest.add(m);
        rest = reached(rest);
        Set<MethodNode> gone = reached(new HashSet<>(out));
        for (MethodNode m : out) if (rest.contains(m)) return false;
        Set<String> restReads = new HashSet<>(), goneWrites = new HashSet<>(), goneShares = new HashSet<>();
        fields(rest, restReads, null, null);
        fields(gone, null, goneWrites, goneShares);
        for (String f : restReads) if (goneWrites.contains(f) || goneShares.contains(f)) return false;
        for (MethodNode m : out) {
            Map<String, Integer> open = new java.util.HashMap<>();
            for (MethodNode r : reached(new HashSet<>(Set.of(m)))) {
                for (var insn : r.instructions) {
                    if (!(insn instanceof MethodInsnNode call)) continue;
                    if (PAIRS.containsKey(call.name)) open.merge(call.name, 1, Integer::sum);
                    for (var p : PAIRS.entrySet()) if (p.getValue().equals(call.name)) open.merge(p.getKey(), -1, Integer::sum);
                }
            }
            for (int n : open.values()) if (n != 0) return false;
        }
        return true;
    }

    /** The methods and every method of the mixin their code runs. */
    private Set<MethodNode> reached(Set<MethodNode> from) {
        Set<MethodNode> seen = new HashSet<>(from);
        var todo = new java.util.ArrayDeque<>(from);
        while (!todo.isEmpty()) {
            for (var insn : todo.poll().instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(mixin.name)) add(call.name + call.desc, seen, todo);
                else if (insn instanceof InvokeDynamicInsnNode dynamic) {
                    for (Object arg : dynamic.bsmArgs) if (arg instanceof Handle h && h.getOwner().equals(mixin.name)) add(h.getName() + h.getDesc(), seen, todo);
                }
            }
        }
        return seen;
    }

    private void add(String key, Set<MethodNode> seen, java.util.Deque<MethodNode> todo) {
        for (MethodNode m : mixin.methods) if ((m.name + m.desc).equals(key) && seen.add(m)) todo.add(m);
    }

    /** The mixin's own fields the code reads, writes, and those that hold an object it uses. */
    private void fields(Set<MethodNode> code, Set<String> reads, Set<String> writes, Set<String> objects) {
        for (MethodNode m : code) {
            for (var insn : m.instructions) {
                if (!(insn instanceof FieldInsnNode f) || !f.owner.equals(mixin.name) || shadowed.contains(f.name)) continue;
                boolean read = f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.GETSTATIC;
                if (read && reads != null) reads.add(f.name);
                if (!read && writes != null) writes.add(f.name);
                int sort = Type.getType(f.desc).getSort();
                if (objects != null && (sort == Type.OBJECT || sort == Type.ARRAY) && !f.desc.equals("Ljava/lang/String;")) objects.add(f.name);
            }
        }
    }

    private static boolean required(MethodNode m) {
        for (List<AnnotationNode> list : lists(m.visibleAnnotations, m.invisibleAnnotations)) {
            for (AnnotationNode a : list) {
                if (a.values == null || !LegacyMixinConfigs.injector(a.desc)) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) if ("require".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer n && n > 0) return true;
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
