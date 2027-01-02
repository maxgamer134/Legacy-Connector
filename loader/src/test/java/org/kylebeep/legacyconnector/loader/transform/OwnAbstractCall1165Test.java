package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's abstract block that declares Forge's createTileEntity calls its subclasses' one, not the row's default (which asked the block again). */
class OwnAbstractCall1165Test {
    private static final String DESC = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;)Lnet/minecraft/world/level/block/entity/BlockEntity;";

    @Test
    void theModsOwnAbstractMethodStaysVirtual() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC | ACC_ABSTRACT;
        node.name = "test/MachineBlock";
        node.superName = "net/minecraft/world/level/block/Block";
        node.methods.add(new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "createTileEntity", DESC, null, null));
        MethodNode m = new MethodNode(ACC_PUBLIC, "make", DESC, null, null);
        for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, node.name, "createTileEntity", DESC, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxLocals = 3;
        m.maxStack = 3;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));

        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.getOpcode() + " " + c.owner + " " + c.name);
        assertEquals(List.of(INVOKEVIRTUAL + " test/MachineBlock createTileEntity"), calls);
    }
}
