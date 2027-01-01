package org.kylebeep.legacyconnector.loader.transform;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Undoes JVM Downgrader (jvmdg) on jars built with it.
 *
 * <p>Mods compiled against a newer Java and downgraded to Java 8 with jvmdg call stub classes in place of the newer
 * JDK methods ({@code List.getFirst()} becomes {@code xyz/wagyourtail/jvmdg/j21/stub/java_base/J_U_List.getFirst(List)}).
 * The stubs live in jvmdg's runtime jar, which such a jar expects to be shaded in or installed beside it; without it
 * every stubbed call fails. The game runs on Java 21, where the original methods exist, so each stub call is turned
 * back into the call it replaced: a stub of an instance method takes the receiver first, the operand stack keeps its
 * shape, and no frames change. Stubs without a matching public JDK method (behaviour the host JDK lacks) are left
 * alone.</p>
 */
public final class JvmDowngraderStubs {
    private static final Pattern STUB = Pattern.compile("xyz/wagyourtail/jvmdg/j\\d+/stub/([A-Za-z0-9_]+)/(J(?:_[A-Z])+)_([A-Za-z0-9]+)");
    private static final Map<String, Optional<Target>> RESOLVED = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Class<?>>> CLASSES = new ConcurrentHashMap<>();

    /** {@code widened}: the stub takes and returns an older supertype of the JDK's own types, so only a call may take its place, never a method handle. */
    private record Target(int opcode, String owner, String name, String desc, boolean itf, boolean widened) {}

    private JvmDowngraderStubs() {}

    /** Rewrites the stub calls of one class; returns how many were rewritten. */
    public static int apply(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.startsWith("xyz/wagyourtail/jvmdg/")) {
                    Target target = resolve(call.owner, call.name, call.desc);
                    if (target == null) continue;
                    MethodInsnNode replacement = new MethodInsnNode(target.opcode, target.owner, target.name, target.desc, target.itf);
                    method.instructions.set(call, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof Handle handle && handle.getTag() == Opcodes.H_INVOKESTATIC
                                && handle.getOwner().startsWith("xyz/wagyourtail/jvmdg/")) {
                            Target target = resolve(handle.getOwner(), handle.getName(), handle.getDesc());
                            if (target == null || target.widened) continue;
                            int tag = switch (target.opcode) {
                                case Opcodes.INVOKESTATIC -> Opcodes.H_INVOKESTATIC;
                                case Opcodes.INVOKEINTERFACE -> Opcodes.H_INVOKEINTERFACE;
                                default -> Opcodes.H_INVOKEVIRTUAL;
                            };
                            indy.bsmArgs[i] = new Handle(tag, target.owner, target.name, target.desc, target.itf);
                            count++;
                        }
                    }
                }
            }
        }
        return count + types(node);
    }

    /**
     * What is left are stub classes used as a type: every downgraded record extends {@code J_L_Record}, a switch without a fitting case throws
     * {@code J_L_MatchException}. The JDK class takes their place. A stub class that a static call still names keeps its name: the JDK has no such method.
     */
    private static int types(ClassNode node) {
        java.util.Set<String> kept = new java.util.HashSet<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC) {
                    kept.add(call.owner);
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (Object arg : indy.bsmArgs) if (arg instanceof Handle handle && handle.getTag() == Opcodes.H_INVOKESTATIC) kept.add(handle.getOwner());
                }
            }
        }
        int[] renamed = {0};
        org.objectweb.asm.commons.Remapper toJdk = new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String name) {
                if (!name.startsWith("xyz/wagyourtail/jvmdg/") || kept.contains(name)) return name;
                Class<?> type = jdkClass(name);
                // jvmdg keeps what newer annotations say in one of its own beside the JDK's (@Deprecated(since, forRemoval)): renamed, the element
                // would carry the same annotation twice, which reflection refuses for the whole class
                if (type == null || type.isAnnotation()) return name;
                renamed[0]++;
                return Type.getInternalName(type);
            }
        };
        ClassNode out = new ClassNode();
        node.accept(new org.objectweb.asm.commons.ClassRemapper(out, toJdk));
        if (renamed[0] == 0) return 0;
        node.signature = out.signature;
        node.superName = out.superName;
        node.interfaces = out.interfaces;
        node.fields = out.fields;
        node.methods = out.methods;
        node.visibleAnnotations = out.visibleAnnotations;
        node.invisibleAnnotations = out.invisibleAnnotations;
        return renamed[0];
    }

    private static Target resolve(String owner, String name, String desc) {
        return RESOLVED.computeIfAbsent(owner + "." + name + desc, k -> Optional.ofNullable(find(owner, name, desc))).orElse(null);
    }

    private static Target find(String owner, String name, String desc) {
        Class<?> type = jdkClass(owner);
        if (type == null) return null;
        Type[] args = Type.getArgumentTypes(desc);
        Type ret = Type.getReturnType(desc);
        String internal = Type.getInternalName(type);
        // a stubbed static method: same name and descriptor on the JDK class
        for (Method m : type.getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers()) && m.getName().equals(name)
                    && Type.getMethodDescriptor(m).equals(desc)) {
                return new Target(Opcodes.INVOKESTATIC, internal, name, desc, type.isInterface(), false);
            }
        }
        // a stubbed instance method: the receiver is the first argument and has the JDK class's type
        if (args.length == 0) return null;
        if (!args[0].getInternalName().equals(internal)) return widened(type, args, ret, name);
        Type[] rest = new Type[args.length - 1];
        System.arraycopy(args, 1, rest, 0, rest.length);
        String instanceDesc = Type.getMethodDescriptor(ret, rest);
        for (Method m : type.getMethods()) {
            if (!Modifier.isStatic(m.getModifiers()) && m.getName().equals(name) && Type.getMethodDescriptor(m).equals(instanceDesc)) {
                return new Target(type.isInterface() ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, internal, name, instanceDesc, type.isInterface(), false);
            }
        }
        return null;
    }

    /**
     * A type Java 8 did not have is an older supertype of it in the stub's signature: {@code J_U_SequencedCollection.removeFirst(Collection)}. The call on the
     * JDK's interface takes the same receiver (the verifier lets any object stand for an interface), and what it returns is at least what the stub returned.
     */
    private static Target widened(Class<?> type, Type[] args, Type ret, String name) {
        if (!type.isInterface() || args[0].getSort() != Type.OBJECT) return null;
        // a type without such a supertype is Object there: J_U_R_RandomGenerator.nextInt(Object, int)
        if (!args[0].getInternalName().equals("java/lang/Object")
                && java.util.Arrays.stream(type.getInterfaces()).noneMatch(i -> Type.getInternalName(i).equals(args[0].getInternalName()))) return null;
        for (Method m : type.getMethods()) {
            Type[] own = Type.getArgumentTypes(m);
            if (Modifier.isStatic(m.getModifiers()) || !m.getName().equals(name) || own.length != args.length - 1) continue;
            if (!java.util.Arrays.equals(own, java.util.Arrays.copyOfRange(args, 1, args.length))) continue;
            Type returned = Type.getReturnType(m);
            if (!returned.equals(ret) && java.util.Arrays.stream(m.getReturnType().getInterfaces()).noneMatch(i -> Type.getType(i).equals(ret))) continue;
            return new Target(Opcodes.INVOKEINTERFACE, Type.getInternalName(type), name, Type.getMethodDescriptor(m), true, true);
        }
        return null;
    }

    /** {@code .../stub/java_base/J_U_F_Function} -> {@code java.util.function.Function}: a package of that module whose segments start with those letters. */
    private static Class<?> jdkClass(String owner) {
        return CLASSES.computeIfAbsent(owner, k -> {
            Matcher m = STUB.matcher(owner);
            if (!m.matches()) return Optional.<Class<?>>empty();
            String module = m.group(1).replace('_', '.');
            String[] initials = m.group(2).substring(2).split("_");
            String simple = m.group(3);
            List<Module> modules = new ArrayList<>();
            ModuleLayer.boot().findModule(module).ifPresent(modules::add);
            for (Module other : ModuleLayer.boot().modules()) if (!modules.contains(other) && other.getName().startsWith("java.")) modules.add(other);
            for (Module mod : modules) {
                for (String pkg : mod.getPackages()) {
                    String[] parts = pkg.split("\\.");
                    if (parts.length != initials.length + 1 || !parts[0].equals("java") && !parts[0].equals("javax")) continue;
                    if (Character.toUpperCase(parts[0].charAt(0)) != 'J') continue;
                    boolean match = true;
                    for (int i = 0; i < initials.length && match; i++) match = Character.toUpperCase(parts[i + 1].charAt(0)) == initials[i].charAt(0);
                    if (!match || !mod.isExported(pkg)) continue;
                    try {
                        return Optional.<Class<?>>of(Class.forName(pkg + "." + simple, false, ClassLoader.getPlatformClassLoader()));
                    } catch (ClassNotFoundException | LinkageError ignored) {
                        // another package with the same initials
                    }
                }
            }
            return Optional.<Class<?>>empty();
        }).orElse(null);
    }
}
