package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What reaches the driver of settings the core profile refuses. */
class OldGlStateTest {
    private static final int FRONT = 0x404, BACK = 0x405, BOTH = 0x408, LINE = 0x1B01, FILL = 0x1B02;
    private final List<String> sent = new ArrayList<>();
    private int framebuffer;
    private OldGlState.Gl before;

    @BeforeEach
    void record() {
        before = OldGlState.gl;
        OldGlState.forget();
        OldGlState.gl = new OldGlState.Gl() {
            @Override
            public void hint(int target, int mode) {
                sent.add("hint " + Integer.toHexString(target));
            }

            @Override
            public void polygonMode(int mode) {
                sent.add("mode " + Integer.toHexString(mode));
            }

            @Override
            public int framebuffer(boolean drawn) {
                return framebuffer;
            }

            @Override
            public void buffer(boolean drawn, int name) {
                sent.add((drawn ? "draw " : "read ") + Integer.toHexString(name));
            }
        };
    }

    @AfterEach
    void back() {
        OldGlState.gl = before;
        OldGlState.forget();
    }

    @Test
    void onlyHintsTheCoreProfileHas() {
        for (int target : new int[] {0xC50, 0xC51, 0xC52, 0xC53, 0xC54, 0x8192, 0x84EF, 0x8B8B}) OldGlState.glHint(target, 0x1102);
        assertEquals(List.of("hint c52", "hint c53", "hint 84ef", "hint 8b8b"), sent);
    }

    @Test
    void aPolygonModeCountsWhenBothSidesAgree() {
        OldGlState.glPolygonMode(BOTH, LINE);
        OldGlState.glPolygonMode(FRONT, FILL);
        assertEquals(List.of("mode 1b01"), sent);
        OldGlState.glPolygonMode(BACK, FILL);
        assertEquals(List.of("mode 1b01", "mode 1b02"), sent);
    }

    @Test
    void theWindowsBuffersAreNotAFramebufferObjects() {
        framebuffer = 3;
        OldGlState.glReadBuffer(BACK);
        OldGlState.glDrawBuffer(FRONT);
        OldGlState.glDrawBuffer(0);
        OldGlState.glReadBuffer(0x8CE0);
        framebuffer = 0;
        OldGlState.glReadBuffer(FRONT);
        assertEquals(List.of("draw 0", "read 8ce0", "read 404"), sent);
    }

    @Test
    void theShimAsksHere() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = OldGlStateTest.class.getResourceAsStream("/legacyconnector/v1_7_10/org/lwjgl/opengl/GL11.class")) {
            new ClassReader(in).accept(node, 0);
        }
        List<String> there = new ArrayList<>();
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode call && call.owner.equals("org/kylebeep/legacyconnector/core/glsl/OldGlState")) there.add(m.name + " " + call.name);
            }
        }
        assertEquals(List.of("glHint glHint", "glReadBuffer glReadBuffer", "glDrawBuffer glDrawBuffer"), there);
    }
}
