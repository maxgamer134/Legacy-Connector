package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code block.use(...)} on another block asks that block; {@code super.use(...)} asks the parent class. */
class BlockUseCalls1201Test implements Opcodes {
    private static final String BLOCK = "net/minecraft/world/level/block/Block";
    private static final String DESC = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)"
            + "Lnet/minecraft/world/InteractionResult;";

    private static String helper(int opcode) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Part";
        n.superName = BLOCK;
        MethodNode m = new MethodNode(ACC_PUBLIC, "use", DESC, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= Type.getArgumentTypes(DESC).length; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(opcode, BLOCK, "use", DESC, false));
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && (c.name.equals("use") || c.name.equals("blockUse") || c.name.equals("superUse"))) return c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name;
        }
        return "none";
    }

    @Test
    void theTwoCallsAreToldApart() {
        assertEquals("BridgeHelpers.blockUse", helper(INVOKEVIRTUAL));
        assertEquals("BridgeHelpers.superUse", helper(INVOKESPECIAL));
    }
}
