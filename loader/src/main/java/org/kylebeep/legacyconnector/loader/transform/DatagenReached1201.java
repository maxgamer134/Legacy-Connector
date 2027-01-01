package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Methods whose signature names a data generation type although the running game calls them. {@link Datagen1201} judges a method by its signature; two shapes
 * show that the verdict is wrong:
 * <ul>
 *   <li>run-time code calls the method and hands a constant {@code null} for every data generation parameter. Such a method serves both sides (a file helper
 *       in data generation, the game's resource manager otherwise): Tinkers' Construct's command that draws part textures runs its texture callbacks with
 *       {@code (null, resourceManager)}. The methods it passes that parameter on to run too, and so do the implementations of an interface method;</li>
 *   <li>an interface method without a body takes a provider the jar keeps ({@code Datagen1201}'s kept classes): the kept provider's callbacks implement it.
 *       GTCEu's machine model callback takes its block state provider, which a KubeJS script's machines run in the game.</li>
 * </ul>
 */
final class DatagenReached1201 {
    private DatagenReached1201() {}

    /** One method and its class. */
    private record Found(ClassNode owner, MethodNode method) {
        String key() {
            return owner.name + "." + method.name + method.desc;
        }
    }

    /**
     * The methods ({@code owner.name+desc}) run-time code reaches with null for their data generation parameters. {@code shells}: the jar's data generation
     * classes, whose instance methods are gone. Asked while {@code Datagen1201} judges this jar's descriptors.
     */
    static Set<String> withoutGenerator(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells) {
        Set<String> targets = new HashSet<>();
        for (ClassNode n : nodes) {
            for (MethodNode m : n.methods) if (takesGenerator(m.desc) && reachable(n, m, shells)) targets.add(m.name + m.desc);
        }
        if (targets.isEmpty()) return Set.of();
        Map<String, Found> out = new HashMap<>();
        ArrayDeque<Found> todo = new ArrayDeque<>();
        for (ClassNode n : nodes) {
            if (shells.contains(n.name) || Datagen1201.datagenPackage(n.name)) continue;
            for (MethodNode m : n.methods) {
                if (Datagen1201.descriptorDatagenType(m.desc) == null && calls(m, targets) && has(m, Opcodes.ACONST_NULL)) follow(new Found(n, m), nodes, byName, shells, targets, out, todo);
            }
        }
        while (!todo.isEmpty()) follow(todo.poll(), nodes, byName, shells, targets, out, todo);
        return new HashSet<>(out.keySet());
    }

    /**
     * The jar's methods without a body that take one of {@code providers} (a kept provider or its library super class) and no data generation class of the
     * jar that became a shell.
     */
    static Set<String> ofKeptProviders(List<ClassNode> nodes, Set<String> providers, Set<String> shells) {
        Set<String> out = new HashSet<>();
        if (providers.isEmpty()) return out;
        for (ClassNode n : nodes) {
            if (shells.contains(n.name)) continue;
            for (MethodNode m : n.methods) {
                if ((m.access & Opcodes.ACC_ABSTRACT) == 0) continue;
                boolean provider = false, shell = false;
                for (Type t : Type.getArgumentTypes(m.desc)) {
                    if (t.getSort() != Type.OBJECT) continue;
                    provider |= providers.contains(t.getInternalName());
                    shell |= shells.contains(t.getInternalName());
                }
                if (provider && !shell) out.add(n.name + "." + m.name + m.desc);
            }
        }
        return out;
    }

    private static final String SET_BUILDER = "net/minecraft/core/RegistrySetBuilder";
    private static final String BOOTSTRAP = "Lnet/minecraft/data/worldgen/BootstrapContext;";

    /**
     * The registry bootstraps ({@code owner.name+desc}) of a class that builds registries while the game runs: a method that is no data generation code calls
     * {@code RegistrySetBuilder.build}, so what the class hands to {@code add} runs there, although it takes a {@code BootstrapContext}. With the methods those
     * hand the context on to. A builder that no such class builds is data generation's, and its bootstraps stay emptied.
     */
    static Set<String> ofPlayBuilds(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells) {
        Set<String> out = new HashSet<>();
        ArrayDeque<Found> todo = new ArrayDeque<>();
        for (ClassNode n : nodes) {
            if (shells.contains(n.name) || Datagen1201.datagenPackage(n.name) || n.methods.stream().noneMatch(DatagenReached1201::buildsInPlay)) continue;
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof InvokeDynamicInsnNode d && d.desc.endsWith(")L" + SET_BUILDER + "$RegistryBootstrap;")) {
                        for (Object arg : d.bsmArgs) if (arg instanceof Handle h) take(h.getOwner(), h.getName(), h.getDesc(), byName, shells, out, todo);
                    }
                }
            }
        }
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll().method;
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode call && call.desc.contains(BOOTSTRAP)) take(call.owner, call.name, call.desc, byName, shells, out, todo);
                else if (in instanceof InvokeDynamicInsnNode d) {
                    for (Object arg : d.bsmArgs) {
                        if (arg instanceof Handle h && h.getDesc().contains(BOOTSTRAP)) take(h.getOwner(), h.getName(), h.getDesc(), byName, shells, out, todo);
                    }
                }
            }
        }
        return out;
    }

    private static boolean buildsInPlay(MethodNode m) {
        if (m.instructions == null || Datagen1201.descriptorDatagenType(m.desc) != null) return false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode call && SET_BUILDER.equals(call.owner) && call.name.startsWith("build")) return true;
        }
        return false;
    }

    private static void take(String owner, String name, String desc, Map<String, ClassNode> byName, Set<String> shells, Set<String> out, ArrayDeque<Found> todo) {
        ClassNode c = byName.get(owner);
        if (c == null || shells.contains(owner)) return;
        for (MethodNode m : c.methods) {
            if (m.name.equals(name) && m.desc.equals(desc) && out.add(owner + "." + name + desc)) todo.add(new Found(c, m));
        }
    }

    private static boolean takesGenerator(String desc) {
        for (Type t : Type.getArgumentTypes(desc)) if (Datagen1201.datagenType(t)) return !Datagen1201.datagenType(Type.getReturnType(desc));
        return false;
    }

    private static boolean reachable(ClassNode owner, MethodNode m, Set<String> shells) {
        return !m.name.startsWith("<") && (!shells.contains(owner.name) || (m.access & Opcodes.ACC_STATIC) != 0);
    }

    private static boolean has(MethodNode m, int opcode) {
        for (AbstractInsnNode in : m.instructions) if (in.getOpcode() == opcode) return true;
        return false;
    }

    private static boolean calls(MethodNode m, Set<String> targets) {
        if (m.instructions == null) return false;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call && targets.contains(call.name + call.desc)) return true;
        return false;
    }

    /** Adds the methods {@code from} calls with null, or with its own parameter handed on, for every data generation parameter. */
    private static void follow(Found from, List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells, Set<String> targets, Map<String, Found> out,
            ArrayDeque<Found> todo) {
        MethodNode m = from.method;
        if (!calls(m, targets)) return;
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(from.owner.name, m);
        } catch (AnalyzerException | RuntimeException e) {
            return; // not readable: judged by the signature as before
        }
        boolean reached = out.containsKey(from.key());
        for (int i = 0; i < frames.length; i++) {
            if (frames[i] == null || !(m.instructions.get(i) instanceof MethodInsnNode call) || !targets.contains(call.name + call.desc)) continue;
            Type[] args = Type.getArgumentTypes(call.desc);
            boolean empty = true;
            for (int a = 0; a < args.length && empty; a++) {
                if (Datagen1201.datagenType(args[a])) empty = nothing(frames[i].getStack(frames[i].getStackSize() - args.length + a), m, reached);
            }
            if (!empty) continue;
            for (Found f : targetsOf(call, nodes, byName, shells)) if (out.putIfAbsent(f.key(), f) == null) todo.add(f);
        }
    }

    /** A constant null (javac may cast it), or, in a method that is reached itself, a parameter nothing is written to. */
    private static boolean nothing(SourceValue value, MethodNode m, boolean reached) {
        if (value.insns.size() != 1) return false;
        AbstractInsnNode in = value.insns.iterator().next();
        while (in != null && (in.getOpcode() < 0 || in.getOpcode() == Opcodes.CHECKCAST)) in = in.getPrevious();
        if (in == null) return false;
        if (in.getOpcode() == Opcodes.ACONST_NULL) return true;
        if (!reached || !(in instanceof VarInsnNode load) || load.getOpcode() != Opcodes.ALOAD) return false;
        int slot = (m.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        boolean parameter = false;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            parameter |= slot == load.var && Datagen1201.datagenType(t);
            slot += t.getSize();
        }
        if (!parameter) return false;
        for (AbstractInsnNode x : m.instructions) if (x instanceof VarInsnNode store && store.getOpcode() == Opcodes.ASTORE && store.var == load.var) return false;
        return true;
    }

    /** The declared method a call reaches; for one without a body also the jar's implementations, as classes and as lambdas. */
    private static List<Found> targetsOf(MethodInsnNode call, List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells) {
        List<Found> out = new ArrayList<>();
        Found declared = declared(call.owner, call.name + call.desc, byName, new HashSet<>());
        if (declared == null || !reachable(declared.owner, declared.method, shells)) return out;
        out.add(declared);
        if ((declared.method.access & Opcodes.ACC_ABSTRACT) == 0) return out;
        for (ClassNode n : nodes) {
            if (shells.contains(n.name)) continue;
            for (MethodNode m : n.methods) {
                if (m != declared.method && m.name.equals(call.name) && m.desc.equals(call.desc) && (m.access & Opcodes.ACC_STATIC) == 0
                        && isA(n.name, declared.owner.name, byName, new HashSet<>())) out.add(new Found(n, m));
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (!(in instanceof InvokeDynamicInsnNode lambda) || !lambda.name.equals(call.name) || lambda.bsmArgs.length < 3
                            || !(lambda.bsmArgs[0] instanceof Type sam) || !sam.getDescriptor().equals(call.desc) || !(lambda.bsmArgs[1] instanceof Handle body)
                            || !isA(Type.getReturnType(lambda.desc).getInternalName(), declared.owner.name, byName, new HashSet<>())) continue;
                    Found f = declared(body.getOwner(), body.getName() + body.getDesc(), byName, new HashSet<>());
                    if (f != null && reachable(f.owner, f.method, shells)) out.add(f);
                }
            }
        }
        return out;
    }

    private static Found declared(String owner, String nameDesc, Map<String, ClassNode> byName, Set<String> seen) {
        ClassNode c = owner == null || !seen.add(owner) ? null : byName.get(owner);
        if (c == null) return null;
        for (MethodNode m : c.methods) if (nameDesc.equals(m.name + m.desc)) return new Found(c, m);
        Found f = declared(c.superName, nameDesc, byName, seen);
        if (f == null && c.interfaces != null) for (String i : c.interfaces) if (f == null) f = declared(i, nameDesc, byName, seen);
        return f;
    }

    private static boolean isA(String name, String above, Map<String, ClassNode> byName, Set<String> seen) {
        if (name == null || !seen.add(name)) return false;
        if (name.equals(above)) return true;
        ClassNode c = byName.get(name);
        if (c == null) return false;
        if (isA(c.superName, above, byName, seen)) return true;
        if (c.interfaces != null) for (String i : c.interfaces) if (isA(i, above, byName, seen)) return true;
        return false;
    }
}
