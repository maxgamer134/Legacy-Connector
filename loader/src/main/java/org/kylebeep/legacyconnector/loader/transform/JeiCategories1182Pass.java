package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Forward stage B: a recipe viewer plugin makes all its categories as arguments of one registration call, so one constructor that fails on the newer
 * viewer takes every category of the mod with it. In {@code registerCategories}, each {@code new SomeCategory(...)} goes through a method of its own
 * that logs the failure and gives null, which {@code Jei7Api.addRecipeCategories} leaves out.
 */
final class JeiCategories1182Pass {
    private static final String REGISTRATION = "mezz/jei/api/registration/IRecipeCategoryRegistration";
    private static final String CATEGORY = "mezz/jei/api/recipe/category/IRecipeCategory";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_18_2/jei7/Jei7Api";

    private JeiCategories1182Pass() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        return apply(node, name -> isCategory(name, h, 0));
    }

    private static boolean isCategory(String name, Mc1201Hierarchy h, int depth) {
        if (name.equals(CATEGORY)) return true;
        ClassNode c = depth > 20 ? null : h.modClass(name);
        if (c == null) return false;
        for (String i : c.interfaces) if (isCategory(i, h, depth + 1)) return true;
        return c.superName != null && isCategory(c.superName, h, depth + 1);
    }

    static int apply(ClassNode node, Predicate<String> category) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        List<MethodNode> made = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals("registerCategories") || !m.desc.equals("(L" + REGISTRATION + ";)V")) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof TypeInsnNode type) || type.getOpcode() != Opcodes.NEW || !category.test(type.desc)) continue;
                AbstractInsnNode dup = type.getNext();
                if (dup == null || dup.getOpcode() != Opcodes.DUP) continue;
                MethodInsnNode init = constructor(type);
                if (init == null) continue;
                MethodNode factory = factory("lc$newCategory" + made.size(), type.desc, init.desc);
                m.instructions.remove(dup);
                m.instructions.remove(type);
                m.instructions.set(init, new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, factory.name, factory.desc, false));
                made.add(factory);
            }
        }
        node.methods.addAll(made);
        return made.size();
    }

    /** The constructor call that belongs to this NEW; null when the arguments branch (their frames name the NEW). */
    private static MethodInsnNode constructor(TypeInsnNode made) {
        int nested = 0;
        for (AbstractInsnNode in = made.getNext(); in != null; in = in.getNext()) {
            if (in instanceof JumpInsnNode) return null;
            if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(made.desc)) nested++;
            if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && call.owner.equals(made.desc)) {
                if (nested-- == 0) return call;
            }
        }
        return null;
    }

    private static Object frameType(Type type) {
        return switch (type.getSort()) {
            case Type.LONG -> Opcodes.LONG;
            case Type.DOUBLE -> Opcodes.DOUBLE;
            case Type.FLOAT -> Opcodes.FLOAT;
            case Type.ARRAY -> type.getDescriptor();
            case Type.OBJECT -> type.getInternalName();
            default -> Opcodes.INTEGER;
        };
    }

    private static MethodNode factory(String name, String type, String init) {
        Type[] args = Type.getArgumentTypes(init);
        String desc = Type.getMethodDescriptor(Type.getObjectType(type), args);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
        m.instructions.add(start);
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, type));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        int slot = 0;
        for (Type arg : args) {
            m.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
            slot += arg.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", init, false));
        m.instructions.add(end);
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.instructions.add(handler);
        Object[] locals = java.util.Arrays.stream(args).map(JeiCategories1182Pass::frameType).toArray();
        m.instructions.add(new FrameNode(Opcodes.F_FULL, locals.length, locals, 1, new Object[] {"java/lang/Throwable"}));
        m.instructions.add(new LdcInsnNode(Type.getObjectType(type)));
        m.instructions.add(new InsnNode(Opcodes.SWAP));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "categoryFailed", "(Ljava/lang/Class;Ljava/lang/Throwable;)V", false));
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        m.maxStack = slot + 3;
        m.maxLocals = slot;
        return m;
    }
}
