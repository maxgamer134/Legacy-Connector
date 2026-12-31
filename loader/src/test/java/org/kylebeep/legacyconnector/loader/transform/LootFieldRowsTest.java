package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.20.1 mod that reads the conditions of a loot function, or a predicate's ANY, reads them through the layer. */
class LootFieldRowsTest implements Opcodes {
    private static final String FUNCTIONS = "net/minecraft/world/level/storage/loot/functions/";
    private static final String CRITERIA = "net/minecraft/advancements/critereon/";

    private static MethodInsnNode read(int opcode, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Tooltips";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "(L" + owner + ";)Ljava/lang/Object;", null, null);
        if (opcode == GETFIELD) m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(opcode, owner, name, desc);
        m.visitInsn(ARETURN);
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.loadChain(ForwardStage.chainFrom("1.20.1")));
        AbstractInsnNode last = m.instructions.getLast().getPrevious();
        return assertInstanceOf(MethodInsnNode.class, last, name);
    }

    @Test
    void theConditionsOfAFunction() {
        var call = read(GETFIELD, FUNCTIONS + "LootItemConditionalFunction", "predicates", "[Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition;");
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/LootFields1201.conditions", call.owner + "." + call.name);
    }

    @Test
    void theConstantForAny() {
        for (String type : new String[] {"EntityTypePredicate", "EntitySubPredicate"}) {
            var call = read(GETSTATIC, CRITERIA + type, "ANY", "L" + CRITERIA + type + ";");
            assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/LootFields1201", call.owner, type);
        }
    }
}
