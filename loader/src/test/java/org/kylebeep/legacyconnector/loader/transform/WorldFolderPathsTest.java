package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** Paths of a jar that asks for the world's name go through the layer (#848); the operand stack keeps its shape. */
class WorldFolderPathsTest implements Opcodes {
    private static final String TEXT = "Ljava/lang/String;";

    private static ClassNode node(String name) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static ClassNode asks(String method) {
        ClassNode n = node("t/Asks");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "(Lnet/minecraft/world/storage/WorldInfo;)V", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, "net/minecraft/world/storage/WorldInfo", method, "()Ljava/lang/String;", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        return n;
    }

    private static final String[][] MADE = {
            {"java/io/File", "(" + TEXT + ")V"}, {"java/io/File", "(" + TEXT + TEXT + ")V"}, {"java/io/File", "(Ljava/io/File;" + TEXT + ")V"},
            {"java/io/FileInputStream", "(" + TEXT + ")V"}, {"java/io/FileOutputStream", "(" + TEXT + ")V"}, {"java/io/FileOutputStream", "(" + TEXT + "Z)V"},
            {"java/io/FileReader", "(" + TEXT + ")V"}, {"java/io/FileWriter", "(" + TEXT + ")V"}, {"java/io/FileWriter", "(" + TEXT + "Z)V"},
            {"java/io/PrintWriter", "(" + TEXT + ")V"}, {"java/io/PrintWriter", "(" + TEXT + TEXT + ")V"}, {"java/io/PrintStream", "(" + TEXT + ")V"},
            {"java/io/PrintStream", "(" + TEXT + TEXT + ")V"}, {"java/io/RandomAccessFile", "(" + TEXT + TEXT + ")V"}};

    /** One class that opens paths in every way. */
    private static ClassNode opens() {
        ClassNode n = node("t/Opens");
        for (String[] made : MADE) {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f" + n.methods.size(), "()V", null, null);
            m.visitTypeInsn(NEW, made[0]);
            m.visitInsn(DUP);
            int size = 2;
            for (var type : org.objectweb.asm.Type.getArgumentTypes(made[1])) {
                m.visitInsn(type.getSort() == org.objectweb.asm.Type.BOOLEAN ? ICONST_1 : ACONST_NULL);
                size++;
            }
            m.visitMethodInsn(INVOKESPECIAL, made[0], "<init>", made[1], false);
            m.visitInsn(POP);
            m.visitInsn(RETURN);
            m.maxStack = size;
            n.methods.add(m);
        }
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "paths", "()V", null, null);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKESTATIC, "java/nio/file/Paths", "get", "(" + TEXT + "[" + TEXT + ")Ljava/nio/file/Path;", false);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKEINTERFACE, "java/nio/file/Path", "resolve", "(" + TEXT + ")Ljava/nio/file/Path;", true);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.maxStack = 2;
        n.methods.add(m);
        return n;
    }

    private static int helperCalls(ClassNode n) {
        int count = 0;
        for (MethodNode m : n.methods) {
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof MethodInsnNode c && c.owner.equals("org/kylebeep/legacyconnector/compat/jdk/WorldFolder")) count++;
            }
        }
        return count;
    }

    @Test
    void everyPathOfTheJarIsAsked() throws Exception {
        for (String name : new String[] {"getWorldName", "func_76065_j"}) {
            ClassNode opens = opens();
            assertEquals(MADE.length + 2, WorldFolderPaths.apply(List.of(opens, asks(name))));
            assertEquals(MADE.length + 2 + 1, helperCalls(opens)); // File(String, String): both parts
            for (MethodNode m : opens.methods) new Analyzer<>(new BasicVerifier()).analyze(opens.name, m);
        }
    }

    @Test
    void aJarThatNeverAsksTheNameOrListsAllWorldsStays() {
        ClassNode opens = opens();
        assertEquals(0, WorldFolderPaths.apply(List.of(opens, asks("getFolderName"))));
        ClassNode lists = asks("getWorldName");
        lists.methods.get(0).instructions.insert(new MethodInsnNode(INVOKEINTERFACE, "net/minecraft/world/storage/ISaveFormat", "getSaveList", "()Ljava/util/List;", true));
        assertEquals(0, WorldFolderPaths.apply(List.of(opens, lists)));
        assertEquals(0, helperCalls(opens));
    }
}
