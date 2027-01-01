package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Places in 1.12.2's EntityRenderer that mods' mixins name: without the place the hook is left out and nobody is told. */
class EntityRendererHookPoints1122Test {
    private static MethodNode method(String name, String desc) throws java.io.IOException {
        var node = new ClassNode();
        try (var in = EntityRenderer.class.getResourceAsStream("EntityRenderer.class")) {
            new ClassReader(in).accept(node, 0);
        }
        var found = node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElse(null);
        assertNotNull(found, name + desc);
        return found;
    }

    /** SecurityCraft's camera feed takes the fog colour where the framebuffer is cleared to it. */
    @Test
    void theFogColourIsClearedToOnce() throws java.io.IOException {
        int calls = 0;
        for (var insn : method("updateFogColor", "(F)V").instructions) {
            if (insn instanceof MethodInsnNode m && m.name.equals("clearColor") && m.owner.endsWith("/GlStateManager") && m.desc.equals("(FFFF)V")) calls++;
        }
        assertEquals(1, calls);
    }

    /** As in the original's renderWorldPass: first the colour, then the world. */
    @Test
    void aSecondViewBeginsWithItsFogColour() throws java.io.IOException {
        var calls = new java.util.ArrayList<String>();
        for (var insn : method("renderWorld", "(FJ)V").instructions) if (insn instanceof MethodInsnNode m) calls.add(m.name);
        assertEquals(java.util.List.of("superWorld", "renderWorldPass"), calls);
        calls.clear();
        for (var insn : method("renderWorldPass", "(IFJ)V").instructions) if (insn instanceof MethodInsnNode m) calls.add(m.owner.substring(m.owner.lastIndexOf('/') + 1) + "." + m.name);
        // Frustum's place through the interface: a mixin names ICamera.setPosition
        assertEquals(java.util.List.of("EntityRenderer.updateFogColor", "Frustum.<init>", "WorldFrame1122.origin", "ICamera.setPosition",
                "EntityRenderer.getFOVModifier", "SecondView1122.renderWorld"), calls);
    }

    /** Every method SecurityCraft's one mixin on the class names: with one missing none of its hooks is applied. */
    @Test
    void everyMethodAViewsMixinNamesIsThere() throws java.io.IOException {
        method("updateFovModifierHand", "()V");
        method("renderWorldPass", "(IFJ)V");
        method("getFOVModifier", "(FZ)F");
        method("updateCameraAndRender", "(FJ)V");
        method("setupCameraTransform", "(FI)V");
        method("updateFogColor", "(F)V");
        method("orientCamera", "(F)V");
    }

    /** SecurityCraft's camera zoom changes the constant 1.0F: a second one would be changed too. */
    @Test
    void theZoomStartsFromTheOnlyOne() throws java.io.IOException {
        int ones = 0;
        for (var insn : method("updateFovModifierHand", "()V").instructions) if (insn.getOpcode() == Opcodes.FCONST_1) ones++;
        assertEquals(1, ones);
    }
}
