package org.kylebeep.legacyconnector.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.fabric.v1_20_1.GuardedTransforms;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A Fabric-ASM transformation that misses its instruction after editing part of the class leaves the class as it was. */
class GuardedTransformsTest {
    @Test
    void aTransformationThatThrowsIsUndone() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = "test/Target";
        node.superName = "java/lang/Object";
        MethodNode attack = new MethodNode(Opcodes.ACC_PUBLIC, "attack", "()V", null, null);
        attack.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(attack);
        var instructions = attack.instructions;   // what Mixin holds on to
        var returns = instructions.getFirst();

        GuardedTransforms.guard(n -> {
            n.methods.get(0).instructions.insert(new InsnNode(Opcodes.NOP));
            n.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "added", "()V", null, null));
            n.methods.get(0).instructions.indexOf(null);
        }).accept(node);

        assertEquals(1, node.methods.size());
        assertSame(attack, node.methods.get(0));
        assertSame(instructions, attack.instructions);
        assertEquals(1, attack.instructions.size());
        assertSame(returns, attack.instructions.getFirst());
    }

    @Test
    void anInstructionChangedInPlaceIsUndoneInTheSameList() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = "test/Target";
        node.superName = "java/lang/Object";
        MethodNode attack = new MethodNode(Opcodes.ACC_PUBLIC, "attack", "()V", null, null);
        attack.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        attack.instructions.add(new InsnNode(Opcodes.POP));
        attack.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(attack);
        var instructions = attack.instructions;

        GuardedTransforms.guard(n -> {
            ((VarInsnNode) n.methods.get(0).instructions.getFirst()).var = 7;
            n.methods.get(0).instructions.indexOf(null);
        }).accept(node);

        assertSame(instructions, attack.instructions);
        assertEquals(3, instructions.size());
        assertEquals(0, ((VarInsnNode) instructions.getFirst()).var);
    }

    @Test
    void aTransformationThatFitsStays() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = "test/Target";
        node.superName = "java/lang/Object";
        GuardedTransforms.guard(n -> n.interfaces.add("test/Marker")).accept(node);
        assertEquals("test/Marker", node.interfaces.get(0));
    }
}
