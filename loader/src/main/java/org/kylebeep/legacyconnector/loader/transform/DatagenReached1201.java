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
        Targets reached = new Targets(nodes, byName, shells);
        ArrayDeque<Found> todo = new ArrayDeque<>();
        for (ClassNode n : nodes) {
            if (shells.contains(n.name) || Datagen1201.datagenPackage(n.name)) continue;
            for (MethodNode m : n.methods) {
                if (Datagen1201.descriptorDatagenType(m.desc) == null && calls(m, targets) && has(m, Opcodes.ACONST_NULL)) follow(new Found(n, m), reached, targets, out, todo);
            }
        }
        while (!todo.isEmpty()) follow(todo.poll(), reached, targets, out, todo);
        return new HashSet<>(out.keySet());
    }

    /**
     * The methods ({@code owner.name+desc}) the jar's run-time code calls or hands on as a method reference, directly or through each other, that work in the
     * running game ({@code runsHere}). Judged by their signature alone they were emptied while their caller ran on: a sound builder's
     * {@code toArray(Sound[]::new)} got null from its array generator, and a registry class failed to initialize.
     */
    static Set<String> calledAtRunTime(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells,
            java.util.function.Predicate<MethodNode> runsHere) {
        Set<String> out = new HashSet<>();
        ArrayDeque<MethodNode> todo = new ArrayDeque<>();
        Targets targets = new Targets(nodes, byName, shells);
        for (ClassNode n : nodes) {
            if (shells.contains(n.name) || Datagen1201.datagenPackage(n.name)) continue;
            for (MethodNode m : n.methods) {
                if (m.name.startsWith("<") || (Datagen1201.descriptorDatagenType(m.desc) == null && !m.desc.contains("/GatherDataEvent;"))) todo.add(m);
            }
        }
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll();
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode call) {
                    for (Found f : targets.of(call)) reach(f, runsHere, out, todo);
                } else if (in instanceof InvokeDynamicInsnNode indy) {
                    for (Object arg : indy.bsmArgs) {
                        if (!(arg instanceof Handle h) || h.getTag() < Opcodes.H_INVOKEVIRTUAL || h.getTag() == Opcodes.H_NEWINVOKESPECIAL) continue;
                        Found f = declared(h.getOwner(), h.getName() + h.getDesc(), byName, new HashSet<>());
                        if (f != null && reachable(f.owner, f.method, shells)) reach(f, runsHere, out, todo);
                    }
                }
            }
        }
        return out;
    }

    private static void reach(Found f, java.util.function.Predicate<MethodNode> runsHere, Set<String> out, ArrayDeque<MethodNode> todo) {
        // a method whose signature names no data generation type is one of the starting points already
        if (Datagen1201.descriptorDatagenType(f.method.desc) == null || out.contains(f.key()) || !runsHere.test(f.method)) return;
        out.add(f.key());
        todo.add(f.method);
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
    private static void follow(Found from, Targets callees, Set<String> targets, Map<String, Found> out, ArrayDeque<Found> todo) {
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
            for (Found f : callees.of(call)) if (out.putIfAbsent(f.key(), f) == null) todo.add(f);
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

    /**
     * The declared method a call reaches; for one without a body also the jar's implementations, as classes and as lambdas. The jar's methods and lambdas
     * are read once and each call answered once: searching the whole jar for every call of an abstract method took a large mod's translation hours
     * (Cobblemon).
     */
    private static final class Targets {
        /** One lambda: the interface it implements and the method that is its body. */
        private record Lambda(String type, Handle body) {}

        private final Map<String, ClassNode> byName;
        private final Set<String> shells;
        private final Map<String, List<Found>> instanceMethods = new HashMap<>();
        private final Map<String, List<Lambda>> lambdas = new HashMap<>();
        private final Map<String, List<Found>> answered = new HashMap<>();

        Targets(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> shells) {
            this.byName = byName;
            this.shells = shells;
            for (ClassNode n : nodes) {
                if (shells.contains(n.name)) continue;
                for (MethodNode m : n.methods) {
                    if ((m.access & Opcodes.ACC_STATIC) == 0) instanceMethods.computeIfAbsent(m.name + m.desc, k -> new ArrayList<>(1)).add(new Found(n, m));
                    if (m.instructions == null) continue;
                    for (AbstractInsnNode in : m.instructions) {
                        if (in instanceof InvokeDynamicInsnNode indy && indy.bsmArgs.length >= 3 && indy.bsmArgs[0] instanceof Type sam
                                && indy.bsmArgs[1] instanceof Handle body) {
                            lambdas.computeIfAbsent(indy.name + sam.getDescriptor(), k -> new ArrayList<>(1))
                                    .add(new Lambda(Type.getReturnType(indy.desc).getInternalName(), body));
                        }
                    }
                }
            }
        }

        List<Found> of(MethodInsnNode call) {
            return answered.computeIfAbsent(call.owner + "." + call.name + call.desc, k -> find(call.owner, call.name + call.desc));
        }

        private List<Found> find(String owner, String key) {
            List<Found> out = new ArrayList<>();
            Found declared = declared(owner, key, byName, new HashSet<>());
            if (declared == null || !reachable(declared.owner, declared.method, shells)) return out;
            out.add(declared);
            if ((declared.method.access & Opcodes.ACC_ABSTRACT) == 0) return out;
            for (Found f : instanceMethods.getOrDefault(key, List.of())) {
                if (f.method != declared.method && isA(f.owner.name, declared.owner.name, byName, new HashSet<>())) out.add(f);
            }
            for (Lambda lambda : lambdas.getOrDefault(key, List.of())) {
                if (!isA(lambda.type, declared.owner.name, byName, new HashSet<>())) continue;
                Found f = declared(lambda.body.getOwner(), lambda.body.getName() + lambda.body.getDesc(), byName, new HashSet<>());
                if (f != null && reachable(f.owner, f.method, shells)) out.add(f);
            }
            return out;
        }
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
