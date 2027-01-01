package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.multiplayer.ClientLevel;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Where the client adds an entity: after the join event and after the one with the same number was taken out, at one place. */
class ClientEntityGoneWhileJoiningTest {
    @Test
    void theClientAddsAtOnePlaceAfterTheEvent() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = ClientLevel.class.getResourceAsStream("ClientLevel.class")) {
            new ClassReader(in).accept(node, 0);
        }
        String calls = "";
        for (var method : node.methods) {
            if (!method.name.equals("addEntity")) continue;
            for (var insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.name.equals("post") || call.name.equals("removeEntity")) calls += call.name + " ";
                if (call.name.equals("addEntity")) calls += call.owner.substring(call.owner.lastIndexOf('/') + 1) + call.desc;
            }
        }
        assertEquals("post removeEntity TransientEntitySectionManager(Lnet/minecraft/world/level/entity/EntityAccess;)V", calls);
    }
}
