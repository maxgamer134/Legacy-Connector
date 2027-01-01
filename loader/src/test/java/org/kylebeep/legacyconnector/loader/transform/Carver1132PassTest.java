package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.13.2's carvers: an interface, an abstract class and the game's own, all over the world; 1.14 has one class over a chunk. */
class Carver1132PassTest implements Opcodes {
    private static final String CARVER = "net/minecraft/world/level/levelgen/carver/WorldCarver", PLACE = "org/kylebeep/legacyconnector/v1_13_2/world/";
    private static final String CARVE = "(Lnet/minecraft/world/level/LevelAccessor;Ljava/util/Random;IIIILjava/util/BitSet;"
            + "Lnet/minecraft/world/level/levelgen/feature/configurations/FeatureConfiguration;)Z";
    private static final String STATES = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;)Z";

    private static ClassNode carver(String superName, String... interfaces) {
        ClassNode node = new ClassNode();
        node.version = V1_8;
        node.access = ACC_PUBLIC;
        node.name = "mod/Crater";
        node.superName = superName;
        node.interfaces = new ArrayList<>(List.of(interfaces));
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, superName, "<init>", "()V", false));
        init.instructions.add(new InsnNode(RETURN));
        node.methods.add(init);
        return node;
    }

    private static MethodInsnNode migrated(ClassNode node, MethodInsnNode call) {
        MethodNode m = new MethodNode(ACC_PUBLIC, "call", "()V", null, null);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.13.2"));
        for (var in : m.instructions.toArray()) if (in instanceof MethodInsnNode found) return found;
        throw new AssertionError("no call left");
    }

    @Test
    void aClassOnTheInterfaceExtendsTheLayers() {
        ClassNode node = carver("java/lang/Object", CARVER);
        StageInterfaces.apply(node, "1.13.2");
        assertEquals(PLACE + "Carver1132", node.superName);
        assertFalse(node.interfaces.contains(CARVER));
        assertEquals(PLACE + "Carver1132", ((MethodInsnNode) node.methods.get(0).instructions.get(1)).owner);
    }

    @Test
    void aClassOnTheAbstractCarverExtendsTheLayers() {
        ClassNode node = carver(CARVER);
        assertEquals(2, Carver1132Pass.apply(node));
        assertEquals(PLACE + "WorldCarver1132", node.superName);
        assertEquals(PLACE + "WorldCarver1132", ((MethodInsnNode) node.methods.get(0).instructions.get(1)).owner);
        assertEquals(0, Carver1132Pass.apply(node));
    }

    @Test
    void aCallOnAnyCarverGoesToTheHelper() {
        MethodInsnNode call = migrated(carver("java/lang/Object"), new MethodInsnNode(INVOKEVIRTUAL, CARVER, "func_202522_a", CARVE, false));
        assertEquals(INVOKESTATIC, call.getOpcode());
        assertEquals(PLACE + "Carvers1132", call.owner);
    }

    @Test
    void superCallsStay() {
        String cave = PLACE + "CaveWorldCarver1132";
        MethodInsnNode carve = migrated(carver(cave), new MethodInsnNode(INVOKESPECIAL, cave, "func_202522_a", CARVE, false));
        assertEquals(List.of(INVOKESPECIAL, cave), List.of(carve.getOpcode(), carve.owner));
        MethodInsnNode replace = migrated(carver(cave), new MethodInsnNode(INVOKESPECIAL, cave, "canReplaceBlock", STATES, false));
        assertEquals(List.of(INVOKESPECIAL, cave), List.of(replace.getOpcode(), replace.owner));
        MethodInsnNode own = migrated(carver(cave), new MethodInsnNode(INVOKEVIRTUAL, "mod/Crater", "canReplaceBlock", STATES, false));
        assertEquals(INVOKEVIRTUAL, own.getOpcode());
    }
}
