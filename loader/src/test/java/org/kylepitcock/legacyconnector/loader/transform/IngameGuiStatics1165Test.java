package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 36's ForgeIngameGui had STATIC {@code left_height}/{@code right_height} and {@code render*} flags; Forge 40 made the heights instance fields
 * and the 1.18.2 rows rename both kinds onto ForgeIngameGui1182's instance fields. A 1.16 static read or write must reach the IngameGui1165 helpers
 * (AppleSkin 1.16 failed with "Expected static field ForgeIngameGui1182.rightHeight"), and 1.18.2's instance access must stay a field access.
 */
class IngameGuiStatics1165Test {
    private static final String GUI = "org/kylepitcock/legacyconnector/v1_18_2/client/gui/ForgeIngameGui1182";
    private static final String HELPER = "org/kylepitcock/legacyconnector/v1_16_5/client/gui/IngameGui1165";
    private static final List<String> FLAGS = List.of("renderVignette", "renderHelmet", "renderPortal", "renderSpectatorTooltip", "renderHotbar",
            "renderCrosshairs", "renderBossHealth", "renderHealth", "renderArmor", "renderFood", "renderHealthMount", "renderAir", "renderExperiance",
            "renderJumpBar", "renderObjective");

    private static ClassNode modClass(MethodNode m) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/HudOverlay";
        node.superName = "java/lang/Object";
        node.methods.add(m);
        return node;
    }

    private static void migrate(ClassNode node, Mc1201Tables tables) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, tables);
    }

    private static AbstractInsnNode first(MethodNode m, int... opcodes) {
        for (AbstractInsnNode in : m.instructions.toArray()) for (int op : opcodes) if (in.getOpcode() == op) return in;
        return null;
    }

    /** {@code right_height += 10; left_height = right_height;} as a 1.16 overlay writes it (static access). */
    private static MethodNode staticAccess() {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "draw", "()V", null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, GUI, "rightHeight", "I"));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTSTATIC, GUI, "leftHeight", "I"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 1;
        return m;
    }

    @Test
    void staticHeightsOfA116JarReachTheHelpers() {
        for (Mc1201Tables tables : List.of(Mc1201Tables.load(ForwardStage.A1_1165), Mc1201Tables.forSource("1.16.5"))) {
            MethodNode m = staticAccess();
            migrate(modClass(m), tables);
            assertEquals(null, first(m, Opcodes.GETSTATIC, Opcodes.PUTSTATIC), "no static access of ForgeIngameGui1182 is left");
            List<MethodInsnNode> calls = java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                    .map(i -> (MethodInsnNode) i).toList();
            assertEquals(2, calls.size());
            assertEquals(HELPER + ".rightHeight()I", calls.get(0).owner + "." + calls.get(0).name + calls.get(0).desc);
            assertEquals(HELPER + ".setLeftHeight(I)V", calls.get(1).owner + "." + calls.get(1).name + calls.get(1).desc);
            assertTrue(calls.stream().allMatch(c -> c.getOpcode() == Opcodes.INVOKESTATIC));
        }
    }

    @Test
    void instanceHeightsOfA1182JarStayFields() {
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "draw", "(L" + GUI + ";)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, GUI, "rightHeight", "I"));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, GUI, "leftHeight", "I"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        // both the 1.18.2 chain and (for a class that reads the instance the overlay gets) the 1.16.5 chain leave instance access alone
        for (Mc1201Tables tables : List.of(Mc1201Tables.forSource("1.18.2"), Mc1201Tables.forSource("1.16.5"))) {
            migrate(modClass(m), tables);
            FieldInsnNode get = (FieldInsnNode) first(m, Opcodes.GETFIELD);
            FieldInsnNode put = (FieldInsnNode) first(m, Opcodes.PUTFIELD);
            assertNotNull(get);
            assertNotNull(put);
            assertEquals(GUI + ".rightHeight", get.owner + "." + get.name);
            assertEquals(GUI + ".leftHeight", put.owner + "." + put.name);
        }
    }

    @Test
    void everyForge36RenderFlagIsReadAndWrittenThroughTheHelper() {
        Mc1201Tables tables = Mc1201Tables.forSource("1.16.5");
        for (String flag : FLAGS) {
            MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "toggle", "()V", null, null);
            m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, GUI, flag, "Z"));
            m.instructions.add(new FieldInsnNode(Opcodes.PUTSTATIC, GUI, flag, "Z"));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 1;
            migrate(modClass(m), tables);
            assertEquals(null, first(m, Opcodes.GETSTATIC, Opcodes.PUTSTATIC), flag + ": static access left");
            List<String> calls = java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                    .map(i -> ((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name + ((MethodInsnNode) i).desc).toList();
            String setter = "set" + Character.toUpperCase(flag.charAt(0)) + flag.substring(1);
            assertEquals(List.of(HELPER + "." + flag + "()Z", HELPER + "." + setter + "(Z)V"), calls, flag);
        }
    }
}
