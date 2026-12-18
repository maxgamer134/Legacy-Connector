package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The constant custom stat ids a mod makes (its own invoker onto makeCustomStat, Forge's registerCustom), listed for the runtime. */
class CustomStats1201Test {
    private static final String FORMATTER = "Lnet/minecraft/stats/StatFormatter;";

    private static ClassNode statsInit() {
        ClassNode c = new ClassNode();
        c.name = "m/ModStats";
        MethodNode init = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_PUBLIC, "init", "()V", null, null);
        // AccessorStats.m_makeCustomStat("m:corporea_items", StatFormatter.DEFAULT)
        init.instructions.add(new LdcInsnNode("m:corporea_items"));
        init.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/stats/StatFormatter", "DEFAULT", FORMATTER));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "m/mixin/AccessorStats", "m_makeCustomStat",
                "(Ljava/lang/String;" + FORMATTER + ")Lnet/minecraft/resources/ResourceLocation;", true));
        init.instructions.add(new InsnNode(Opcodes.POP));
        // Stats.registerCustom("plain", StatFormatter) via a local: a name without a namespace is minecraft's
        init.instructions.add(new LdcInsnNode("plain"));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApiTail1201", "makeCustomStat",
                "(Ljava/lang/String;" + FORMATTER + ")Lnet/minecraft/resources/ResourceLocation;", false));
        init.instructions.add(new InsnNode(Opcodes.POP));
        // a name built at run time: not listed
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/stats/Stats", "makeCustomStat",
                "(Ljava/lang/String;" + FORMATTER + ")Lnet/minecraft/resources/ResourceLocation;", false));
        init.instructions.add(new InsnNode(Opcodes.POP));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(init);
        return c;
    }

    @Test
    void constantIdsAreListed() {
        byte[] out = CustomStats1201.scan(List.of(statsInit()));
        assertEquals("m:corporea_items\nminecraft:plain\n", new String(out, StandardCharsets.UTF_8));
    }

    @Test
    void aJarWithoutStatsListsNothing() {
        ClassNode c = new ClassNode();
        c.name = "m/Empty";
        assertNull(CustomStats1201.scan(List.of(c)));
    }
}
