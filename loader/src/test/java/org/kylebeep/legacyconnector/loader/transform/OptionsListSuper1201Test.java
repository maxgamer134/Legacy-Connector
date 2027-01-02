package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's own subclass of {@code OptionsList} keeps its six-argument super call, on the layer's super class (Concerto). */
class OptionsListSuper1201Test {
    private static final String LIST = "net/minecraft/client/gui/components/OptionsList";

    @Test
    void theSubclassMovesToTheClassWithTheOldConstructor() {
        ClassNode node = new ClassNode();
        node.name = "mod/List";
        node.superName = LIST;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESPECIAL, LIST, "<init>", "(Lnet/minecraft/client/Minecraft;IIIII)V", false);
        init.instructions.add(call);
        node.methods.add(init);

        assertEquals(2, SuperStandIn1165Pass.applyAllVersions(node));
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyOptionsList1192", node.superName);
        assertEquals(node.superName, call.owner);
    }
}
