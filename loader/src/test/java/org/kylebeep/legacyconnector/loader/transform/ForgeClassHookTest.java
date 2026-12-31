package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A coremod's hook at the end of a method of Forge's own is listed under the key its place in the run time has. */
class ForgeClassHookTest {
    private static final String SPLASH = "net/minecraftforge/fml/client/SplashProgress";
    private static final String DESC = "(Ljava/lang/String;I)I";

    private static ClassNode splash(boolean hooked) {
        ClassNode c = new ClassNode();
        c.name = SPLASH;
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "getHex", DESC, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "decode", "(Ljava/lang/String;)Ljava/lang/Integer;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I", false);
        if (hooked) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Hooks", "splash", "(ILjava/lang/String;)I", false));
        }
        m.visitInsn(Opcodes.IRETURN);
        c.methods.add(m);
        return c;
    }

    @Test
    void theHookIsListedAtTheEnd() {
        var hooks = CoremodHookDiscovery.hooks(splash(false), splash(true));
        assertEquals(1, hooks.size(), hooks.toString());
        assertEquals(SPLASH + ".getHex" + DESC + "#tail", hooks.getFirst().site());
        assertEquals("splash", hooks.getFirst().name());
    }

    @Test
    void theClassComesFromForgesJar(@TempDir Path dir) throws Exception {
        assertNull(ForgeBinPatches.NONE.forgeClass(SPLASH));
        Path jar = dir.resolve("forge.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(SPLASH + ".class"));
            zip.write(new byte[] {1, 2, 3});
        }
        // a jar without patches has no classes to give either: the scan then sees the vanilla ones only
        assertNull(ForgeBinPatches.read(jar, null).forgeClass(SPLASH));
        assertArrayEquals(new byte[] {1, 2, 3}, ForgeBinPatches.of(jar).forgeClass(SPLASH));
    }
}
