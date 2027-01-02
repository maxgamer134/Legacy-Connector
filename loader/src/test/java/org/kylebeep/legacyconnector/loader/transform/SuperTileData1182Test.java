package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code super.getTileData()} stays a super call: the helper of the plain call asks the block entity, which is the override making the call. */
class SuperTileData1182Test {
    private static final String BE = "net/minecraft/world/level/block/entity/BlockEntity";
    private static final String DESC = "()Lnet/minecraft/nbt/CompoundTag;";

    @Test
    void theSuperCallRunsTheGamesMethod() {
        for (String source : List.of("1.16.5", "1.18.2")) {
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "test/Synced";
            node.superName = BE;
            MethodNode m = new MethodNode(ACC_PUBLIC, "own", DESC, null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, BE, "getTileData", DESC, false));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxLocals = 1;
            m.maxStack = 1;
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);

            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));

            List<String> calls = new ArrayList<>();
            for (var in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.getOpcode() + " " + c.owner + " " + c.name);
            assertTrue(calls.contains(INVOKESPECIAL + " " + BE + " getPersistentData"), source + " " + calls);
        }
    }
}
