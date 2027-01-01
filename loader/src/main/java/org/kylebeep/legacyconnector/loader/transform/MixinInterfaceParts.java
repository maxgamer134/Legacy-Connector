package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
 * The part of a mixin on a legacy API class that only adds something: the mod's own interfaces and the methods and fields behind them. The
 * changes such a mixin makes to the game's code are not applied when the API class has other code (1.7.10: all but those {@link MixinsInPlace1710}
 * picks; 1.12.2: when a member the mixin needs is absent), but the mod's code casts every object of the class to the interface, so without that part each cast throws a
 * ClassCastException. {@link #reduce} takes the {@code @Overwrite}s and injectors out of the mixin class and leaves the interfaces whose every
 * method the rest of the mixin, or the API class itself, implements. A method the API class declares is never replaced. The mixin's overrides of
 * methods the API class only inherits, which run the inherited code too, add something as well and stay (the timers behind an interface's getters).
 */
final class MixinInterfaceParts {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String IMPLEMENTS = "Lorg/spongepowered/asm/mixin/Implements;";

    /** What a lane knows of the classes its mixins name. */
    interface Classes {
        /** The class a mixin targets, with its own members, when it is one the lane may reduce mixins on; null otherwise. */
        ClassInfo target(String name);

        /** Any class or interface whose own methods are all known; null otherwise. */
        ClassInfo find(String name);

        /** Whether the target, or a class above it, has the field a mixin shadows. */
        boolean hasField(ClassInfo target, String name, String desc);
    }

    private final ClassNode mixin;
    private final Classes hierarchy;
    private final List<ClassInfo> targets;
    private final Map<String, MethodNode> own = new HashMap<>();
    /** The interface looked at now. */
    private String adding;
    /** The mixin's own methods the reduced class keeps. */
    private Set<String> kept = new LinkedHashSet<>();
    /** Uses of the target's members through the mixin class (shadows, overwrites that are left out), to be made on the target class itself. */
    private Map<org.objectweb.asm.tree.AbstractInsnNode, String> onTarget = new java.util.LinkedHashMap<>();

    private MixinInterfaceParts(ClassNode mixin, Classes hierarchy, List<ClassInfo> targets) {
        this.mixin = mixin;
        this.hierarchy = hierarchy;
        this.targets = targets;
        for (MethodNode m : mixin.methods) own.put(m.name + m.desc, m);
    }

    /** Reduces the (translated) mixin class in place; false, with the class unchanged, when it adds no interface that can be kept. */
    static boolean reduce(ClassNode mixin, Hierarchy hierarchy) {
        return reduce(mixin, hierarchy, Set.of());
    }

    /** As above; of {@code changes}, methods of the mixin that change the class, those stay whose code finds all it uses. */
    static boolean reduce(ClassNode mixin, Hierarchy hierarchy, Set<MethodNode> changes) {
        return reduce(mixin, new Classes() {
            @Override
            public ClassInfo target(String name) {
                return hierarchy.isShim(name) ? hierarchy.find(name) : null;
            }

            @Override
            public ClassInfo find(String name) {
                return hierarchy.find(name);
            }

            @Override
            public boolean hasField(ClassInfo target, String name, String desc) {
                return target.hasFieldNamed(name);
            }
        }, changes);
    }

    static boolean reduce(ClassNode mixin, Classes hierarchy) {
        return reduce(mixin, hierarchy, Set.of());
    }

    private static boolean reduce(ClassNode mixin, Classes hierarchy, Set<MethodNode> changes) {
        if ((mixin.access & Opcodes.ACC_INTERFACE) != 0 || mixin.interfaces.isEmpty() && changes.isEmpty() || has(mixin.visibleAnnotations, mixin.invisibleAnnotations, IMPLEMENTS)) return false;
        List<ClassInfo> targets = new ArrayList<>();
        for (String t : targets(mixin)) {
            ClassInfo info = hierarchy.target(t);
            if (info == null || (info.access & Opcodes.ACC_INTERFACE) != 0) return false;
            targets.add(info);
        }
        if (targets.isEmpty()) return false;
        MixinInterfaceParts parts = new MixinInterfaceParts(mixin, hierarchy, targets);
        return parts.superFits() && parts.run(changes);
    }

    private boolean run(Set<MethodNode> changes) {
        // the field initialisers are merged whatever else is kept
        for (MethodNode m : mixin.methods) if (m.name.startsWith("<") && !fits(m)) return false;
        List<String> interfaces = new ArrayList<>();
        for (String i : mixin.interfaces) {
            Set<String> keptBefore = new LinkedHashSet<>(kept);
            Map<org.objectweb.asm.tree.AbstractInsnNode, String> onTargetBefore = new java.util.LinkedHashMap<>(onTarget);
            Set<String> methods = new LinkedHashSet<>();
            adding = i;
            if (abstractMethods(i, methods, new HashSet<>()) && methods.stream().allMatch(this::implemented)) {
                interfaces.add(i);
            } else {
                kept = keptBefore;
                onTarget = onTargetBefore;
            }
        }
        adding = null;
        boolean changing = false;
        for (MethodNode m : changes) changing |= keepIfFits(m);
        if (interfaces.isEmpty() && !changing) return false;
        for (MethodNode m : mixin.methods) if (extendsInherited(m)) keepIfFits(m);
        mixin.interfaces = interfaces;
        mixin.methods.removeIf(m -> !m.name.startsWith("<") && !kept.contains(m.name + m.desc));
        onTarget.forEach((insn, name) -> {
            if (insn instanceof MethodInsnNode call) {
                call.owner = targets.get(0).name;
                call.name = name;
            } else if (insn instanceof FieldInsnNode f) {
                f.owner = targets.get(0).name;
                f.name = name;
            }
        });
        mixin.fields.removeIf(f -> has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW));
        return true;
    }

    /** An interface method of the reduced class: the target's own, the mixin's, or one the target inherits. */
    private boolean implemented(String key) {
        boolean all = true;
        for (ClassInfo t : targets) {
            Integer access = t.methods.get(key);
            if (access == null) all = false;
            // the mixin's copy would replace the target's method
            else if ((access & Opcodes.ACC_PUBLIC) == 0 || (access & Opcodes.ACC_STATIC) != 0) return false;
        }
        if (all) return true;
        MethodNode m = own.get(key);
        if (m != null && adds(m)) return targets.stream().noneMatch(t -> t.methods.containsKey(key)) && keep(m);
        // a method the mod itself left without code (no name of the game's holds a $): the original class had none either, so only its callers fail
        if (m == null && key.substring(0, key.indexOf('(')).indexOf('$') >= 0) return true;
        return targetHas(key, true);
    }

    /** A plain method of the mixin that overrides one the targets inherit, and calls it. */
    private boolean extendsInherited(MethodNode m) {
        String key = m.name + m.desc;
        if (m.name.startsWith("<") || kept.contains(key) || !adds(m) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) return false;
        boolean callsIt = false;
        for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESPECIAL && c.owner.equals(mixin.superName) && c.name.equals(m.name) && c.desc.equals(m.desc)) callsIt = true;
        }
        if (!callsIt) return false;
        for (ClassInfo t : targets) {
            if (t.methods.containsKey(key)) return false;
            Integer access = null;
            Set<String> seen = new HashSet<>();
            for (ClassInfo c = t; c != null && access == null && seen.add(c.name); c = c.superName == null ? null : hierarchy.find(c.superName)) access = c.methods.get(key);
            if (access == null || (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT)) != 0) return false;
        }
        return true;
    }

    /** Keeps the method and what it uses, or, where something is missing, nothing of it. */
    private boolean keepIfFits(MethodNode m) {
        Set<String> keptBefore = new LinkedHashSet<>(kept);
        Map<org.objectweb.asm.tree.AbstractInsnNode, String> onTargetBefore = new java.util.LinkedHashMap<>(onTarget);
        adding = null;
        if (keep(m)) return true;
        kept = keptBefore;
        onTarget = onTargetBefore;
        return false;
    }

    private boolean keep(MethodNode m) {
        String key = m.name + m.desc;
        return !kept.add(key) || fits(m);
    }

    /** Whether every member of the mixin or its target the code uses is there once the mixin is reduced; keeps the mixin's own ones. */
    private boolean fits(MethodNode m) {
        for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.equals(mixin.name)) {
                if (!call.name.startsWith("<") && !uses(call.name, call.desc, call)) return false;
            } else if (insn instanceof FieldInsnNode f) {
                if (f.owner.equals(mixin.name) && !usesField(f.name, f)) return false;
            } else if (insn instanceof InvokeDynamicInsnNode dynamic) {
                for (Object arg : dynamic.bsmArgs) {
                    if (!(arg instanceof Handle h) || !h.getOwner().equals(mixin.name)) continue;
                    if (h.getTag() <= Opcodes.H_PUTSTATIC ? !usesField(h.getName(), null) : !uses(h.getName(), h.getDesc(), null)) return false;
                }
            }
        }
        return true;
    }

    private boolean uses(String name, String desc, MethodInsnNode call) {
        MethodNode m = own.get(name + desc);
        if (m != null && adds(m)) {
            boolean unique = (m.access & Opcodes.ACC_PRIVATE) != 0 || has(m.visibleAnnotations, m.invisibleAnnotations, UNIQUE);
            if (unique || targets.stream().noneMatch(t -> t.methods.containsKey(name + desc))) return keep(m);
        }
        // a method with code of the interface itself: the class has it with the interface
        if (m == null && call != null && inherits(adding, name + desc, new HashSet<>())) return true;
        return onTarget(name, call) && targetHas(plain(name) + desc, false);
    }

    /** Whether {@code type}, or an interface it extends, has the instance method with code. */
    private boolean inherits(String type, String key, Set<String> seen) {
        ClassInfo info = type == null || !seen.add(type) ? null : hierarchy.find(type);
        if (info == null) return false;
        Integer access = info.methods.get(key);
        if (access != null) return (access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == Opcodes.ACC_PUBLIC;
        for (String i : info.interfaces) if (inherits(i, key, seen)) return true;
        return false;
    }

    private boolean usesField(String name, FieldInsnNode access) {
        for (var f : mixin.fields) {
            if (f.name.equals(name) && has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW)) return onTarget(name, access) && hierarchy.hasField(targets.get(0), plain(name), f.desc);
        }
        return true;
    }

    /** Several targets have no one class to name, and a method handle is not rewritten: such a mixin stays out. */
    private boolean onTarget(String name, org.objectweb.asm.tree.AbstractInsnNode insn) {
        if (insn == null || targets.size() != 1) return false;
        onTarget.put(insn, plain(name));
        return true;
    }

    /** Mixin's default prefix for a shadow that would clash with a member of the mixin. */
    private static String plain(String name) {
        return name.startsWith("shadow$") ? name.substring("shadow$".length()) : name;
    }

    private boolean targetHas(String key, boolean asInterfaceMethod) {
        for (ClassInfo t : targets) {
            Integer access = null;
            Set<String> seen = new HashSet<>();
            for (ClassInfo c = t; c != null && access == null && seen.add(c.name); c = c.superName == null ? null : hierarchy.find(c.superName)) access = c.methods.get(key);
            if (access == null || asInterfaceMethod && (access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != Opcodes.ACC_PUBLIC) return false;
        }
        return true;
    }

    /** Collects the methods an implementor must have; false when an interface of the chain is not known. */
    private boolean abstractMethods(String name, Set<String> out, Set<String> seen) {
        if (!seen.add(name)) return true;
        ClassInfo info = hierarchy.find(name);
        if (info == null || (info.access & Opcodes.ACC_INTERFACE) == 0) return false;
        info.methods.forEach((key, access) -> {
            if ((access & Opcodes.ACC_ABSTRACT) != 0) out.add(key);
        });
        for (String i : info.interfaces) if (!abstractMethods(i, out, seen)) return false;
        return true;
    }

    /** Mixin takes a mixin's superclass only when it is a superclass of the target. */
    private boolean superFits() {
        if (mixin.superName == null || mixin.superName.equals("java/lang/Object")) return true;
        for (ClassInfo t : targets) {
            boolean found = false;
            Set<String> seen = new HashSet<>();
            for (String s = t.superName; s != null && !found && seen.add(s); ) {
                found = s.equals(mixin.superName);
                ClassInfo info = hierarchy.find(s);
                s = info == null ? null : info.superName;
            }
            if (!found) return false;
        }
        return true;
    }

    /** A method with code of the mixin's own that changes nothing of the target. */
    private static boolean adds(MethodNode m) {
        if ((m.access & Opcodes.ACC_ABSTRACT) != 0) return false;
        for (List<AnnotationNode> list : lists(m.visibleAnnotations, m.invisibleAnnotations)) {
            for (AnnotationNode a : list) {
                if (a.desc.equals(SHADOW) || a.desc.equals(OVERWRITE) || a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/")
                        || a.desc.startsWith("Lorg/spongepowered/asm/mixin/gen/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) return false;
            }
        }
        return true;
    }

    static List<String> targets(ClassNode mixin) {
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> list : lists(mixin.visibleAnnotations, mixin.invisibleAnnotations)) {
            for (AnnotationNode a : list) {
                if (!a.desc.equals(MIXIN) || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if (!("value".equals(a.values.get(i)) || "targets".equals(a.values.get(i))) || !(a.values.get(i + 1) instanceof List<?> names)) continue;
                    for (Object o : names) out.add(o instanceof Type t ? t.getInternalName() : String.valueOf(o).replace('.', '/'));
                }
            }
        }
        return out;
    }

    private static List<List<AnnotationNode>> lists(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        return List.of(visible == null ? List.of() : visible, invisible == null ? List.of() : invisible);
    }

    private static boolean has(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        for (List<AnnotationNode> list : lists(visible, invisible)) for (AnnotationNode a : list) if (a.desc.equals(desc)) return true;
        return false;
    }
}
