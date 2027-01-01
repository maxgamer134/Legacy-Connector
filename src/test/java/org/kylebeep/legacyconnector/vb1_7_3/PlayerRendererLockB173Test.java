package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The render thread must not stand in line for a mod's generator lock to draw a player. */
class PlayerRendererLockB173Test {
    @Test void playerDrawTakesNoModLock() throws IOException {
        var used = new ArrayList<String>();
        try (var in = PlayerRendererLockB173Test.class.getResourceAsStream("client/PlayerRendererClientB173.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitMethodInsn(int opcode, String owner, String called, String desc, boolean itf) {
                            if (owner.equals("org/kylebeep/legacyconnector/core/LegacyModLocks")) used.add(called);
                        }
                    };
                }
            }, 0);
        }
        assertEquals(List.of(), used);
    }
}
