package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Which HUDs in {@code Minecraft.ingameGUI} are drawn in place of the game's. */
class OwnHud1122Test {
    private static final String HUD = "legacyconnector/v1_12_2/net/minecraft/client/gui/GuiIngame", MC = "(Llegacyconnector/v1_12_2/net/minecraft/client/Minecraft;)V";

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** A HUD class with a method that names a class of a mod that is not installed. */
    private static GuiIngame hud(String drawing) throws ReflectiveOperationException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "testmod/Hud", null, HUD, null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", MC, null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, HUD, "<init>", MC, false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        for (String[] m : new String[][] {{drawing, "(F)V"}, {"drawManaBar", "(Labsentmod/ManaBar;)V"}}) {
            MethodVisitor v = cw.visitMethod(Opcodes.ACC_PUBLIC, m[0], m[1], null, null);
            v.visitCode();
            v.visitInsn(Opcodes.RETURN);
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        cw.visitEnd();
        byte[] bytes = cw.toByteArray();
        Class<?> type = new ClassLoader(OwnHud1122Test.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (!name.equals("testmod.Hud")) throw new ClassNotFoundException(name);
                return defineClass(name, bytes, 0, bytes.length);
            }

            @Override
            public java.io.InputStream getResourceAsStream(String name) {
                return name.equals("testmod/Hud.class") ? new java.io.ByteArrayInputStream(bytes) : super.getResourceAsStream(name);
            }
        }.loadClass("testmod.Hud");
        assertThrows(NoClassDefFoundError.class, type::getDeclaredMethods, "the test's own premise");
        return (GuiIngame) type.getConstructor(Minecraft.class).newInstance((Object) null);
    }

    @Test
    void aHudThatNamesAnAbsentClassIsLookedAtWithoutIt() throws ReflectiveOperationException {
        assertTrue(Hud1122.replaces(hud("renderGameOverlay")));
        assertFalse(Hud1122.replaces(hud("drawExtras")), "draws nothing of its own: the game's HUD stays");
    }

    @Test
    void theGamesHudIsNoReplacement() {
        assertFalse(Hud1122.replaces(null));
        assertFalse(Hud1122.replaces(GuiIngame.mcc$INSTANCE));
        assertFalse(Hud1122.leavesOut(net.minecraft.resources.Identifier.withDefaultNamespace("hotbar")), "outside of a mod's HUD every layer is drawn");
    }

    /** F1 without a screen: the old game drew no HUD then, whoever made it. */
    @Test
    void aHiddenHudIsNotDrawn() throws ReflectiveOperationException {
        assertTrue(Hud1122.drawn(hud("renderGameOverlay"), false));
        assertFalse(Hud1122.drawn(hud("renderGameOverlay"), true));
    }
}
