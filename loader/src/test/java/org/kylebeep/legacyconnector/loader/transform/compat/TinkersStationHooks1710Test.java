package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

class TinkersStationHooks1710Test implements Opcodes {
    private static final String STACK = "Llegacyconnector/v1_7_10/net/minecraft/item/ItemStack;";

    private static ClassNode node(String owner, String method, String desc) {
        ClassNode node = new ClassNode();
        node.version = V1_6;
        node.name = owner;
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, method, desc, null, null);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 2);
        node.methods.add(m);
        return node;
    }

    @ParameterizedTest
    @CsvSource({"tconstruct/tools/logic/ToolStationLogic,buildTool,build,3", "tconstruct/tools/logic/ToolForgeLogic,buildTool,build,4",
            "tconstruct/tools/inventory/SlotTool,onCrafting,taken,0", "tconstruct/tools/inventory/SlotToolForge,onCrafting,taken,0",
            "tconstruct/tools/inventory/ToolStationContainer,craftTool,taken,0", "tconstruct/tools/inventory/ToolForgeContainer,craftTool,taken,0"})
    void theStationAsksFirst(String owner, String method, String hook, int forgeConstant) throws Exception {
        ClassNode node = node(owner, method, method.equals("buildTool") ? "(Ljava/lang/String;)V" : "(" + STACK + ")V");
        assertEquals(1, TinkersStationHooks1710.apply(node, LegacyVersion.V1_7_10));
        MethodNode m = node.methods.get(0);
        MethodInsnNode call = null;
        for (AbstractInsnNode insn : m.instructions) if (insn instanceof MethodInsnNode c) call = c;
        assertEquals(hook, call.name);
        if (forgeConstant != 0) assertEquals(forgeConstant, call.getPrevious().getOpcode()); // ICONST_0 station, ICONST_1 forge
        assertEquals(IFEQ, call.getNext().getOpcode());
        assertInstanceOf(FrameNode.class, call.getNext().getNext().getNext().getNext());
        new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
    }

    @Test
    void thePanelAsksFirst() throws Exception {
        ClassNode node = node("tconstruct/tools/gui/ToolStationGuiHelper", "drawToolStats", "(" + STACK + "II)V");
        MethodNode m = node.methods.get(0);
        m.access |= ACC_STATIC;
        m.maxLocals = 3;
        assertEquals(1, TinkersStationHooks1710.apply(node, LegacyVersion.V1_7_10));
        MethodInsnNode call = null;
        for (AbstractInsnNode insn : m.instructions) if (insn instanceof MethodInsnNode c) call = c;
        assertEquals("org/kylebeep/legacyconnector/compat/tinkers/ToolPanel1122", call.owner);
        assertEquals("draw", call.name);
        assertEquals(IFEQ, call.getNext().getOpcode());
        new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
    }

    @Test
    void otherClassesAndVersionsStay() {
        assertEquals(0, TinkersStationHooks1710.apply(node("tconstruct/tools/logic/ToolStationLogic", "buildTool", "(Ljava/lang/String;)V"), LegacyVersion.V1_12_2));
        assertEquals(0, TinkersStationHooks1710.apply(node("tconstruct/tools/logic/Other", "buildTool", "(Ljava/lang/String;)V"), LegacyVersion.V1_7_10));
    }
}
