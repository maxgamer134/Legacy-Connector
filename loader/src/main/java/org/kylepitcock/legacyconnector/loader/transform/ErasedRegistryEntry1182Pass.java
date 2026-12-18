package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forward stage B: Forge 41 removed {@code IForgeRegistryEntry} and {@code ForgeRegistryEntry}, which the stage maps to {@code Object}. On a jar that
 * went through stage B this pass repairs two things the erasure changes:
 * <ul>
 *   <li>{@code instanceof IForgeRegistryEntry} became {@code instanceof Object}, true for every value (a recipe helper took an ingredient for an
 *       item). {@code instanceof Object} (which javac does not emit for source code of its own) asks {@code Registry1182.isRegistryEntry} instead:
 *       whether the value is an entry of a registry.</li>
 *   <li>A class that extended {@code ForgeRegistryEntry<T>} (its generic signature still says {@code Object<T>}) inherited a class method
 *       {@code getRegistryName()}, which won over a default method of the same name in the mod's own interfaces. Now that it inherits none, such a
 *       default answered for it (one calling back into the class looped forever). The class gets {@code getRegistryName()} of its own, reading the
 *       name the layer keeps ({@code RegistryNames1182}), and its signature names plain {@code Object}.</li>
 * </ul>
 */
final class ErasedRegistryEntry1182Pass {
    static final String HELPER = "org/kylepitcock/legacyconnector/v1_18_2/Registry1182";
    static final String NAMES = "org/kylepitcock/legacyconnector/v1_18_2/migrate/RegistryNames1182";
    private static final String NAME_DESC = "()Lnet/minecraft/resources/ResourceLocation;";

    private ErasedRegistryEntry1182Pass() {}

    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.INSTANCEOF && t.desc.equals("java/lang/Object")) {
                    MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "isRegistryEntry", "(Ljava/lang/Object;)Z", false);
                    m.instructions.set(t, call);
                    in = call;
                    n++;
                }
            }
        }
        String erased = erasedSuperSignature(node.signature);
        if (erased != null && (node.access & Opcodes.ACC_INTERFACE) == 0 && "java/lang/Object".equals(node.superName)) {
            node.signature = erased;
            n++;
            boolean declared = node.methods.stream().anyMatch(m -> m.name.equals("getRegistryName") && m.desc.equals(NAME_DESC));
            if (!declared) {
                MethodNode get = new MethodNode(Opcodes.ACC_PUBLIC, "getRegistryName", NAME_DESC, null, null);
                get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                get.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NAMES, "getRegistryName", "(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;", false));
                get.instructions.add(new InsnNode(Opcodes.ARETURN));
                get.maxStack = 1;
                get.maxLocals = 1;
                node.methods.add(get);
                n++;
            }
        }
        return n;
    }

    /** The class signature with a superclass {@code Object<...>} (an erased {@code ForgeRegistryEntry<T>}) made plain {@code Object}, or null. */
    static String erasedSuperSignature(String signature) {
        if (signature == null) return null;
        int i = 0;
        if (signature.startsWith("<")) {
            i = skipAngles(signature, 0);
            if (i < 0) return null;
        }
        String object = "Ljava/lang/Object<";
        if (!signature.startsWith(object, i)) return null;
        int close = skipAngles(signature, i + object.length() - 1);
        if (close < 0 || close >= signature.length() || signature.charAt(close) != ';') return null;
        return signature.substring(0, i) + "Ljava/lang/Object;" + signature.substring(close + 1);
    }

    /** The index after the '>' matching the '<' at {@code open}, or -1. */
    private static int skipAngles(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') depth++;
            else if (c == '>' && --depth == 0) return i + 1;
        }
        return -1;
    }
}
