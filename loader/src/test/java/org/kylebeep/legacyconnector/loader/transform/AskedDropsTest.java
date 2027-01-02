package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What a mod's machine asks a block about its drops goes through the layer; a block's own {@code super} call does not. */
class AskedDropsTest {
    private static final String NEW = "legacyconnector/v1_12_2/net/minecraft/";
    private static final String PLACE = "L" + NEW + "world/IBlockAccess;L" + NEW + "util/math/BlockPos;L" + NEW + "block/state/IBlockState;I)";
    private static final String DROPS = "(" + PLACE + "Ljava/util/List;";

    private static Hierarchy hierarchy() {
        var out = new Hierarchy(new ShimIndex(Map.of(
                NEW + "block/Block", new ClassInfo(NEW + "block/Block", "java/lang/Object", List.of(), Opcodes.ACC_PUBLIC))), AskedDropsTest.class.getClassLoader());
        out.addLocal(new ClassInfo("mod/Ore", NEW + "block/Block", List.of(), Opcodes.ACC_PUBLIC));
        return out;
    }

    private static MethodInsnNode after(int opcode, String owner, String name, String desc, int count) {
        ClassNode node = new ClassNode();
        node.name = "mod/Miner";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "mine", "()V", null, null);
        m.visitMethodInsn(opcode, owner, name, desc, false);
        node.methods.add(m);
        assertEquals(count, AskedDrops.apply(node, hierarchy()), owner + "." + name);
        return (MethodInsnNode) m.instructions.getFirst();
    }

    @Test
    void aMachinesQuestionGoesThroughTheLayer() {
        assertEquals(Opcodes.INVOKESTATIC, after(Opcodes.INVOKEVIRTUAL, "mod/Ore", "getDrops", DROPS, 1).getOpcode());
        for (String desc : List.of(DROPS, "(L" + NEW + "util/NonNullList;" + PLACE + "V")) {
            var call = after(Opcodes.INVOKEVIRTUAL, NEW + "block/Block", "getDrops", desc, 1);
            assertEquals("org/kylebeep/legacyconnector/v1_12_2/bridge/TwinOres1122.drops(L" + NEW + "block/Block;" + desc.substring(1), call.owner + "." + call.name + call.desc);
        }
    }

    @Test
    void everythingElseStays() {
        after(Opcodes.INVOKESPECIAL, NEW + "block/Block", "getDrops", DROPS, 0);
        after(Opcodes.INVOKEVIRTUAL, "mod/Machine", "getDrops", DROPS, 0);
        after(Opcodes.INVOKEVIRTUAL, NEW + "block/Block", "getDrops", "()Ljava/util/List;", 0);
        after(Opcodes.INVOKEVIRTUAL, NEW + "block/Block", "getOtherDrops", DROPS, 0);
    }
}
