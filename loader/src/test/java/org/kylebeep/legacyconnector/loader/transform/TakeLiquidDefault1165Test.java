package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A 1.16.5 mod's {@code takeLiquid} that ends in {@code IWaterLoggable.super.takeLiquid}: the super call must become the old default itself. Asking the
 * block again came back to the override through its {@code pickupBlock} bridge (StackOverflowError on a bucket).
 */
class TakeLiquidDefault1165Test implements Opcodes {
    private static final String LOGGED = "net/minecraft/world/level/block/SimpleWaterloggedBlock";
    private static final String DESC = "(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)"
            + "Lnet/minecraft/world/level/material/Fluid;";

    @Test
    void theInterfaceSuperCallDoesNotAskTheBlockAgain() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "test/LoggedBlock";
        node.superName = "net/minecraft/world/level/block/Block";
        node.interfaces.add(LOGGED);
        MethodNode m = new MethodNode(ACC_PUBLIC, "takeLiquid", DESC, null, null);
        for (int i = 0; i < 4; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, LOGGED, "takeLiquid", DESC, true));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxLocals = 4;
        m.maxStack = 4;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));

        List<String> calls = new ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.name.startsWith("takeLiquid")) calls.add(c.getOpcode() + " " + c.name);
        assertEquals(List.of(INVOKESTATIC + " takeLiquidDefault"), calls);
    }
}
