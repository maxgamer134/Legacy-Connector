package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code EntityType.create(Level)} takes a missing level up to 1.19.2; from 1.20.1 on it asks the level's features, as today. */
class EntityCreate1192RowsTest {
    private static final String TYPE = "net/minecraft/world/entity/EntityType";
    private static final String DESC = "(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;";

    private static MethodInsnNode migrated(String version, int opcode) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "test/Spawner";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "make", "(L" + TYPE + ";Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new MethodInsnNode(opcode, TYPE, "create", DESC, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(version));
        for (var i : m.instructions) if (i instanceof MethodInsnNode call) return call;
        throw new AssertionError("no call left");
    }

    @Test
    void theOldVersionsAskOnlyTheTypesFactory() {
        for (String version : new String[] {"1.15.2", "1.16.5", "1.18.2", "1.19.2"}) {
            MethodInsnNode call = migrated(version, Opcodes.INVOKEVIRTUAL);
            assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/Entities1192.create", call.owner + "." + call.name, version);
            assertEquals(Opcodes.INVOKESTATIC, call.getOpcode(), version);
        }
        assertEquals(TYPE, migrated("1.20.1", Opcodes.INVOKEVIRTUAL).owner);
    }

    /** {@code super.create(level)} in a mod's own type: through the helper it would ask that type again, without end. */
    @Test
    void aSuperCallStays() {
        MethodInsnNode call = migrated("1.16.5", Opcodes.INVOKESPECIAL);
        assertEquals(TYPE, call.owner);
        assertEquals(Opcodes.INVOKESPECIAL, call.getOpcode());
    }
}
