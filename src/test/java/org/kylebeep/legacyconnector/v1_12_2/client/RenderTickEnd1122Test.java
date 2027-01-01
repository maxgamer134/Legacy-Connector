package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Minecraft.runGameLoop called onRenderTickEnd after updateCameraAndRender, so after ForgeHooksClient.drawScreen had posted DrawScreenEvent.Post. */
class RenderTickEnd1122Test {
    /** The open screen is asked for first: a handler of that event may open another one, and the frame must end all the same. */
    @Test
    void theRenderTickEndsAfterTheScreensLastEvent() throws Exception {
        var type = new ClassNode();
        try (var in = ScreenEvents1122.class.getResourceAsStream("ScreenEvents1122.class")) {
            new ClassReader(in).accept(type, 0);
        }
        var method = type.methods.stream().filter(m -> m.name.equals("onRenderPost")).findFirst().orElseThrow();
        List<String> order = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof FieldInsnNode read && read.name.equals("screen")) order.add("open");
            if (insn instanceof TypeInsnNode made && made.getOpcode() == Opcodes.NEW && made.desc.endsWith("DrawScreenEvent$Post")) order.add("screen");
            if (insn instanceof MethodInsnNode call && call.name.equals("renderTickEnd")) order.add("tick end");
        }
        assertEquals(List.of("open", "screen", "tick end"), order);
    }
}
