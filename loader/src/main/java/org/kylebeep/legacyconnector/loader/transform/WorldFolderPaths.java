package org.kylebeep.legacyconnector.loader.transform;

import java.util.Collection;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod that asks for the world's name may look for the world's folder under it, and then finds the folder of another world with the same name (#848). In the jar of
 * such a mod every path made from text goes through {@code compat.jdk.WorldFolder}. A jar that lists all worlds means each by its folder, so it is left alone.
 */
public final class WorldFolderPaths implements Opcodes {
    private static final String HELPER = "org/kylebeep/legacyconnector/compat/jdk/WorldFolder";
    private static final String TEXT = "Ljava/lang/String;";

    private WorldFolderPaths() {}

    /** @param nodes all classes of one jar */
    public static int apply(Collection<ClassNode> nodes) {
        boolean asksName = false;
        for (ClassNode node : nodes) {
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (!(insn instanceof MethodInsnNode call)) continue;
                    if (call.name.equals("getSaveList") || call.name.equals("func_75799_b")) return 0;
                    if (call.desc.equals("()Ljava/lang/String;") && (call.name.equals("getWorldName") || call.name.equals("func_76065_j") || call.name.equals("func_71221_J"))) asksName = true;
                }
            }
        }
        if (asksName || !asksName) return 0;
        int count = 0;
        for (ClassNode node : nodes) for (MethodNode m : node.methods) count += apply(m);
        return count;
    }

    private static int apply(MethodNode m) {
        int count = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode call) || !call.owner.startsWith("java/")) continue;
            InsnList before = new InsnList();
            if (call.name.equals("<init>")) {
                switch (call.owner + call.desc) {
                    case "java/io/File(" + TEXT + ")V", "java/io/FileInputStream(" + TEXT + ")V", "java/io/FileOutputStream(" + TEXT + ")V", "java/io/FileReader(" + TEXT + ")V",
                            "java/io/FileWriter(" + TEXT + ")V", "java/io/PrintWriter(" + TEXT + ")V", "java/io/PrintStream(" + TEXT + ")V" -> before.add(path());
                    case "java/io/FileOutputStream(" + TEXT + "Z)V", "java/io/FileWriter(" + TEXT + "Z)V", "java/io/RandomAccessFile(" + TEXT + TEXT + ")V",
                            "java/io/PrintWriter(" + TEXT + TEXT + ")V", "java/io/PrintStream(" + TEXT + TEXT + ")V" -> first(before);
                    case "java/io/File(" + TEXT + TEXT + ")V" -> {
                        first(before);
                        child(before, TEXT);
                    }
                    case "java/io/File(Ljava/io/File;" + TEXT + ")V" -> child(before, "Ljava/io/File;");
                    default -> { }
                }
                if (before.size() == 0) continue;
                m.instructions.insertBefore(call, before);
                m.maxStack += 2;
                count++;
            } else if (call.desc.endsWith(")Ljava/nio/file/Path;") && (call.owner.equals("java/nio/file/Paths") && call.name.equals("get")
                    || call.owner.equals("java/nio/file/Path") && (call.name.equals("of") || call.name.equals("resolve")))) {
                var led = new MethodInsnNode(INVOKESTATIC, HELPER, "path", "(Ljava/nio/file/Path;)Ljava/nio/file/Path;", false);
                m.instructions.insert(call, led);
                insn = led;
                count++;
            }
        }
        return count;
    }

    private static MethodInsnNode path() {
        return new MethodInsnNode(INVOKESTATIC, HELPER, "path", "(" + TEXT + ")" + TEXT, false);
    }

    /** ..., text, other -> ..., led text, other */
    private static void first(InsnList to) {
        to.add(new InsnNode(SWAP));
        to.add(path());
        to.add(new InsnNode(SWAP));
    }

    /** ..., parent, child -> ..., parent, led child */
    private static void child(InsnList to, String parent) {
        to.add(new InsnNode(DUP2));
        to.add(new MethodInsnNode(INVOKESTATIC, HELPER, "child", "(" + parent + TEXT + ")" + TEXT, false));
        to.add(new InsnNode(SWAP));
        to.add(new InsnNode(POP));
    }
}
