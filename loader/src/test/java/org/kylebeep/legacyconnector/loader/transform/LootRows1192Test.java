package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code LootTable.getRandomItems(context, consumer)}: without the global loot modifiers up to Forge 43 (1.19.2), with them in Forge 47 (1.20.1) as in
 * NeoForge 1.21.1, so only the older mods' calls go to the helper.
 */
class LootRows1192Test implements Opcodes {
    private static final String TABLE = "net/minecraft/world/level/storage/loot/LootTable";

    private static String rewritten(String source) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/ModLoot";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "roll", "()V", null, null);
        for (int i = 0; i < 3; i++) m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, TABLE, "getRandomItems",
                "(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V", false));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        MethodInsnNode call = (MethodInsnNode) m.instructions.getLast().getPrevious();
        return call.owner + "." + call.name;
    }

    @Test
    void theConsumerFormLeavesTheModifiersOutUpTo1192() {
        String helper = "org/kylebeep/legacyconnector/v1_19_2/migrate/Loot1192.unmodifiedItems";
        assertEquals(helper, rewritten("1.19.2"));
        assertEquals(helper, rewritten("1.18.2"));
        assertEquals(helper, rewritten("1.16.5"));
        assertEquals(TABLE + ".getRandomItems", rewritten("1.20.1"));
    }
}
