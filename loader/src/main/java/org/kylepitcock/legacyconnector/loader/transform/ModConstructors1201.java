package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A Forge 1.20.1 {@code @Mod} constructor may take the {@code FMLJavaModLoadingContext} (the way to the mod bus); NeoForge only injects {@code IEventBus},
 * {@code ModContainer}, {@code Dist} and {@code FMLModContainer}, and wants exactly one public constructor. The original constructor becomes package
 * private and a public {@code (IEventBus, ModContainer)} one calls it with the facade's context (which reads the container FML is constructing the mod for).
 */
final class ModConstructors1201 {
    private static final String MOD = "Lnet/neoforged/fml/common/Mod;";
    private static final String CONTEXT = "Llegacyconnector/v1_20_1/net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext;";
    private static final String CONTEXT_OWNER = "legacyconnector/v1_20_1/net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext";
    private static final String BUS = "Lnet/neoforged/bus/api/IEventBus;";
    private static final String CONTAINER = "Lnet/neoforged/fml/ModContainer;";
    private static final String DIST = "Lnet/neoforged/api/distmarker/Dist;";

    private ModConstructors1201() {}

    /**
     * Forge's {@code ModContainer.getMod()} returned the instance of the {@code @Mod} class (Cyclops Core reaches other mods' main objects through it);
     * NeoForge's container does not keep it. Every constructor of a {@code @Mod} class reports {@code this} before it returns (see {@code ForgeApi1201.rememberModInstance}).
     *
     * @return the number of main classes changed
     */
    static int rememberInstances(List<ClassNode> nodes) {
        return rememberInstances(nodes, java.util.function.UnaryOperator.identity());
    }

    /** @param loadsAs the FML id a declared mod id loads as (a side-by-side copy's own id) */
    static int rememberInstances(List<ClassNode> nodes, java.util.function.UnaryOperator<String> loadsAs) {
        int changed = 0;
        for (ClassNode n : nodes) {
            String id = modId(n);
            if (id == null) continue;
            id = loadsAs.apply(id);
            for (MethodNode m : n.methods) {
                if (!m.name.equals("<init>") || m.instructions == null) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in.getOpcode() != Opcodes.RETURN) continue;
                    org.objectweb.asm.tree.InsnList il = new org.objectweb.asm.tree.InsnList();
                    il.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
                    il.add(new org.objectweb.asm.tree.LdcInsnNode(id));
                    il.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201", "rememberModInstance", "(Ljava/lang/Object;Ljava/lang/String;)V", false));
                    m.instructions.insertBefore(in, il);
                    m.maxStack = Math.max(m.maxStack, 2);
                }
            }
            changed++;
        }
        return changed;
    }

    /**
     * A {@code @Mod} constructor that throws (a class the mod needs is missing, an API it calls changed) would make FML stop the whole start with a loading
     * error, and every later lifecycle and client registration event would be refused to every mod. The body after the {@code super(...)} / {@code this(...)}
     * call of each constructor gets a handler that hands the exception to {@code ForgeApi1201.containModConstruction}: while the game loads, the failure
     * is put on this mod (log, problems, quarantine) and the constructor returns; otherwise it is thrown again. A failure before that call (in the
     * arguments of {@code super(...)}) or while the class itself is linked reaches the handler of the entry class ({@link #entryClasses}).
     *
     * @return the main classes changed (their frames have to be computed again)
     */
    static List<ClassNode> containFailures(List<ClassNode> nodes) {
        return containFailures(nodes, java.util.function.UnaryOperator.identity());
    }

    /** @param loadsAs the FML id a declared mod id loads as (a side-by-side copy's own id) */
    static List<ClassNode> containFailures(List<ClassNode> nodes, java.util.function.UnaryOperator<String> loadsAs) {
        List<ClassNode> changed = new ArrayList<>();
        for (ClassNode n : nodes) {
            String modId = modId(n);
            if (modId == null) continue;
            modId = loadsAs.apply(modId);
            boolean any = false;
            for (MethodNode m : n.methods) {
                if (!m.name.equals("<init>") || m.instructions == null || m.instructions.size() == 0) continue;
                org.objectweb.asm.tree.AbstractInsnNode init = initCall(n, m);
                if (init == null || init.getNext() == null) continue;
                org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode();
                org.objectweb.asm.tree.LabelNode end = new org.objectweb.asm.tree.LabelNode();
                org.objectweb.asm.tree.LabelNode handler = new org.objectweb.asm.tree.LabelNode();
                m.instructions.insert(init, start);
                m.instructions.add(end);
                m.instructions.add(handler);
                m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(modId));
                m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201", "containModConstruction",
                        "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
                m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
                if (m.tryCatchBlocks == null) m.tryCatchBlocks = new ArrayList<>();
                // last in the table: the mod's own handlers inside the body still come first
                m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
                m.maxStack = Math.max(m.maxStack, 2);
                any = true;
            }
            if (any) changed.add(n);
        }
        return changed;
    }

    /**
     * The entry classes FML constructs instead of the mod's main classes. FML links the {@code @Mod} class before it calls a constructor
     * ({@code Class.getConstructors()}): when the class cannot be linked (its methods name a class that is not there, such as a library's 1.20.1 API that
     * its native build no longer has) FML stops the start like a throwing constructor, and the handler of {@link #containFailures} never runs. The
     * {@code @Mod} annotation moves to a generated class {@code <Main>_LcModEntry} with the same single public constructor, which constructs the main class
     * inside a handler: a linking or construction failure reaches {@code ForgeApi1201.containModConstruction} like any other. The main class keeps everything
     * else, and the mod instance FML hands out ({@code ModContainer.getMod()}) is the main class's (the runtime remembers it).
     * Its last step registers the mod's {@code @EventBusSubscriber} classes ({@code ForgeApi1201.injectSubscribers}), where FML would register them next.
     * A Kotlin {@code object} mod ({@link #isKotlinObject}; Kotlin for Forge reads its {@code INSTANCE} and its code runs in the static initializer, out of
     * reach of the constructor handler) gets an entry with a no-argument constructor that reads {@code INSTANCE} inside the handler: the object is still
     * created once, and a failure while it is created is put on the mod. A Kotlin {@code class} mod gets the ordinary entry.
     *
     * @return the entry classes to add to the jar
     */
    static List<ClassNode> entryClasses(List<ClassNode> nodes) {
        List<ClassNode> out = new ArrayList<>();
        for (ClassNode n : nodes) {
            String id = modId(n);
            if (id == null || (n.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0) continue;
            MethodNode ctor = null;
            int publicCtors = 0;
            for (MethodNode m : n.methods) {
                if (m.name.equals("<init>") && (m.access & Opcodes.ACC_PUBLIC) != 0) {
                    ctor = m;
                    publicCtors++;
                }
            }
            boolean kotlinObject = publicCtors == 0 && isKotlinObject(n);
            if (publicCtors != 1 && !kotlinObject) continue; // FML reports it as before
            org.objectweb.asm.tree.AnnotationNode mod = null;
            for (org.objectweb.asm.tree.AnnotationNode a : n.visibleAnnotations) if (a.desc.equals(MOD)) mod = a;
            ClassNode e = new ClassNode();
            e.version = Math.max(n.version, Opcodes.V1_8);
            e.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC;
            e.name = n.name + "_LcModEntry";
            e.superName = "java/lang/Object";
            e.sourceFile = "LegacyConnector generated";
            e.visibleAnnotations = new ArrayList<>(List.of(mod));
            String desc = kotlinObject ? "()V" : ctor.desc;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", desc, null, null);
            Type[] params = Type.getArgumentTypes(desc);
            org.objectweb.asm.tree.InsnList il = m.instructions;
            il.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
            org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode();
            org.objectweb.asm.tree.LabelNode end = new org.objectweb.asm.tree.LabelNode();
            org.objectweb.asm.tree.LabelNode handler = new org.objectweb.asm.tree.LabelNode();
            org.objectweb.asm.tree.LabelNode done = new org.objectweb.asm.tree.LabelNode();
            il.add(start);
            int slot = 1;
            if (kotlinObject) {
                // a Kotlin object is created once, by its static initializer (where its property initializers and init blocks run): reading INSTANCE
                // creates it, inside this handler, and the language provider finds the same instance
                il.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, n.name, "INSTANCE", "L" + n.name + ";"));
            } else {
                il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, n.name));
                il.add(new org.objectweb.asm.tree.InsnNode(Opcodes.DUP));
                for (Type p : params) {
                    il.add(new org.objectweb.asm.tree.VarInsnNode(p.getOpcode(Opcodes.ILOAD), slot));
                    slot += p.getSize();
                }
                il.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESPECIAL, n.name, "<init>", ctor.desc, false));
            }
            il.add(new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
            il.add(end);
            il.add(new org.objectweb.asm.tree.JumpInsnNode(Opcodes.GOTO, done));
            il.add(handler);
            il.add(new org.objectweb.asm.tree.LdcInsnNode(id));
            il.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201", "containModConstruction",
                    "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
            il.add(done);
            // FML registers the mod's @EventBusSubscriber classes right after this constructor returns: the layer does it here instead, each class contained
            il.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getObjectType(e.name)));
            il.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201", "injectSubscribers",
                    "(Ljava/lang/Class;)V", false));
            il.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
            m.tryCatchBlocks = new ArrayList<>(List.of(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/Throwable")));
            m.maxStack = 2 + slot;
            m.maxLocals = slot;
            e.methods.add(m);
            n.visibleAnnotations.remove(mod);
            out.add(e);
        }
        return out;
    }

    /**
     * A Kotlin {@code object} declared as the mod (Kotlin for Forge reads its {@code INSTANCE}): no public constructor, a static final {@code INSTANCE} of its
     * own type, and Kotlin's metadata annotation.
     */
    static boolean isKotlinObject(ClassNode n) {
        if (n.visibleAnnotations == null || n.visibleAnnotations.stream().noneMatch(a -> a.desc.equals("Lkotlin/Metadata;"))) return false;
        for (org.objectweb.asm.tree.FieldNode f : n.fields) {
            if (f.name.equals("INSTANCE") && f.desc.equals("L" + n.name + ";") && (f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)) == (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL))
                return true;
        }
        return false;
    }

    private static String modId(ClassNode n) {
        if (n.visibleAnnotations == null) return null;
        for (org.objectweb.asm.tree.AnnotationNode a : n.visibleAnnotations) {
            if (!a.desc.equals(MOD) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String id) return id;
            }
        }
        return null;
    }

    /**
     * The {@code super(...)} or {@code this(...)} call that initialises {@code this}: the first {@code invokespecial <init>} of the superclass or the class itself
     * that does not construct an object made with {@code new} in the arguments.
     */
    static org.objectweb.asm.tree.AbstractInsnNode initCall(ClassNode n, MethodNode m) {
        java.util.Map<String, Integer> pending = new java.util.HashMap<>();
        for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in.getOpcode() == Opcodes.NEW) {
                pending.merge(((org.objectweb.asm.tree.TypeInsnNode) in).desc, 1, Integer::sum);
            } else if (in instanceof org.objectweb.asm.tree.MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")) {
                Integer open = pending.get(call.owner);
                if (open != null && open > 0) {
                    pending.put(call.owner, open - 1);
                } else if (call.owner.equals(n.superName) || call.owner.equals(n.name)) {
                    return call;
                }
            }
        }
        return null;
    }

    /** @return the number of main classes that got the generated constructor */
    static int apply(List<ClassNode> nodes) {
        int changed = 0;
        for (ClassNode n : nodes) {
            if (n.visibleAnnotations == null || n.visibleAnnotations.stream().noneMatch(a -> a.desc.equals(MOD))) continue;
            MethodNode original = null;
            for (MethodNode m : n.methods) {
                if (!m.name.equals("<init>") || (m.access & Opcodes.ACC_PUBLIC) == 0) continue;
                if (m.desc.contains(CONTEXT)) {
                    original = m;
                    break;
                }
            }
            if (original == null) continue;
            Type[] params = Type.getArgumentTypes(original.desc);
            boolean supported = true;
            for (Type p : params) {
                String d = p.getDescriptor();
                if (!d.equals(CONTEXT) && !d.equals(BUS) && !d.equals(CONTAINER) && !d.equals(DIST)) supported = false;
            }
            if (!supported) continue;
            MethodNode bridge = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(" + BUS + CONTAINER + ")V", null, null);
            bridge.visitCode();
            bridge.visitVarInsn(Opcodes.ALOAD, 0);
            for (Type p : params) {
                switch (p.getDescriptor()) {
                    case CONTEXT -> bridge.visitMethodInsn(Opcodes.INVOKESTATIC, CONTEXT_OWNER, "get", "()" + CONTEXT, false);
                    case BUS -> bridge.visitVarInsn(Opcodes.ALOAD, 1);
                    case CONTAINER -> bridge.visitVarInsn(Opcodes.ALOAD, 2);
                    default -> bridge.visitFieldInsn(Opcodes.GETSTATIC, "net/neoforged/fml/loading/FMLEnvironment", "dist", DIST);
                }
            }
            bridge.visitMethodInsn(Opcodes.INVOKESPECIAL, n.name, "<init>", original.desc, false);
            bridge.visitInsn(Opcodes.RETURN);
            bridge.visitMaxs(params.length + 2, 3);
            bridge.visitEnd();
            // every public constructor, not only the delegated one: a mod may keep a no-argument one beside it for older Forge
            for (MethodNode m : n.methods) {
                if (m == original || m.name.equals("<init>") && (m.access & Opcodes.ACC_PUBLIC) != 0) m.access &= ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE);
            }
            List<MethodNode> methods = new ArrayList<>(n.methods);
            methods.add(bridge);
            n.methods = methods;
            changed++;
        }
        return changed;
    }
}
