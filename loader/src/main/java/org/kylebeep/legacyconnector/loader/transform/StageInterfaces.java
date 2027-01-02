package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Classes that a forward stage turned into interfaces ({@code mc-interfaces.txt} of the stage: one class per line, in the host's names). 1.19.3 made
 * {@code Registry}, {@code WritableRegistry} and {@code DefaultedRegistry} interfaces; a 1.19.2 mod calls their methods with {@code invokevirtual} and a
 * {@code Methodref}, which the JVM rejects against an interface ({@code IncompatibleClassChangeError}). The call keeps its owner, name and descriptor; only
 * the opcode and the "owner is an interface" flag change. Method handles likewise.
 * <p>
 * A line may name a second class, the class that took the old one's place ({@code CraftingContainer TransientCraftingContainer}, 1.20): a mod class that
 * extended the old class extends that one, and its {@code new}/{@code super(...)}/{@code super.m()} calls on the old class go to it (same constructors).
 * <p>
 * A third column {@code implementation} says the successor is the complete implementation of what the old abstract class left to its subclasses
 * ({@code WritableRegistry} -> {@code MappedRegistry}): a mod class that extended the old class implemented all of it with its own storage, while 1.21.1 code
 * now registers through the successor's methods. After the member migration ({@link #retireOverrides}) the mod class's methods that the successor's 1.21.1
 * tree declares are renamed away, so registration and lookups answer from one storage; methods 1.21.1 does not have stay.
 */
public final class StageInterfaces {
    private static final Map<String, Set<String>> BY_SOURCE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> SUCCESSORS = new java.util.concurrent.ConcurrentHashMap<>();
    /** Successors marked {@code implementation} in any stage's {@code mc-interfaces.txt}. */
    private static final Set<String> IMPLEMENTATIONS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Mod classes reparented onto an {@code implementation} successor (internal names), waiting for {@link #retireOverrides}: of the jar this thread translates. */
    private static final ThreadLocal<Set<String>> TAKEN_OVER = ThreadLocal.withInitial(HashSet::new);
    static final String RETIRED = "lc$retired$";

    /** Interfaces that a forward stage turned into classes ({@code mc-uninterfaces.txt}): 1.19 made {@code MutableComponent} a class. */
    private static final String UNINTERFACES = "mc-uninterfaces.txt";

    private StageInterfaces() {}

    /** The classes that became interfaces on the way from {@code source} to the host. */
    static Set<String> of(String source) {
        return read(source, "mc-interfaces.txt");
    }

    /** The interfaces that became classes on the way from {@code source} to the host. */
    static Set<String> classesOf(String source) {
        return read(source, UNINTERFACES);
    }

    private static Set<String> read(String source, String file) {
        return BY_SOURCE.computeIfAbsent(source + "|" + file, k -> {
            Set<String> out = new HashSet<>();
            if (file.equals("mc-interfaces.txt")) read(source, out, new java.util.HashMap<>());
            else {
                for (ForwardStage stage : ForwardStage.chainFrom(source)) {
                    try (InputStream in = stage.open(file)) {
                        if (in == null) continue;
                        for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                            String name = l.strip();
                            if (name.isEmpty() || name.startsWith("#")) continue;
                            out.add(name.split("\\s+")[0]);
                        }
                    } catch (IOException e) {
                        throw new IllegalStateException("Corrupt table " + stage.resource(file), e);
                    }
                }
            }
            return Set.copyOf(out);
        });
    }

    /**
     * For the interfaces that became classes on the way from {@code source} ({@code mc-uninterfaces.txt}): the layer's abstract class a mod class that
     * implemented one extends instead, where the table names one (second column).
     */
    static Map<String, String> adaptersOf(String source) {
        return ADAPTERS.computeIfAbsent(source, v -> {
            Map<String, String> out = new java.util.HashMap<>();
            for (ForwardStage stage : ForwardStage.chainFrom(v)) {
                try (InputStream in = stage.open(UNINTERFACES)) {
                    if (in == null) continue;
                    for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                        String[] f = l.strip().split("\\s+");
                        if (f.length >= 2 && !f[0].startsWith("#")) out.putIfAbsent(f[0], f[1]);   // the earliest stage's: it knows the mod's shape
                        if (f.length >= 3 && !f[0].startsWith("#") && f[2].equals("wraps")) WRAPS.add(f[0]);
                    }
                } catch (IOException e) {
                    throw new IllegalStateException("Corrupt table " + stage.resource(UNINTERFACES), e);
                }
            }
            return Map.copyOf(out);
        });
    }

    private static final Map<String, Map<String, String>> ADAPTERS = new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * Interfaces whose adapter wraps an instance of the interface (third column {@code wraps}): 1.16's chunk, which mods implemented to wrap another
     * chunk. The adapter's constructor takes it, and {@link #adopt} passes the mod constructor's first parameter of that type (none: the adapter's
     * no-argument constructor).
     */
    private static final Set<String> WRAPS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A mod class (directly below Object) that implemented an interface which is an abstract class now extends the layer's adapter for it, so it still is
     * one: its {@code super()} goes to the adapter's constructor, its old methods are the adapter's abstract ones (1.18.2's {@code StructurePlacement}:
     * Structure Gel's placements, handed to {@code new StructureSet(...)}). {@link #applyClasses} then drops the interface. Returns 1 when it moved.
     */
    static int adopt(ClassNode node, Map<String, String> adapters) {
        if (adapters.isEmpty() || node.interfaces == null || (node.access & Opcodes.ACC_INTERFACE) != 0 || !"java/lang/Object".equals(node.superName)) return 0;
        String iface = adapted(node.interfaces, adapters);
        if (iface == null) return 0;
        String adapter = adapters.get(iface);
        boolean wraps = WRAPS.contains(iface);
        node.superName = adapter;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL || !call.owner.equals("java/lang/Object") || !call.name.equals("<init>")) continue;
                AbstractInsnNode prev = call.getPrevious();
                while (prev != null && prev.getOpcode() < 0) prev = prev.getPrevious();
                if (prev != null && prev.getOpcode() == Opcodes.DUP) continue;   // new Object() inside the constructor
                call.owner = adapter;
                int slot = wraps ? parameterOf(m, iface) : -1;
                if (slot >= 0) {
                    m.instructions.insertBefore(call, new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot));
                    call.desc = "(L" + iface + ";)V";
                    m.maxStack = Math.max(m.maxStack, 2);
                }
                break;
            }
        }
        return 1;
    }

    private static String adapted(java.util.List<String> interfaces, Map<String, String> adapters) {
        String iface = null;
        for (String i : interfaces) if (adapters.containsKey(i)) iface = i;
        return iface;
    }

    /** The superclass that {@link #apply} gives a class of {@code source}: its own where that one still is a class. Asked before or after, the answer is the same. */
    static String superOf(String superName, java.util.List<String> interfaces, int access, String source) {
        if (superName == null) return null;
        String to = successors(source).get(superName);
        if (to != null) return to;
        if (interfaces == null || (access & Opcodes.ACC_INTERFACE) != 0 || !superName.equals("java/lang/Object")) return superName;
        String iface = adapted(interfaces, adaptersOf(source));
        return iface == null ? superName : adaptersOf(source).get(iface);
    }

    /** What the other jars of the set see of a class of {@code source}: the superclass it has once its own jar is translated, and the interface that one stands in for. */
    static org.kylebeep.legacyconnector.loader.shim.ClassInfo moved(org.kylebeep.legacyconnector.loader.shim.ClassInfo c, String source) {
        String to = superOf(c.superName, c.interfaces, c.access, source);
        if (java.util.Objects.equals(to, c.superName)) return c;
        java.util.List<String> interfaces = new java.util.ArrayList<>(c.interfaces);
        if (!c.superName.equals("java/lang/Object")) interfaces.add(c.superName);
        return new org.kylebeep.legacyconnector.loader.shim.ClassInfo(c.name, to, java.util.List.copyOf(interfaces), c.access);
    }

    /** The local slot of the method's first parameter of type {@code owner}, or -1. */
    static int parameterOf(MethodNode m, String owner) {
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(m.desc)) {
            if (t.getSort() == org.objectweb.asm.Type.OBJECT && t.getInternalName().equals(owner)) return slot;
            slot += t.getSize();
        }
        return -1;
    }

    /** For the classes that became interfaces on the way from {@code source}: the class that took their place, where the table names one. */
    static Map<String, String> successors(String source) {
        return SUCCESSORS.computeIfAbsent(source, v -> {
            Map<String, String> out = new java.util.HashMap<>();
            read(v, new HashSet<>(), out);
            return Map.copyOf(out);
        });
    }

    private static void read(String source, Set<String> names, Map<String, String> successors) {
        for (ForwardStage stage : ForwardStage.chainFrom(source)) {
            try (InputStream in = stage.open("mc-interfaces.txt")) {
                if (in == null) continue;
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    String line = l.strip();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] cols = line.split("\\s+");
                    if (cols.length > 3 || cols.length == 3 && !cols[2].equals("implementation")) {
                        throw new IllegalStateException("Corrupt line in " + stage.resource("mc-interfaces.txt") + ": " + line);
                    }
                    names.add(cols[0]);
                    if (cols.length >= 2) successors.put(cols[0], cols[1]);
                    if (cols.length == 3) IMPLEMENTATIONS.add(cols[1]);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt table " + stage.resource("mc-interfaces.txt"), e);
            }
        }
    }

    /** Fixes the calls and handles of one class (names already the host's); returns how many changed. */
    static int apply(ClassNode node, String source) {
        return reparent(node, successors(source)) + apply(node, of(source)) + mixinOnClass(node, classesOf(source)) + adopt(node, adaptersOf(source))
                + applyClasses(node, classesOf(source));
    }

    /**
     * An interface mixin whose targets are all interfaces that became classes ({@code @Mixin(MutableComponent.class)} adding default methods, KubeJS's
     * {@code ComponentKJS}): Mixin takes only a class mixin for a class target ("@Mixin target type mismatch: ... is not an interface"), so the mixin is
     * rejected, its methods never reach the target, and every caller of them fails ({@code NoSuchMethodError} on {@code click}). It becomes an abstract
     * class below Object with the same interfaces: default methods are ordinary methods, abstract (shadow) methods stay abstract, and its calls on itself
     * lose the interface flag. Returns 1 when it changed.
     *
     * <p>An interface of accessors and invokers only stays one: Mixin takes it on a class, and the mod calls and casts to it as an interface. Its target may
     * only look like a former interface (1.16's {@code SimpleReloadableResourceManager}, a class, has the name 1.21.1 gave the interface beside it).
     */
    static int mixinOnClass(ClassNode node, Set<String> classes) {
        if (classes.isEmpty() || (node.access & Opcodes.ACC_INTERFACE) == 0 || !Mixin1201.isMixin(node) || StandInAccessors1201.accessorOnly(node)) return 0;
        java.util.List<String> targets = Mixin1201.targetsOf(node);
        if (targets.isEmpty() || !classes.containsAll(targets)) return 0;
        node.access &= ~Opcodes.ACC_INTERFACE;
        node.access |= Opcodes.ACC_ABSTRACT;
        node.superName = "java/lang/Object";
        for (MethodNode m : node.methods) {
            // interface members were implicitly public; a private method stays private
            if ((m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0 && (m.access & Opcodes.ACC_ABSTRACT) == 0) m.access |= Opcodes.ACC_PUBLIC;
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call) {
                    if (!call.itf || !call.owner.equals(node.name)) continue;
                    call.itf = false;
                    if (call.getOpcode() == Opcodes.INVOKEINTERFACE) call.setOpcode(Opcodes.INVOKEVIRTUAL);
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (!(indy.bsmArgs[i] instanceof Handle h) || !h.isInterface() || !h.getOwner().equals(node.name)) continue;
                        int tag = h.getTag() == Opcodes.H_INVOKEINTERFACE ? Opcodes.H_INVOKEVIRTUAL : h.getTag();
                        indy.bsmArgs[i] = new Handle(tag, h.getOwner(), h.getName(), h.getDesc(), false);
                    }
                }
            }
        }
        return 1;
    }

    /**
     * The reverse: calls with {@code invokeinterface} (and an {@code InterfaceMethodref}) on a type that is a class now become {@code invokevirtual};
     * {@code invokestatic}/{@code invokespecial} only lose the interface flag. Method handles likewise.
     * <p>
     * A mod class that implemented one of them (1.18.2's {@code Tag.Entry}, now the class {@code TagEntry}) would fail to load ("can not implement ...,
     * because it is not an interface"), and with it every class that only names it (an {@code instanceof} check). The class drops that interface (and its
     * generic signature, which names it): it loads, it is no longer one of them, and code that hands it over as one fails where it does so.
     */
    static int applyClasses(ClassNode node, Set<String> classes) {
        if (classes.isEmpty()) return 0;
        int n = 0;
        if (node.interfaces != null && node.interfaces.removeIf(classes::contains)) {
            node.signature = null;
            n++;
        }
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            // javac typed a merge of such an interface with a class as Object (the verifier took any reference for an interface): a frame that the JVM now
            // rejects where the value goes back as the type, a class now (FTB Quests' `cond ? new TextComponent(..) : (MutableComponent) EMPTY`, returned as
            // MutableComponent: VerifyError). A method with frames that names one of the types gets its frames computed again
            if (namesAnyWithFrames(m, classes)) n++;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call) {
                    if (!call.itf || !classes.contains(call.owner)) continue;
                    call.itf = false;
                    if (call.getOpcode() == Opcodes.INVOKEINTERFACE) call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    n++;
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (!(indy.bsmArgs[i] instanceof Handle h) || !h.isInterface() || !classes.contains(h.getOwner())) continue;
                        int tag = h.getTag() == Opcodes.H_INVOKEINTERFACE ? Opcodes.H_INVOKEVIRTUAL : h.getTag();
                        indy.bsmArgs[i] = new Handle(tag, h.getOwner(), h.getName(), h.getDesc(), false);
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** Whether {@code m} has stack map frames and names one of {@code classes} in its descriptor or an instruction's type or descriptor. */
    static boolean namesAnyWithFrames(MethodNode m, Set<String> classes) {
        boolean frames = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null && !frames; insn = insn.getNext()) frames = insn instanceof org.objectweb.asm.tree.FrameNode;
        if (!frames) return false;
        if (mentions(m.desc, classes)) return true;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            String text = insn instanceof MethodInsnNode c ? c.owner + c.desc
                    : insn instanceof org.objectweb.asm.tree.FieldInsnNode f ? f.desc
                    : insn instanceof org.objectweb.asm.tree.TypeInsnNode t ? t.desc
                    : insn instanceof InvokeDynamicInsnNode d ? d.desc : null;
            if (text != null && mentions(text, classes)) return true;
        }
        return false;
    }

    private static boolean mentions(String text, Set<String> classes) {
        for (String c : classes) if (text.contains(c)) return true;
        return false;
    }

    /**
     * A mod class whose super class became an interface extends the class that took its place; its own {@code new}, {@code super(...)} and
     * {@code super.m()} on the old class go to that class. Runs before the interface pass, which would otherwise mark those calls as interface calls.
     */
    static int reparent(ClassNode node, Map<String, String> successors) {
        String to = node.superName == null ? null : successors.get(node.superName);
        if (to == null) return 0;
        String from = node.superName;
        node.superName = to;
        if (IMPLEMENTATIONS.contains(to)) TAKEN_OVER.get().add(node.name);
        int n = 1;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(from)) {
                    call.owner = to;
                    call.itf = false;
                    n++;
                } else if (insn instanceof org.objectweb.asm.tree.TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(from)) {
                    t.desc = to;
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * After the member migration: a mod class {@link #reparent} put onto an {@code implementation} successor gives up its methods that the successor's 1.21.1
     * tree declares with the same name and descriptor (renamed {@code lc$retired$<name>}; calls of them, the class's own included, reach the successor's).
     * Static, private and constructor methods stay. Returns how many were renamed.
     */
    static int retireOverrides(ClassNode node, Mc1201Hierarchy h) {
        if (!TAKEN_OVER.get().remove(node.name)) return 0;
        Set<String> host = new HashSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>();
        todo.add(node.superName);
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!seen.add(c) || c.equals("java/lang/Object")) continue;
            McMembers1201.Members m = McMembers1201.get(c);
            if (m != null) host.addAll(m.methods());
            todo.addAll(h.supers(c));
        }
        int n = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0 || m.name.startsWith("<")) continue;
            if (!host.contains(m.name + m.desc)) continue;
            m.name = RETIRED + m.name;
            n++;
        }
        return n;
    }

    static int apply(ClassNode node, Set<String> interfaces) {
        if (interfaces.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.itf || !interfaces.contains(call.owner)) continue;
                    call.itf = true;
                    if (call.getOpcode() == Opcodes.INVOKEVIRTUAL) call.setOpcode(Opcodes.INVOKEINTERFACE);
                    n++;
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (!(indy.bsmArgs[i] instanceof Handle h) || h.isInterface() || !interfaces.contains(h.getOwner())) continue;
                        int tag = h.getTag() == Opcodes.H_INVOKEVIRTUAL ? Opcodes.H_INVOKEINTERFACE : h.getTag();
                        if (tag < Opcodes.H_INVOKEVIRTUAL) continue; // field handles
                        indy.bsmArgs[i] = new Handle(tag, h.getOwner(), h.getName(), h.getDesc(), true);
                        n++;
                    }
                    n += receiverOwner(indy, interfaces);
                }
            }
        }
        return n;
    }

    /**
     * A method reference on a value of a type that became an interface, to a method its old super class declared: javac names the declaring class
     * in the handle ({@code Registry.BLOCK::getOrCreateTag} is {@code REF_invokeVirtual MappedRegistry.getOrCreateTag} with a {@code DefaultedRegistry}
     * receiver), where a direct call names the receiver's type. 1.19.2's {@code DefaultedRegistry} extended {@code MappedRegistry}; the interface does
     * not, so {@code LambdaMetafactory} rejects the receiver ({@code BootstrapMethodError}). The handle names the receiver's type instead, as the direct
     * call does, and becomes an interface handle; the method is found through the interface's own hierarchy.
     */
    static int receiverOwner(InvokeDynamicInsnNode indy, Set<String> interfaces) {
        if (!"java/lang/invoke/LambdaMetafactory".equals(indy.bsm.getOwner()) || indy.bsmArgs.length < 3) return 0;
        if (!(indy.bsmArgs[1] instanceof Handle h) || h.getTag() != Opcodes.H_INVOKEVIRTUAL || h.isInterface()) return 0;
        if (!(indy.bsmArgs[2] instanceof org.objectweb.asm.Type instantiated)) return 0;
        // the receiver: the first captured value, else the first parameter of the function's own method
        org.objectweb.asm.Type[] captured = org.objectweb.asm.Type.getArgumentTypes(indy.desc);
        org.objectweb.asm.Type receiver = captured.length > 0 ? captured[0]
                : instantiated.getSort() == org.objectweb.asm.Type.METHOD && instantiated.getArgumentTypes().length > 0 ? instantiated.getArgumentTypes()[0] : null;
        if (receiver == null || receiver.getSort() != org.objectweb.asm.Type.OBJECT) return 0;
        String type = receiver.getInternalName();
        if (type.equals(h.getOwner()) || h.getOwner().equals("java/lang/Object") || !interfaces.contains(type)) return 0;
        indy.bsmArgs[1] = new Handle(Opcodes.H_INVOKEINTERFACE, type, h.getName(), h.getDesc(), true);
        return 1;
    }
}
