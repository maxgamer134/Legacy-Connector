package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * fastutil 8.5.18 added {@code IntObjectBiConsumer} and its siblings (a {@code BiConsumer} whose {@code accept} takes primitives) and a {@code forEach} for
 * them on its maps; the game's fastutil has neither. {@link LegacyRemapper} names them {@code BiConsumer}, which the maps' own {@code forEach} takes, and
 * what is left of the primitive {@code accept} is boxed here: in lambdas, in classes that implement one and where a mod calls one.
 */
final class FastutilConsumers {
    static final String PLAIN = "java/util/function/BiConsumer";
    private static final String TYPES = "(?:Boolean|Byte|Char|Short|Int|Long|Float|Double|Object|Reference)";
    private static final Pattern NAME = Pattern.compile("it/unimi/dsi/fastutil/\\w+/" + TYPES + TYPES + "BiConsumer");
    private static final String ACCEPT = "(Ljava/lang/Object;Ljava/lang/Object;)V";

    private FastutilConsumers() {}

    static boolean is(String internalName) {
        return internalName.endsWith("BiConsumer") && NAME.matcher(internalName).matches();
    }

    /** For a renamed class; returns the number of places changed. */
    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof InvokeDynamicInsnNode indy && indy.name.equals("accept") && indy.desc.endsWith(")L" + PLAIN + ";") && indy.bsmArgs.length >= 3
                        && indy.bsmArgs[0] instanceof Type sam && primitive(sam.getDescriptor()) && indy.bsmArgs[2] instanceof Type called) {
                    indy.bsmArgs[0] = Type.getMethodType(ACCEPT);
                    Type[] args = called.getArgumentTypes();
                    indy.bsmArgs[2] = Type.getMethodType(Type.VOID_TYPE, boxed(args[0]), boxed(args[1]));
                    changed++;
                } else if (insn instanceof MethodInsnNode call && call.owner.equals(PLAIN) && call.name.equals("accept") && primitive(call.desc)) {
                    m.instructions.insertBefore(call, box(Type.getArgumentTypes(call.desc)));
                    call.desc = ACCEPT;
                    changed++;
                }
            }
        }
        if (node.interfaces.contains(PLAIN) && (node.access & Opcodes.ACC_INTERFACE) == 0) {
            MethodNode own = null;
            boolean plain = false;
            for (MethodNode m : node.methods) {
                if (!m.name.equals("accept") || (m.access & Opcodes.ACC_STATIC) != 0) continue;
                if (m.desc.equals(ACCEPT)) plain = true;
                else if (primitive(m.desc)) own = m;
            }
            if (own != null && !plain) {
                node.methods.add(bridge(node.name, own));
                changed++;
            }
        }
        // a map that overrides both forEach methods has the same one twice now
        Set<String> seen = new HashSet<>();
        if (node.methods.removeIf(m -> !seen.add(m.name + m.desc) && m.name.equals("forEach") && m.desc.equals("(L" + PLAIN + ";)V"))) changed++;
        return changed;
    }

    /** Whether the descriptor is a two-argument void one with a primitive argument. */
    private static boolean primitive(String desc) {
        Type[] args = Type.getArgumentTypes(desc);
        return args.length == 2 && desc.endsWith(")V") && (isPrimitive(args[0]) || isPrimitive(args[1]));
    }

    private static boolean isPrimitive(Type t) {
        return t.getSort() < Type.ARRAY;
    }

    private static Type boxed(Type t) {
        return isPrimitive(t) ? Type.getObjectType(wrapper(t)) : t;
    }

    private static String wrapper(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.CHAR -> "java/lang/Character";
            case Type.BYTE -> "java/lang/Byte";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.FLOAT -> "java/lang/Float";
            case Type.LONG -> "java/lang/Long";
            default -> "java/lang/Double";
        };
    }

    private static MethodInsnNode valueOf(Type t) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, wrapper(t), "valueOf", "(" + t.getDescriptor() + ")L" + wrapper(t) + ";", false);
    }

    /** Boxes the two values on top of the stack. */
    private static InsnList box(Type[] args) {
        InsnList out = new InsnList();
        if (isPrimitive(args[1])) out.add(valueOf(args[1]));
        if (!isPrimitive(args[0])) return out;
        if (args[0].getSize() == 2) {
            out.add(new InsnNode(Opcodes.DUP_X2));
            out.add(new InsnNode(Opcodes.POP));
        } else {
            out.add(new InsnNode(Opcodes.SWAP));
        }
        out.add(valueOf(args[0]));
        out.add(new InsnNode(Opcodes.SWAP));
        return out;
    }

    /** {@code accept(Object, Object)} of a class that implements the primitive one. */
    private static MethodNode bridge(String owner, MethodNode own) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC, "accept", ACCEPT, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        Type[] args = Type.getArgumentTypes(own.desc);
        for (int i = 0; i < 2; i++) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i + 1));
            m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, boxed(args[i]).getInternalName()));
            if (isPrimitive(args[i])) m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, wrapper(args[i]), args[i].getClassName() + "Value", "()" + args[i].getDescriptor(), false));
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, own.name, own.desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 5;
        m.maxLocals = 3;
        return m;
    }
}
