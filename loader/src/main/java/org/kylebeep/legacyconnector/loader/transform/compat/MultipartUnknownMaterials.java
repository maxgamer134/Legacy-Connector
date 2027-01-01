package org.kylebeep.legacyconnector.loader.transform.compat;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge Multipart (1.7.10 and 1.12.2): a microblock whose saved material no mod knows keeps that name and writes it again. {@code Microblock.load} keeps only the
 * material's number, 0 for an unknown name, and {@code save} writes the name of number 0. Every saved microblock goes through these two methods. The
 * runtime's {@code compat.multipart.UnknownMaterials} decides.
 */
public final class MultipartUnknownMaterials {
    static final String PART = "codechicken/microblock/Microblock";
    static final String HELPER = "org/kylebeep/legacyconnector/compat/multipart/UnknownMaterials";
    static final String FIELD = "legacyconnector$savedMaterial";
    private static final String STRING = "Ljava/lang/String;";

    private MultipartUnknownMaterials() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_7_10 && version != LegacyVersion.V1_12_2 || !node.name.equals(PART)) return 0;
        MethodNode load = method(node, "load"), save = method(node, "save");
        if (load == null || save == null || node.methods.stream().noneMatch(m -> m.name.equals("material") && m.desc.equals("()I"))) return 0;
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_SYNTHETIC, FIELD, STRING, null, null));
        String tag = load.desc.substring(1, load.desc.indexOf(')'));
        beforeReturns(load, () -> {
            var code = new InsnList();
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            material(code);
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "read", "(" + tag + "ILjava/lang/Object;)" + STRING, false));
            code.add(new FieldInsnNode(Opcodes.PUTFIELD, PART, FIELD, STRING));
            return code;
        });
        beforeReturns(save, () -> {
            var code = new InsnList();
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            material(code);
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new FieldInsnNode(Opcodes.GETFIELD, PART, FIELD, STRING));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "write", "(" + tag + "I" + STRING + ")V", false));
            return code;
        });
        return 1;
    }

    private static void material(InsnList code) {
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PART, "material", "()I", false));
    }

    private static MethodNode method(ClassNode node, String name) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(name) && m.desc.startsWith("(Llegacyconnector/") && m.desc.endsWith("/net/minecraft/nbt/NBTTagCompound;)V") && m.desc.indexOf(';') == m.desc.length() - 3) return m;
        }
        return null;
    }

    private static void beforeReturns(MethodNode m, java.util.function.Supplier<InsnList> code) {
        for (AbstractInsnNode insn : m.instructions.toArray()) if (insn.getOpcode() == Opcodes.RETURN) m.instructions.insertBefore(insn, code.get());
        m.maxStack = Math.max(m.maxStack, 4);
    }
}
