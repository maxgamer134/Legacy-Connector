package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The HUD draws the chat in one place, the one {@link GuiChatCancelledLegacy1182Mixin} leaves out for a cancelled chat. */
class GuiChatCancelledTargetTest {
    @Test
    void theChatIsDrawnInOnePlace() throws Exception {
        ClassNode gui = new ClassNode();
        try (var in = GuiChatCancelledTargetTest.class.getClassLoader().getResourceAsStream("net/minecraft/client/gui/Gui.class")) {
            new ClassReader(in).accept(gui, ClassReader.SKIP_DEBUG);
        }
        int found = 0;
        for (var m : gui.methods) {
            if (!m.name.equals("renderChat")) continue;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode c && c.owner.equals("net/minecraft/client/gui/components/ChatComponent") && c.name.equals("render")
                        && c.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V")) found++;
            }
        }
        assertEquals(1, found);
    }
}
