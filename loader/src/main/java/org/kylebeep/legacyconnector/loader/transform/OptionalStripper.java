package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * FML's {@code @Optional} soft dependencies (legacy ModAPITransformer): an {@code @Optional.Interface} is removed from
 * the class, and an {@code @Optional.Method} removed entirely, when the named mod is not loaded. Without this, a mod
 * implementing e.g. an IC2 interface fails with NoClassDefFoundError when IC2 is absent. An interface that cannot be
 * found anywhere is removed even if its mod id is present, since it could never load; so is any other interface that
 * cannot be found (an absent mod's API). One that only the hosted release of another version holds stays: the class gets methods of that
 * release's shape ({@link CrossVersionCalls}).
 */
public final class OptionalStripper {
    private OptionalStripper() {}

    /** @param present legacy mod ids loaded alongside (case-insensitive) */
    public static int apply(ClassNode node, String shimPrefix, Set<String> present, Hierarchy hierarchy) {
        return apply(node, shimPrefix, present, hierarchy, null, name -> false);
    }

    /** @param removedMethods receives {@code owner.nameDesc} of each removed {@code @Optional.Method} (callers guard them with isModLoaded); may be null
     *  @param elsewhere whether another legacy version's jar holds a class, linked across versions */
    public static int apply(ClassNode node, String shimPrefix, Set<String> present, Hierarchy hierarchy, Set<String> removedMethods,
            java.util.function.Predicate<String> elsewhere) {
        // FML moved from cpw.mods.fml (1.7.10) to net.minecraftforge.fml (1.8 and later).
        String base = "L" + shimPrefix + ("legacyconnector/v1_12_2/".equals(shimPrefix) ? "net/minecraftforge/fml/common/Optional$" : "cpw/mods/fml/common/Optional$");
        int stripped = 0;
        List<AnnotationNode> annotations = all(node.visibleAnnotations, node.invisibleAnnotations);
        List<String> removeIfaces = new ArrayList<>(), withReferences = new ArrayList<>();
        for (AnnotationNode a : annotations) {
            if (a.desc.equals(base + "Interface;")) {
                check(a, present, hierarchy, removeIfaces, withReferences, elsewhere);
            } else if (a.desc.equals(base + "InterfaceList;")) {
                Object v = value(a, "value");
                if (v instanceof List<?> list) for (Object o : list) if (o instanceof AnnotationNode inner) check(inner, present, hierarchy, removeIfaces, withReferences, elsewhere);
            }
        }
        // Interfaces that exist nowhere (an absent mod's API, implemented without @Optional because the mod relied on
        // its own coremod - e.g. DragonAPI's @Strippable - to remove them) would make the class fail to load.
        for (String iface : node.interfaces) {
            if (hierarchy.isAbsent(iface)) removeIfaces.add(iface);
        }
        for (String iface : removeIfaces) {
            if (node.interfaces.remove(iface)) {
                stripped++;
                // members of the removed interface now look missing on this class; the callers guard them
                if (removedMethods != null) removedMethods.add(node.name + ".<interface>");
                // striprefs: FML took every method out whose signature has the interface's name in it
                if (withReferences.contains(iface)) {
                    for (var it = node.methods.iterator(); it.hasNext(); ) {
                        MethodNode m = it.next();
                        if (!m.desc.contains(iface)) continue;
                        it.remove();
                        if (removedMethods != null) removedMethods.add(node.name + "." + m.name + m.desc);
                        stripped++;
                    }
                }
            }
        }
        for (var it = node.methods.iterator(); it.hasNext(); ) {
            MethodNode m = it.next();
            for (AnnotationNode a : all(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (a.desc.equals(base + "Method;") && !isPresent(value(a, "modid"), present)) {
                    it.remove();
                    if (removedMethods != null) removedMethods.add(node.name + "." + m.name + m.desc);
                    stripped++;
                    break;
                }
            }
        }
        return stripped;
    }

    /**
     * Methods whose signature names a class that exists nowhere (an absent mod's API: {@code overridePipeConnection(IPipeTile.PipeType, ...)}
     * left behind when that API's interface was stripped, or kept by a mod that relied on its own coremod to remove it) and that no code of the
     * mod set calls. They could never be called (no caller can hold such an argument or use such a result), but they make any reflection over the
     * class ({@code getMethods}, {@code getDeclaredMethods}, used by other mods, capability scans and tooltips) throw NoClassDefFoundError, as
     * FML's own stripping would have removed them in 1.7.10. Returns the number removed.
     */
    public static int stripAbsentSignatures(java.util.Collection<ClassNode> nodes, Hierarchy hierarchy) {
        java.util.Set<String> called = new java.util.HashSet<>();
        for (ClassNode node : nodes) called(node, called);
        java.util.Map<String, Boolean> answers = new java.util.HashMap<>();
        java.util.function.Predicate<String> absent = name -> answers.computeIfAbsent(name, hierarchy::isAbsent);
        int removed = 0;
        for (ClassNode node : nodes) {
            for (var it = node.methods.iterator(); it.hasNext(); ) {
                if (!strips(it.next(), called, absent)) continue;
                it.remove();
                removed++;
            }
        }
        return removed;
    }

    /** Adds the methods ({@code nameDesc}) the code of {@code node} calls, itself or through a method handle. */
    static void called(ClassNode node, Set<String> into) {
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (var insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode mi) into.add(mi.name + mi.desc);
                else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy && indy.bsmArgs != null) {
                    for (Object arg : indy.bsmArgs) if (arg instanceof org.objectweb.asm.Handle h) into.add(h.getName() + h.getDesc());
                }
            }
        }
    }

    /**
     * The decision of {@link #stripAbsentSignatures} for one method; {@link StrippedAhead} asks the same one before the jar is translated.
     *
     * @param called what the jar's code calls ({@link #called})
     * @param absent whether a class exists nowhere ({@link Hierarchy#isAbsent})
     */
    static boolean strips(MethodNode m, Set<String> called, java.util.function.Predicate<String> absent) {
        return !m.name.startsWith("<") && !called.contains(m.name + m.desc) && namesAbsent(m.desc, absent);
    }

    static boolean namesAbsent(String desc, java.util.function.Predicate<String> absent) {
        org.objectweb.asm.Type t = org.objectweb.asm.Type.getMethodType(desc);
        if (absentType(t.getReturnType(), absent)) return true;
        for (org.objectweb.asm.Type a : t.getArgumentTypes()) if (absentType(a, absent)) return true;
        return false;
    }

    private static boolean absentType(org.objectweb.asm.Type t, java.util.function.Predicate<String> absent) {
        if (t.getSort() == org.objectweb.asm.Type.ARRAY) t = t.getElementType();
        return t.getSort() == org.objectweb.asm.Type.OBJECT && absent.test(t.getInternalName());
    }

    private static void check(AnnotationNode a, Set<String> present, Hierarchy hierarchy, List<String> remove, List<String> withReferences,
            java.util.function.Predicate<String> elsewhere) {
        Object iface = value(a, "iface");
        if (!(iface instanceof String name)) return;
        // The iface string was already relocated if it named a Minecraft/Forge class.
        String internal = name.replace('.', '/');
        if (!isPresent(value(a, "modid"), present) || hierarchy.find(internal) == null && !elsewhere.test(internal)) {
            remove.add(internal);
            if (Boolean.TRUE.equals(value(a, "striprefs"))) withReferences.add(internal);
        }
    }

    private static boolean isPresent(Object modid, Set<String> present) {
        return modid instanceof String s && present.contains(s.toLowerCase(java.util.Locale.ROOT));
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static List<AnnotationNode> all(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) out.addAll(a);
        if (b != null) out.addAll(b);
        return out;
    }
}
