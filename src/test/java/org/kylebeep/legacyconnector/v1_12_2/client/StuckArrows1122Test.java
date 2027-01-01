package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Arrows stuck in a body are drawn as 1.12.2 did it: an arrow entity, by whatever renderer is registered for arrows. */
class StuckArrows1122Test {
    @Test
    void byTheRendererOfArrows() throws Exception {
        var type = new ClassNode();
        var layer = legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArrow.class;
        try (var in = layer.getResourceAsStream("LayerArrow.class")) {
            new ClassReader(in).accept(type, 0);
        }
        List<String> calls = new ArrayList<>();
        for (var method : type.methods) {
            for (var insn : method.instructions) if (insn instanceof MethodInsnNode call && (call.name.equals("renderEntity") || call.owner.endsWith("/RenderArrow"))) calls.add(call.name);
        }
        assertEquals(List.of("renderEntity"), calls);
    }
}
