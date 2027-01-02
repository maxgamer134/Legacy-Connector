package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A mixin class that mentions a class which will not exist at run time (its handler's parameter or a call in it, a helper, a field, a lambda, an annotation's
 * class value: seen with a mod built against a library API generation the native 1.21.1 build of that library no longer has) makes Mixin throw
 * {@code MixinPreProcessorException} while it prepares the target class, and the whole game stops with no mod named. Each member that cannot link is removed
 * (with everything in the class that uses it); a class whose superclass, interfaces or constructor cannot link is dropped as a whole. Only references that are
 * PROVEN missing count: the class sits in a package of a library jar that is installed natively and the jar does not hold it (see
 * {@link NativeClasses1201#presence}), or, when the whole mod set is known, no jar of the game holds it at all ({@link #absent}: the old Flywheel's
 * {@code com.jozufozu} classes beside Create 6). The second kind counts where Mixin looks the class up and refuses the mixin: the owner of a called or
 * accessed member, a superclass or interface, the type of a field, a class in a method's signature (#942). In other places of a method's code it does not: a
 * handler may name an optional mod's class behind a check (an {@code instanceof}), and runs without it. A class nobody can judge stays.
 */
final class MixinMissingRefs1201 {
    private MixinMissingRefs1201() {}

    /** Names the library classes that are proven missing at run time (the default judge: the native mod jars of the mods folder). */
    static boolean provenMissing(String internalName, Predicate<String> known) {
        if (internalName.startsWith("java/") || internalName.startsWith("net/minecraft/") || internalName.startsWith("net/neoforged/")
                || internalName.startsWith("net/minecraftforge/") || internalName.startsWith("legacyconnector/") || internalName.startsWith("org/spongepowered/")) return false;
        return !known.test(internalName) && Boolean.FALSE.equals(NativeClasses1201.presence(internalName));
    }

    /** Whether no jar of the game holds the class; {@code known} answers for every legacy jar of the game. */
    static boolean absent(String internalName, Predicate<String> known) {
        return !known.test(internalName) && NativeClasses1201.presence(internalName) == null && NativeClasses1201.nowhere(internalName);
    }

    /**
     * @param missing says whether a class name is proven missing
     * @return the number of members removed; whole-class drops are added to {@code st.droppedClasses}
     */
    static int apply(List<ClassNode> nodes, Predicate<String> missing, Mixin1201.Stats st) {
        return apply(nodes, missing, n -> false, st);
    }

    /** @param absent says whether a class is in no jar of the game ({@link #absent}): asked for the owners of called and accessed members only */
    static int apply(List<ClassNode> nodes, Predicate<String> missing, Predicate<String> absent, Mixin1201.Stats st) {
        int total = 0;
        for (ClassNode node : nodes) {
            if (!Mixin1201.isMixin(node) || st.droppedClasses.contains(node.name)) continue;
            total += one(node, missing, absent, st);
        }
        return total;
    }

    private static int one(ClassNode node, Predicate<String> missing, Predicate<String> absent, Mixin1201.Stats st) {
        Set<String> cache = new HashSet<>();
        Predicate<String> miss = n -> {
            if (cache.contains(n)) return true;
            if (!missing.test(n)) return false;
            cache.add(n);
            return true;
        };
        // every target proven missing (a 1.19.2 fix mod's mixin into internals the native library no longer has: Mixin only warns about the target, but
        // another mixin naming this one makes it look the target up while remapping descriptors, and ClassMetadataNotFoundException fails the class it
        // was applying to): out of the config, a plain class from here on
        List<String> targets = Mixin1201.targetsOf(node);
        if (!targets.isEmpty() && targets.stream().allMatch(miss)) {
            drop(node, st, "its target " + targets.get(0).replace('/', '.') + " does not exist at run time");
            return 0;
        }
        String witness = null;
        Predicate<String> shape = miss.or(absent);
        if (node.superName != null && shape.test(node.superName)) witness = node.superName;
        if (witness == null && node.interfaces != null) for (String i : node.interfaces) if (shape.test(i)) witness = i;
        if (witness != null) {
            drop(node, st, "its superclass or interface " + witness.replace('/', '.') + " does not exist at run time");
            return 0;
        }
        List<String> bad = new ArrayList<>();
        Set<String> badFields = new HashSet<>(), badMethods = new HashSet<>();
        java.util.Map<String, String> why = new java.util.HashMap<>();
        for (FieldNode f : node.fields) {
            String w = firstMissing(f.desc, f.visibleAnnotations, f.invisibleAnnotations, miss, shape);
            if (w != null) {
                badFields.add(f.name + ":" + f.desc);
                why.put("f " + f.name, w);
            }
        }
        for (MethodNode m : node.methods) {
            String w = methodMissing(m, miss, miss.or(absent));
            if (w != null) {
                badMethods.add(m.name + m.desc);
                why.put(m.name + m.desc, w);
            }
        }
        // whatever uses a removed member of the class cannot stay either
        boolean grew = true;
        while (grew) {
            grew = false;
            for (MethodNode m : node.methods) {
                if (badMethods.contains(m.name + m.desc)) continue;
                String via = usesBad(node, m, badFields, badMethods);
                if (via != null) {
                    badMethods.add(m.name + m.desc);
                    why.put(m.name + m.desc, "it uses " + via + ", which references a missing class");
                    grew = true;
                }
            }
        }
        if (badMethods.isEmpty() && badFields.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            if ((m.name.equals("<init>") || m.name.equals("<clinit>")) && badMethods.contains(m.name + m.desc)) {
                drop(node, st, "its " + m.name + " " + why.get(m.name + m.desc));
                return 0;
            }
        }
        int removed = 0;
        for (var it = node.methods.iterator(); it.hasNext(); ) {
            MethodNode m = it.next();
            if (!badMethods.contains(m.name + m.desc)) continue;
            it.remove();
            removed++;
            String line = "Mixin " + node.name + ": " + m.name + m.desc + " removed: " + why.get(m.name + m.desc) + " (a call of it fails; the rest of the mixin applies)";
            st.repair.notes.add(line);
            st.refDropped.add(line);
        }
        for (var it = node.fields.iterator(); it.hasNext(); ) {
            FieldNode f = it.next();
            if (!badFields.contains(f.name + ":" + f.desc)) continue;
            it.remove();
            removed++;
            String line = "Mixin " + node.name + ": field " + f.name + " removed: " + why.get("f " + f.name);
            st.repair.notes.add(line);
            st.refDropped.add(line);
        }
        return removed;
    }

    private static void drop(ClassNode node, Mixin1201.Stats st, String reason) {
        st.dropped.add(node.name + " (" + reason + ")");
        st.refDropped.add("Mixin " + node.name + " dropped: " + reason);
        st.droppedClasses.add(node.name);
        Mixin1201.stripMixinMarker(node);
    }

    private static String usesBad(ClassNode node, MethodNode m, Set<String> badFields, Set<String> badMethods) {
        if (m.instructions == null) return null;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof FieldInsnNode f && f.owner.equals(node.name) && badFields.contains(f.name + ":" + f.desc)) return "field " + f.name;
            if (in instanceof MethodInsnNode c && c.owner.equals(node.name) && badMethods.contains(c.name + c.desc)) return c.name;
            if (in instanceof InvokeDynamicInsnNode d) {
                if (d.bsm != null && handleBad(node, d.bsm, badMethods)) return d.bsm.getName();
                for (Object a : d.bsmArgs) if (a instanceof Handle h && handleBad(node, h, badMethods)) return h.getName();
            }
        }
        return null;
    }

    private static boolean handleBad(ClassNode node, Handle h, Set<String> badMethods) {
        return h.getOwner().equals(node.name) && badMethods.contains(h.getName() + h.getDesc());
    }

    /** The first missing class a method mentions in its descriptor, annotations or code, or a sentence for the report; null when it links. */
    private static String methodMissing(MethodNode m, Predicate<String> miss, Predicate<String> missOwner) {
        String[] found = {null};
        Consumer<String> visit = n -> {
            if (found[0] == null && n != null && miss.test(n)) found[0] = n;
        };
        Consumer<String> owner = n -> {
            if (found[0] == null && n != null && missOwner.test(n)) found[0] = n;
        };
        descTypes(m.desc, owner);
        if (m.exceptions != null) m.exceptions.forEach(visit);
        annotations(m.visibleAnnotations, visit);
        annotations(m.invisibleAnnotations, visit);
        if (m.visibleParameterAnnotations != null) for (List<AnnotationNode> l : m.visibleParameterAnnotations) annotations(l, visit);
        if (m.invisibleParameterAnnotations != null) for (List<AnnotationNode> l : m.invisibleParameterAnnotations) annotations(l, visit);
        if (m.instructions != null) {
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof TypeInsnNode t) visit.accept(arrayElement(t.desc));
                else if (in instanceof FieldInsnNode f) {
                    owner.accept(f.owner);
                    descTypes(f.desc, visit);
                } else if (in instanceof MethodInsnNode c) {
                    owner.accept(arrayElement(c.owner));
                    descTypes(c.desc, visit);
                } else if (in instanceof MultiANewArrayInsnNode a) descTypes(a.desc, visit);
                else if (in instanceof LdcInsnNode l && l.cst instanceof Type t) typeOf(t, visit);
                else if (in instanceof InvokeDynamicInsnNode d) {
                    descTypes(d.desc, visit);
                    handle(d.bsm, owner, visit);
                    for (Object a : d.bsmArgs) {
                        if (a instanceof Handle h) handle(h, owner, visit);
                        else if (a instanceof Type t) typeOf(t, visit);
                    }
                }
            }
        }
        if (m.tryCatchBlocks != null) for (TryCatchBlockNode t : m.tryCatchBlocks) visit.accept(t.type);
        return found[0] == null ? null : "it references " + found[0].replace('/', '.') + ", which does not exist at run time";
    }

    private static String firstMissing(String desc, List<AnnotationNode> a, List<AnnotationNode> b, Predicate<String> miss, Predicate<String> missType) {
        String[] found = {null};
        Consumer<String> visit = n -> {
            if (found[0] == null && n != null && miss.test(n)) found[0] = n;
        };
        descTypes(desc, n -> {
            if (found[0] == null && n != null && missType.test(n)) found[0] = n;
        });
        annotations(a, visit);
        annotations(b, visit);
        return found[0] == null ? null : "its type or annotation references " + found[0].replace('/', '.') + ", which does not exist at run time";
    }

    private static String arrayElement(String n) {
        if (n == null || n.isEmpty() || n.charAt(0) != '[') return n;
        Type t = Type.getType(n);
        return t.getElementType().getSort() == Type.OBJECT ? t.getElementType().getInternalName() : null;
    }

    private static void handle(Handle h, Consumer<String> owner, Consumer<String> visit) {
        if (h == null) return;
        owner.accept(arrayElement(h.getOwner()));
        descTypes(h.getDesc(), visit);
    }

    private static void typeOf(Type t, Consumer<String> visit) {
        switch (t.getSort()) {
            case Type.OBJECT -> visit.accept(t.getInternalName());
            case Type.ARRAY -> typeOf(t.getElementType(), visit);
            case Type.METHOD -> descTypes(t.getDescriptor(), visit);
            default -> { }
        }
    }

    private static void descTypes(String desc, Consumer<String> visit) {
        if (desc == null || desc.isEmpty()) return;
        Type t = Type.getType(desc);
        if (t.getSort() == Type.METHOD) {
            typeOf(t.getReturnType(), visit);
            for (Type a : t.getArgumentTypes()) typeOf(a, visit);
        } else typeOf(t, visit);
    }

    private static void annotations(List<AnnotationNode> list, Consumer<String> visit) {
        if (list == null) return;
        for (AnnotationNode a : list) {
            descTypes(a.desc, visit);
            annotationValues(a.values, visit);
        }
    }

    private static void annotationValues(List<Object> values, Consumer<String> visit) {
        if (values == null) return;
        for (int i = 1; i < values.size(); i += 2) value(values.get(i), visit);
    }

    private static void value(Object v, Consumer<String> visit) {
        if (v instanceof Type t) typeOf(t, visit);
        else if (v instanceof String[] e && e.length > 0) descTypes(e[0], visit); // enum: descriptor, name
        else if (v instanceof AnnotationNode an) {
            descTypes(an.desc, visit);
            annotationValues(an.values, visit);
        } else if (v instanceof List<?> l) for (Object o : l) value(o, visit);
    }
}
