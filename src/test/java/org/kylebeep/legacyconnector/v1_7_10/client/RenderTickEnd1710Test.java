package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * Minecraft.runGameLoop called onRenderTickEnd after EntityRenderer.updateCameraAndRender, so after GuiIngameForge had posted its text, Post(TEXT) and
 * Post(ALL): what a mod draws or reads at the end of the render tick has those below it.
 */
class RenderTickEnd1710Test {
    @Test
    void theRenderTickEndsAfterTheLastHudEvent() throws Exception {
        var type = new ClassNode();
        try (var in = HudEvents1710.class.getResourceAsStream("HudEvents1710.class")) {
            new ClassReader(in).accept(type, 0);
        }
        var method = type.methods.stream().filter(m -> m.name.equals("postEnd")).findFirst().orElseThrow();
        List<String> order = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC && field.owner.endsWith("$ElementType")) order.add(field.name);
            if (insn instanceof MethodInsnNode call && (call.name.equals("drawText1710") || call.name.equals("postTickEnd"))) order.add(call.name);
        }
        assertEquals(List.of("drawText1710", "TEXT", "ALL", "postTickEnd"), order);
    }
}
