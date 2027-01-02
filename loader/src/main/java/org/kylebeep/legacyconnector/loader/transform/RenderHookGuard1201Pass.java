package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The injector handlers a mod's mixin puts into the client's render classes run inside a guard ({@code RenderHookGuard1201}). A mod whose class could not be
 * initialized is kept, but its render hooks read that mod's registries: the first frame of the world then ended the game. A handler whose answer for "as
 * without the mod" is known gets the guard: an {@code @Inject} or {@code @ModifyArgs} returns, a value modifier answers the value it was handed, a wrapper
 * calls the operation it wraps, a condition says yes. {@code @Redirect} and {@code @Overwrite} have no such answer and stay as they are.
 */
final class RenderHookGuard1201Pass {
    static final String GUARD = "org/kylebeep/legacyconnector/v1_20_1/migrate/RenderHookGuard1201";

    private static final String[] RENDER = {
            "net/minecraft/client/renderer/", "net/minecraft/client/gui/", "net/minecraft/client/particle/", "net/minecraft/client/model/",
            "net/minecraft/client/Camera", "com/mojang/blaze3d/"};

    private RenderHookGuard1201Pass() {}

    /** Guards the handlers of a mixin whose targets are all render classes; {@code mods}: the ids of the mixin's jar. Answers how many. */
    static int apply(ClassNode node, List<String> mods, List<String> notes) {
        List<String> targets = Mixin1201.targetsOf(node);
        if (targets.isEmpty() || mods.isEmpty() || (node.access & Opcodes.ACC_INTERFACE) != 0 || !targets.stream().allMatch(RenderHookGuard1201Pass::render)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0 || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;
            AnnotationNode injector = injector(m);
            if (injector != null && guard(node, m, injector, String.join(",", mods))) n++;
        }
        if (n > 0) notes.add("Mixin " + node.name + ": " + n + " render hook(s) guarded: if a class of the mod cannot be initialized, the hook is left out and said once");
        return n;
    }

    private static boolean render(String target) {
        for (String p : RENDER) if (target.startsWith(p)) return true;
        return false;
    }

    private static AnnotationNode injector(MethodNode m) {
        for (List<AnnotationNode> list : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list != null) for (AnnotationNode a : list) if (InjectorCopy.isInjector(a)) return a;
        }
        return null;
    }

    private static boolean guard(ClassNode node, MethodNode m, AnnotationNode injector, String mods) {
        String kind = injector.desc.substring(injector.desc.lastIndexOf('/') + 1, injector.desc.length() - 1);
        Type[] args = Type.getArgumentTypes(m.desc);
        Type ret = Type.getReturnType(m.desc);
        int first = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        int[] slots = new int[args.length];
        for (int i = 0, slot = first; i < args.length; i++) {
            slots[i] = slot;
            slot += args[i].getSize();
        }
        int operation = -1;
        for (int i = 0; i < args.length && operation < 0; i++) {
            if (args[i].getSort() == Type.OBJECT && args[i].getInternalName().endsWith("/wrapoperation/Operation")) operation = i;
        }
        // which parameters the answer needs: they are copied before the handler runs, as its code may write its parameters' slots
        int[] needed;
        if (operation >= 0) {
            needed = new int[operation + 1];
            for (int i = 0; i <= operation; i++) needed[i] = i;
        } else if (ret.getSort() == Type.VOID) {
            if (!kind.equals("Inject") && !kind.equals("ModifyArgs")) return false;
            needed = new int[0];
        } else if (kind.equals("WrapWithCondition")) {
            if (ret.getSort() != Type.BOOLEAN) return false;
            needed = new int[0];
        } else if (kind.startsWith("Modify")) {
            int value = original(injector, kind, args, ret);
            if (value < 0) return false;
            needed = new int[] {value};
        } else {
            return false;
        }
        int local = Math.max(m.maxLocals, (Type.getArgumentsAndReturnSizes(m.desc) >> 2));
        int[] copies = new int[needed.length];
        InsnList save = new InsnList();
        for (int i = 0; i < needed.length; i++) {
            Type t = args[needed[i]];
            copies[i] = local;
            save.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slots[needed[i]]));
            save.add(new VarInsnNode(t.getOpcode(Opcodes.ISTORE), local));
            local += t.getSize();
        }
        String key = node.name.replace('/', '.') + "." + m.name + m.desc;
        LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
        InsnList before = save;
        before.add(new FieldInsnNode(Opcodes.GETSTATIC, GUARD, "any", "Z"));
        before.add(new JumpInsnNode(Opcodes.IFEQ, start));
        before.add(new LdcInsnNode(key));
        before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "dead", "(Ljava/lang/String;)Z", false));
        before.add(new JumpInsnNode(Opcodes.IFEQ, start));
        before.add(asWithout(args, ret, kind, operation, copies));
        before.add(start);
        m.instructions.insert(before);
        m.instructions.add(end);
        m.instructions.add(handler);
        // through a local, as javac does: Sinytra Connector's adapter looks for the instruction behind every argument of a call, and a caught error has none
        m.instructions.add(new VarInsnNode(Opcodes.ASTORE, local));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, local));
        m.instructions.add(new LdcInsnNode(key));
        m.instructions.add(new LdcInsnNode(mods));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "failed", "(Ljava/lang/Throwable;Ljava/lang/String;Ljava/lang/String;)V", false));
        m.instructions.add(asWithout(args, ret, kind, operation, copies));
        if (m.tryCatchBlocks == null) m.tryCatchBlocks = new ArrayList<>();
        // last: the handler's own try blocks keep priority
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/LinkageError"));
        m.maxLocals = local + 1;
        m.maxStack = Math.max(m.maxStack, 8);
        return true;
    }

    /** The parameter that holds the value a value modifier was handed, or -1 when it cannot be told. */
    private static int original(AnnotationNode injector, String kind, Type[] args, Type ret) {
        if (args.length == 0) return -1;
        if (!kind.equals("ModifyArg") || args.length == 1) return args[0].equals(ret) ? 0 : -1;
        // a @ModifyArg handler may take all arguments of the call: the one at the index, else the only one of the type
        Object index = null;
        for (int i = 0; injector.values != null && i + 1 < injector.values.size(); i += 2) if ("index".equals(injector.values.get(i))) index = injector.values.get(i + 1);
        if (index instanceof Integer i && i >= 0) return i < args.length && args[i].equals(ret) ? i : -1;
        int found = -1;
        for (int i = 0; i < args.length; i++) {
            if (!args[i].equals(ret)) continue;
            if (found >= 0) return -1;
            found = i;
        }
        return found;
    }

    /** The code that answers for the handler, returning. */
    private static InsnList asWithout(Type[] args, Type ret, String kind, int operation, int[] copies) {
        InsnList out = new InsnList();
        if (operation >= 0) {
            out.add(new VarInsnNode(Opcodes.ALOAD, copies[operation]));
            out.add(new IntInsnNode(Opcodes.SIPUSH, operation));
            out.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
            for (int i = 0; i < operation; i++) {
                out.add(new InsnNode(Opcodes.DUP));
                out.add(new IntInsnNode(Opcodes.SIPUSH, i));
                out.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), copies[i]));
                String box = box(args[i]);
                if (box != null) out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, box, "valueOf", "(" + args[i].getDescriptor() + ")L" + box + ";", false));
                out.add(new InsnNode(Opcodes.AASTORE));
            }
            out.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, args[operation].getInternalName(), "call", "([Ljava/lang/Object;)Ljava/lang/Object;", true));
            if (ret.getSort() == Type.VOID) {
                out.add(new InsnNode(Opcodes.POP));
            } else if (box(ret) != null) {
                out.add(new TypeInsnNode(Opcodes.CHECKCAST, box(ret)));
                out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, box(ret), ret.getClassName() + "Value", "()" + ret.getDescriptor(), false));
            } else {
                out.add(new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
            }
        } else if (kind.equals("WrapWithCondition")) {
            out.add(new InsnNode(Opcodes.ICONST_1));
        } else if (ret.getSort() != Type.VOID) {
            out.add(new VarInsnNode(ret.getOpcode(Opcodes.ILOAD), copies[0]));
        }
        out.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        return out;
    }

    private static String box(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.CHAR -> "java/lang/Character";
            case Type.BYTE -> "java/lang/Byte";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.FLOAT -> "java/lang/Float";
            case Type.LONG -> "java/lang/Long";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }
}
