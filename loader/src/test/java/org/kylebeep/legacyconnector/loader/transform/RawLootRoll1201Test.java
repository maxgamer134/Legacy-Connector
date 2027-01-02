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
 * A loot modifier of a mod that adds another table's loot through {@code getRandomItems(context, consumer)}: 1.21.1's runs the global loot modifiers, the
 * old one of up to 1.19.4 did not, so the modifier met itself again until the stack ran out.
 */
class RawLootRoll1201Test implements Opcodes {
    private static final String TABLE = "net/minecraft/world/level/storage/loot/LootTable";
    private static final String DESC = "(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V";

    @Test
    void theOldRollWithoutModifiersStaysOne() {
        for (String source : List.of("1.16.5", "1.18.2", "1.19.2", "1.19.4", "1.20.1")) {
            ClassNode node = new ClassNode();
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "test/AddTable";
            node.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "roll", "(L" + TABLE + ";" + DESC.substring(1), null, null);
            for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, TABLE, "getRandomItems", DESC, false));
            m.instructions.add(new InsnNode(RETURN));
            m.maxLocals = 3;
            m.maxStack = 3;
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);

            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));

            List<String> calls = new ArrayList<>();
            for (var in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.getOpcode() + " " + c.name);
            assertEquals(List.of(source.equals("1.20.1") ? INVOKEVIRTUAL + " getRandomItems" : INVOKESTATIC + " randomItems"), calls, source);
        }
    }
}
