package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.13.2 fluid's canOtherFlowInto answers 1.21.1's canBeReplacedWith, which the game asks while the fluid spreads (abstract: it threw without it). */
class FluidReplaced1132Test {
    private static final String FLOWING = "net/minecraft/world/level/material/FlowingFluid";

    @Test
    void theOldQuestionAnswersTheNewOne() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Own";
        node.superName = FLOWING;
        MethodNode old = new MethodNode(Opcodes.ACC_PUBLIC, "func_211757_a",
                "(Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/Direction;)Z", null, null);
        old.instructions.add(new InsnNode(Opcodes.ICONST_0));
        old.instructions.add(new InsnNode(Opcodes.IRETURN));
        old.maxStack = 1;
        old.maxLocals = 4;
        node.methods.add(old);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.13.2"));
        assertEquals(1, node.methods.stream().filter(m -> m.name.equals("canBeReplacedWith")).count());
    }
}
