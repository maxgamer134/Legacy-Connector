package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

/**
 * A check of the data generation classes the translation kept for run-time use ({@link Datagen1201}, {@link RuntimeProviders1201}), on the classes as
 * written: their code must not reach what the pass still took away, and must verify. Runs 45 to 47 each found one more such gap only when the client loaded
 * models (a shell's dropped constructor, a nested class made a shell, a helper whose super class became Object); this finds them in the translation.
 * <ul>
 *   <li>references: a member of a class that is still a shell (of this jar, or of another jar by the mod set's index) other than the members a shell keeps,
 *       and calls of a method the pass emptied; field reads and writes, calls, super calls and {@code NEW};</li>
 *   <li>the bytecode verifier (ASM's {@link Analyzer} with a {@link SimpleVerifier} that answers type questions from the hierarchy of the jar, the other
 *       legacy jars, Minecraft and NeoForge, with shells cut off at Object; an unknown class is assignable to anything, so only proven errors are listed).</li>
 * </ul>
 * Each finding is one report line ({@code Kept-code check: ...}).
 */
final class KeptCheck1201 {
    private KeptCheck1201() {}

    /**
     * @param written   the translated class files of the jar, by class name
     * @param kept      the kept classes (their nested classes are checked too)
     * @param shells    shell classes of this jar, by name, as written
     * @param emptied   methods the pass emptied ({@code owner.name+desc})
     * @param shellElsewhere whether a class of another jar is a shell in its own translation
     */
    static List<String> check(Map<String, byte[]> written, Set<String> kept, Map<String, ClassNode> shells, Set<String> emptied,
                              Predicate<String> shellElsewhere, Mc1201Hierarchy hierarchy) {
        List<String> out = new ArrayList<>();
        if (kept.isEmpty()) return out;
        Verifier verifier = new Verifier(hierarchy, shells, shellElsewhere);
        for (var e : written.entrySet()) {
            String name = e.getKey();
            lambdas(name, e.getValue(), kept, shells.keySet(), shellElsewhere, verifier, out);
            if (!Datagen1201.keptOrNested(name, kept)) continue;
            ClassNode n = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(n, ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                out.add("Kept-code check: " + dots(name) + " cannot be read: " + ex);
                continue;
            }
            for (MethodNode m : n.methods) {
                if (m.instructions == null || m.instructions.size() == 0 || emptied.contains(name + "." + m.name + m.desc)) continue;
                String where = dots(name) + "." + m.name + m.desc;
                for (AbstractInsnNode in : m.instructions) {
                    String gap = gap(in, shells, emptied, shellElsewhere);
                    if (gap != null) out.add("Kept-code check: " + where + " uses " + gap);
                }
                try {
                    new Analyzer<BasicValue>(verifier).analyze(name, m);
                } catch (AnalyzerException ex) {
                    out.add("Kept-code check: " + where + " does not verify: " + ex.getMessage());
                } catch (RuntimeException ex) {
                    // a class the verifier cannot resolve is not proof of an error
                }
            }
        }
        return out;
    }

    /**
     * Lambdas of any class of the jar whose implementation returns a shell or a kept class: the instantiated return type must still be a supertype
     * (LambdaMetafactory checks it when the call site links, which the verifier does not; run 48: Registrate's ProviderType returned a
     * RegistrateItemModelProvider shell as RegistrateProvider).
     */
    private static void lambdas(String name, byte[] data, Set<String> kept, Set<String> shells, Predicate<String> shellElsewhere, Verifier verifier, List<String> out) {
        ClassNode n = new ClassNode();
        try {
            new ClassReader(data).accept(n, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        } catch (RuntimeException ex) {
            return;
        }
        for (MethodNode m : n.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        || d.bsmArgs.length < 3 || !(d.bsmArgs[1] instanceof org.objectweb.asm.Handle impl) || !(d.bsmArgs[2] instanceof Type inst)) continue;
                Type expected = inst.getReturnType();
                Type actual = impl.getTag() == Opcodes.H_NEWINVOKESPECIAL ? Type.getObjectType(impl.getOwner()) : Type.getReturnType(impl.getDesc());
                if (expected.getSort() != Type.OBJECT || actual.getSort() != Type.OBJECT) continue;
                String a = actual.getInternalName();
                boolean involved = shells.contains(a) || shellElsewhere.test(a) || Datagen1201.keptOrNested(a, kept);
                if (!involved || verifier.assignable(expected, actual)) continue;
                out.add("Kept-code check: " + dots(name) + "." + m.name + m.desc + " has a lambda returning " + dots(a) + " as " + dots(expected.getInternalName())
                        + ", which it no longer is");
            }
        }
    }

    private static String gap(AbstractInsnNode in, Map<String, ClassNode> shells, Set<String> emptied, Predicate<String> shellElsewhere) {
        if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) {
            if (shells.containsKey(t.desc)) return null; // judged at the constructor call
            if (shellElsewhere.test(t.desc)) return "NEW of " + dots(t.desc) + ", a shell in its own jar";
            return null;
        }
        if (in instanceof MethodInsnNode mi) {
            if (emptied.contains(mi.owner + "." + mi.name + mi.desc)) return dots(mi.owner) + "." + mi.name + mi.desc + ", emptied as data generation code";
            ClassNode shell = shells.get(mi.owner);
            if (shell != null && !hasMethod(shell, mi.name, mi.desc)) return dots(mi.owner) + "." + mi.name + mi.desc + " of a shell";
            if (shell == null && shellElsewhere.test(mi.owner) && (mi.getOpcode() != Opcodes.INVOKESTATIC))
                return dots(mi.owner) + "." + mi.name + mi.desc + " of a shell in its own jar";
            return null;
        }
        if (in instanceof FieldInsnNode fi) {
            ClassNode shell = shells.get(fi.owner);
            if (shell != null && !hasField(shell, fi.name, fi.desc)) return "field " + dots(fi.owner) + "." + fi.name + " of a shell";
            boolean instance = fi.getOpcode() == Opcodes.GETFIELD || fi.getOpcode() == Opcodes.PUTFIELD;
            if (shell == null && instance && shellElsewhere.test(fi.owner)) return "field " + dots(fi.owner) + "." + fi.name + " of a shell in its own jar";
        }
        return null;
    }

    private static boolean hasMethod(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
        // a static member inherited from the shell's super class (Object, or a class of the jar) is not judged here
        return !name.equals("<init>") && n.superName != null && !n.superName.equals("java/lang/Object");
    }

    private static boolean hasField(ClassNode n, String name, String desc) {
        for (FieldNode f : n.fields) if (f.name.equals(name) && f.desc.equals(desc)) return true;
        return n.superName != null && !n.superName.equals("java/lang/Object");
    }

    private static String dots(String s) {
        return s.replace('/', '.');
    }

    /** Type questions answered from the translation's hierarchy; a shell's only super class is Object; unknown classes never fail a check. */
    private static final class Verifier extends SimpleVerifier {
        private final Mc1201Hierarchy hierarchy;
        private final Map<String, ClassNode> shells;
        private final Predicate<String> shellElsewhere;

        Verifier(Mc1201Hierarchy hierarchy, Map<String, ClassNode> shells, Predicate<String> shellElsewhere) {
            super(ASM9, null, null, null, false);
            this.hierarchy = hierarchy;
            this.shells = shells;
            this.shellElsewhere = shellElsewhere;
        }

        private static final int ASM9 = Opcodes.ASM9;

        @Override
        protected boolean isInterface(Type type) {
            if (type.getSort() != Type.OBJECT) return false;
            Class<?> jdk = jdk(type.getInternalName());
            if (jdk != null) return jdk.isInterface();
            Boolean i = hierarchy.isInterface(type.getInternalName());
            return i != null && i;
        }

        @Override
        protected Type getSuperClass(Type type) {
            if (type.getSort() != Type.OBJECT) return null;
            List<String> s = supers(type.getInternalName());
            return s == null || s.isEmpty() ? Type.getObjectType("java/lang/Object") : Type.getObjectType(s.get(0));
        }

        /** Assignability as the lambda bootstrap sees it: interfaces count too. */
        boolean assignable(Type type, Type other) {
            if (type.equals(other) || type.getInternalName().equals("java/lang/Object")) return true;
            Boolean r = reaches(other.getInternalName(), type.getInternalName(), new java.util.HashSet<>());
            return r == null || r;
        }

        @Override
        protected boolean isAssignableFrom(Type type, Type other) {
            if (type.equals(other)) return true;
            if (type.getSort() == Type.ARRAY || other.getSort() == Type.ARRAY) return true; // arrays: not what this check is for
            if (type.getSort() != Type.OBJECT || other.getSort() != Type.OBJECT) return super.isAssignableFrom(type, other);
            String target = type.getInternalName();
            if (target.equals("java/lang/Object")) return true;
            // the JVM's verifier does not check assignments to interface types
            Class<?> jdkTarget = jdk(target);
            Boolean iface = jdkTarget != null ? Boolean.valueOf(jdkTarget.isInterface()) : hierarchy.isInterface(target);
            if (iface == null || iface) return true;
            Boolean r = reaches(other.getInternalName(), target, new java.util.HashSet<>());
            return r == null || r; // unknown: no proof of an error
        }

        /** TRUE when {@code name} reaches {@code target}, FALSE when its whole known hierarchy does not, null when an unknown class is in the way. */
        private Boolean reaches(String name, String target, Set<String> seen) {
            if (name.equals(target)) return true;
            if (!seen.add(name) || name.equals("java/lang/Object")) return false;
            Class<?> jdk = jdk(name);
            if (jdk != null) {
                Class<?> t = jdk(target);
                return t != null ? t.isAssignableFrom(jdk) : Boolean.FALSE;
            }
            List<String> s = supers(name);
            if (s == null) return null;
            boolean unknown = false;
            for (String x : s) {
                Boolean r = reaches(x, target, seen);
                if (r == null) unknown = true;
                else if (r) return true;
            }
            return unknown ? null : false;
        }

        /** Direct supertypes; a shell of the jar's as written, another jar's shell none (Object); null for a class nothing here knows. */
        private List<String> supers(String name) {
            ClassNode shell = shells.get(name);
            if (shell != null) {
                List<String> s = new ArrayList<>();
                if (shell.superName != null && !shell.superName.equals("java/lang/Object")) s.add(shell.superName);
                if (shell.interfaces != null) s.addAll(shell.interfaces);
                return s;
            }
            if (shellElsewhere.test(name)) return List.of();
            if (name.startsWith("java/")) return null;
            boolean known = hierarchy.knows(name) || NativeClasses1201.info(name) != null;
            if (!known) return null;
            List<String> s = hierarchy.supers(name);
            if (s.isEmpty()) {
                NativeClasses1201.Info info = NativeClasses1201.info(name);
                if (info != null) return info.supers();
            }
            return s;
        }

        private static Class<?> jdk(String name) {
            if (!name.startsWith("java/") && !name.startsWith("javax/")) return null;
            try {
                return Class.forName(name.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                return null;
            }
        }
    }
}
