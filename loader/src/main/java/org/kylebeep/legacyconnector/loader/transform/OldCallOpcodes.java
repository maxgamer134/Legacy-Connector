package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code MethodInsnNode.setOpcode} as ASM 4 had it, which mods up to 1.7.2 were compiled against: the opcode alone said whether the call is one of an interface.
 * Since ASM 5 the node has a flag of its own beside the opcode, which {@code setOpcode} leaves as it was. ForgeMultipart 1.6.4 turns its traits into interfaces
 * while the game runs and their calls into INVOKEINTERFACE: such a call named a class's method, and the JVM refused the class ("Illegal type at constant pool
 * entry"), so no block with a part that lets others into its space could be made.
 */
final class OldCallOpcodes {
    private static final String CALL = "org/objectweb/asm/tree/MethodInsnNode";

    private OldCallOpcodes() {}

    /** Forge had ASM 4 up to 1.7.2 and ASM 5 in 1.7.10, which runs the 1.7.2 jars here. {@code source}: the jar's {@link LegacyJar#sourceVersion}. */
    static boolean writtenFor(LegacyVersion version, LegacyVersion source) {
        return version.numericIds() || source == LegacyVersion.V1_7_2;
    }

    /** What the classes get that core plugins load: all of them up to 1.6.4, of 1.7.10's only those of 1.7.2 jars. */
    static UnaryOperator<byte[]> ofCorePlugins(LegacyVersion api, List<LegacyJar> jars) throws IOException {
        if (api == LegacyVersion.V1_6_4) return OldCallOpcodes::apply;
        Set<String> old = new HashSet<>();
        for (LegacyJar jar : jars) {
            if (!writtenFor(jar.version, jar.sourceVersion)) continue;
            try (var zip = new ZipFile(jar.path.toFile())) {
                zip.stream().map(ZipEntry::getName).filter(n -> n.endsWith(".class")).forEach(n -> old.add(n.substring(0, n.length() - 6)));
            }
        }
        return old.isEmpty() ? UnaryOperator.identity() : bytes -> old.contains(new ClassReader(bytes).getClassName()) ? apply(bytes) : bytes;
    }

    /** The class with the flag set along with each opcode, or {@code bytes} itself when it sets none. */
    static byte[] apply(byte[] bytes) {
        String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
        if (!text.contains(CALL) || !text.contains("setOpcode")) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (apply(node) == 0) return bytes;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** @return how many calls of {@code setOpcode} set the flag now */
    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode method : node.methods) {
            boolean here = false;
            for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL || !call.owner.equals(CALL) || !call.name.equals("setOpcode")) continue;
                method.instructions.insertBefore(call, new InsnNode(Opcodes.DUP2));
                InsnList flag = new InsnList(); // itf = opcode == INVOKEINTERFACE, without a branch (no stack map frame): 1 - ((x | -x) >>> 31), x = opcode - 185
                flag.add(new IntInsnNode(Opcodes.SIPUSH, Opcodes.INVOKEINTERFACE));
                for (int op : new int[] {Opcodes.ISUB, Opcodes.DUP, Opcodes.INEG, Opcodes.IOR}) flag.add(new InsnNode(op));
                flag.add(new IntInsnNode(Opcodes.BIPUSH, 31));
                for (int op : new int[] {Opcodes.IUSHR, Opcodes.ICONST_1, Opcodes.SWAP, Opcodes.ISUB}) flag.add(new InsnNode(op));
                flag.add(new FieldInsnNode(Opcodes.PUTFIELD, CALL, "itf", "Z"));
                method.instructions.insert(call, flag);
                here = true;
                changed++;
            }
            if (here) method.maxStack += 2;
        }
        return changed;
    }
}
