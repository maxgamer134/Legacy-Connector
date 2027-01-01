package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.16.5 mod's own interface below ITileEntityProvider (EntityBlock once translated) that supplies {@code newBlockEntity(IBlockReader)} as a default
 * its blocks inherit: the interface gets the 1.21.1 {@code newBlockEntity(BlockPos, BlockState)} as a default, so its blocks are not EntityBlocks with an
 * abstract factory (an AbstractMethodError when one was placed).
 */
class BlockEntityProviderInterface1165Test {
    private static final String ENTITY_BLOCK = "net/minecraft/world/level/block/EntityBlock";
    private static final String NEW = BlockEntity1165Pass.NEW_DESC;
    private static final String OLD = BlockEntity1165Pass.OLD_NEW_DESC;

    private static ClassNode cls(String name, String sup, int access, String... interfaces) {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC | access;
        c.name = name;
        c.superName = sup;
        c.interfaces = new ArrayList<>(List.of(interfaces));
        return c;
    }

    private static MethodNode find(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static List<MethodInsnNode> calls(MethodNode m) {
        List<MethodInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) out.add(call);
        return out;
    }

    @Test
    void aProviderInterfaceWithTheOldDefaultGetsTheNewOne() {
        ClassNode provider = cls("test/BlockEntityProvider", "java/lang/Object", Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, ENTITY_BLOCK);
        MethodNode old = new MethodNode(Opcodes.ACC_PUBLIC, "newBlockEntity", OLD, null, null);
        old.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        old.instructions.add(new InsnNode(Opcodes.ARETURN));
        provider.methods.add(old);
        ClassNode block = cls("test/ArmourerLikeBlock", "net/minecraft/world/level/block/Block", 0, "test/BlockEntityProvider");
        ClassNode unrelated = cls("test/OtherApi", "java/lang/Object", Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT);
        MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "newBlockEntity", OLD, null, null);
        unrelated.methods.add(own);

        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(provider).add(block).add(unrelated);
        assertEquals(1, BlockEntity1165Pass.apply(provider, h));
        assertEquals(0, BlockEntity1165Pass.apply(block, h), "the block inherits the interface's default");
        assertEquals(0, BlockEntity1165Pass.apply(unrelated, h), "an interface that is no EntityBlock is left alone");

        MethodNode bridge = find(provider, "newBlockEntity", NEW);
        assertNotNull(bridge);
        assertEquals(0, bridge.access & Opcodes.ACC_ABSTRACT, "a default method");
        List<MethodInsnNode> c = calls(bridge);
        assertEquals("next", c.get(0).name);
        assertEquals("world", c.get(1).name, "the old method is told the level");
        assertEquals(Opcodes.INVOKEINTERFACE, c.get(2).getOpcode());
        assertEquals("test/BlockEntityProvider", c.get(2).owner);
        assertEquals(OLD, c.get(2).desc);
        assertTrue(c.get(2).itf);
        assertEquals("done", c.get(3).name);
        assertNull(find(block, "newBlockEntity", NEW));
        assertNull(find(unrelated, "newBlockEntity", NEW));
    }
}
