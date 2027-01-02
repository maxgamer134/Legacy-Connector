package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.18.2 entity that carries an inventory answered a {@code Container}; since 1.19 the game asks for a {@code SimpleContainer}. */
class InventoryCarrier1182RowsTest implements Opcodes {
    @Test
    void theCarrierAnswersTheNewReturnType() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "some/mod/Prisoner";
        n.superName = "java/lang/Object";
        n.interfaces.add("net/minecraft/world/entity/npc/InventoryCarrier");
        MethodNode m = new MethodNode(ACC_PUBLIC, "getInventory", "()Lnet/minecraft/world/Container;", null, null);
        m.maxLocals = 2;
        m.maxStack = 2;
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.loadChain(ForwardStage.chainFrom("1.18.2")));
        assertTrue(n.methods.stream().anyMatch(b -> b.name.equals("getInventory") && b.desc.equals("()Lnet/minecraft/world/SimpleContainer;")));
    }
}
