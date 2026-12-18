package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A library interface of 1.20.1 that the installed 1.21.1 build declares as a class under the same (or the table's renamed) name: the mod's interface
 * calls on it become virtual calls. Linking accepts either opcode; the JVM does not ("Found class ..., but interface was expected" when the code runs).
 */
class NativeClassNow1201Test implements Opcodes {
    private static final String STYLE = "lib/ui/Style";
    private static final String SIG = "(II)L" + STYLE + ";";

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    private static Path nativeJar(Path dir, String name, int access) throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, access, name, null, "java/lang/Object", null);
        cw.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, "color", SIG, null, null).visitEnd();
        cw.visitEnd();
        Path jar = dir.resolve("native-ui.jar");
        try (OutputStream o = Files.newOutputStream(jar); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry(name + ".class"));
            z.write(cw.toByteArray());
            z.closeEntry();
        }
        return jar;
    }

    private static MethodInsnNode migratedCall() {
        ClassNode user = new ClassNode();
        user.version = V17; user.access = ACC_PUBLIC; user.name = "addon/Provider"; user.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "tint", "(L" + STYLE + ";)L" + STYLE + ";", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new InsnNode(ICONST_2));
        m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, STYLE, "color", SIG, true));
        m.instructions.add(new InsnNode(ARETURN));
        user.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(user);
        Mc1201Migration.apply(user, h);
        for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.name.equals("color")) return c;
        throw new AssertionError("the call is gone");
    }

    @Test
    void anInterfaceCallOnALibraryClassOfTheInstalledBuildBecomesVirtual(@TempDir Path dir) throws IOException {
        NativeClasses1201.setJars(List.of(nativeJar(dir, STYLE, ACC_PUBLIC | ACC_ABSTRACT)));
        MethodInsnNode call = migratedCall();
        assertEquals(INVOKEVIRTUAL, call.getOpcode());
        assertFalse(call.itf);
    }

    @Test
    void anInterfaceCallOnALibraryInterfaceStaysOne(@TempDir Path dir) throws IOException {
        NativeClasses1201.setJars(List.of(nativeJar(dir, STYLE, ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE)));
        MethodInsnNode call = migratedCall();
        assertEquals(INVOKEINTERFACE, call.getOpcode());
        assertTrue(call.itf);
    }

    @Test
    void withoutTheLibraryTheCallIsLeftAlone() {
        MethodInsnNode call = migratedCall();
        assertEquals(INVOKEINTERFACE, call.getOpcode());
        assertTrue(call.itf);
    }
}
