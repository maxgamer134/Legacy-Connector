package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A 1.16.5 to 1.20.1 library opening another mod's file by path (Patchouli 1.16: {@code FileSystems.newFileSystem(modFile.getFilePath(), null)})
 * reaches ModJarFiles through the 1.20.1 tables, as older jars do through JavaCompatRedirects (runtime ModJarFilesTest: what it then sees).
 */
class ModJarFileRows1201Test {
    private static final String HELPER = "org/kylepitcock/legacyconnector/compat/jdk/ModJarFiles";

    private static MethodNode opener() {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "scan", "(Ljava/nio/file/Path;Ljava/io/File;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/nio/file/FileSystems", "newFileSystem",
                "(Ljava/nio/file/Path;Ljava/lang/ClassLoader;)Ljava/nio/file/FileSystem;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        for (String type : List.of("java/util/zip/ZipFile", "java/util/jar/JarFile")) {
            m.instructions.add(new TypeInsnNode(Opcodes.NEW, type));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", "(Ljava/io/File;)V", false));
            m.instructions.add(new InsnNode(Opcodes.POP));
        }
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 2;
        return m;
    }

    @Test
    void pathOpenersOfA1165To1201JarReachModJarFiles() {
        for (String source : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            MethodNode m = opener();
            ClassNode node = new ClassNode();
            node.version = Opcodes.V17;
            node.access = Opcodes.ACC_PUBLIC;
            node.name = "liba/BookScanner";
            node.superName = "java/lang/Object";
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            assertNull(Arrays.stream(m.instructions.toArray()).filter(i -> i.getOpcode() == Opcodes.NEW).findFirst().orElse(null), source + ": NEW is gone");
            List<String> calls = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i)
                    .map(c -> (c.getOpcode() == Opcodes.INVOKESTATIC ? "" : "!") + c.owner + "." + c.name + c.desc).toList();
            assertEquals(List.of(HELPER + ".newFileSystem(Ljava/nio/file/Path;Ljava/lang/ClassLoader;)Ljava/nio/file/FileSystem;",
                    HELPER + ".zipFile(Ljava/io/File;)Ljava/util/zip/ZipFile;", HELPER + ".jarFile(Ljava/io/File;)Ljava/util/jar/JarFile;"), calls, source);
        }
    }

    @Test
    void aSubclassesSuperCallStays() {
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/io/File;)V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/zip/ZipFile", "<init>", "(Ljava/io/File;)V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = "liba/OwnZip";
        node.superName = "java/util/zip/ZipFile";
        node.methods.add(init);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));
        AbstractInsnNode call = Arrays.stream(init.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).findFirst().orElseThrow();
        assertEquals("java/util/zip/ZipFile.<init>", ((MethodInsnNode) call).owner + "." + ((MethodInsnNode) call).name);
        assertEquals(0, JavaCompatRedirects.apply(node), "nor do the older jars' redirects touch it");
    }
}
