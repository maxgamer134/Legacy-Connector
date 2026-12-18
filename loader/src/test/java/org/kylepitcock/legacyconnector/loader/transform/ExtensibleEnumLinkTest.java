package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.kylepitcock.legacyconnector.loader.synth.SynthDemand;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code EnumHelper.addEnum} for a tier the shim keeps as a class with values()/ordinal()/name() becomes {@code LegacyEnums.addClassConstant}, which
 * does not pass the result through a cast to Enum; also when the client-only guard stands between the call and the mod's cast.
 */
class ExtensibleEnumLinkTest implements Opcodes {
    private static final String HELPER = "legacyconnector/v1_12_2/net/minecraftforge/common/util/EnumHelper";
    private static final String TIER = "legacyconnector/v1_12_2/net/minecraft/client/audio/MusicTicker$MusicType";
    private static final String GUARD = "org/kylepitcock/legacyconnector/compat/jdk/SideGuard";
    private static final String ADD = "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Enum;";

    private static List<String> calls(boolean guarded) {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo tier = new ClassInfo(TIER, "java/lang/Object", List.of(), ACC_PUBLIC);
        tier.methods.put("values()[L" + TIER + ";", ACC_PUBLIC | ACC_STATIC);
        tier.methods.put("ordinal()I", ACC_PUBLIC);
        tier.methods.put("name()Ljava/lang/String;", ACC_PUBLIC);
        ClassInfo helper = new ClassInfo(HELPER, "java/lang/Object", List.of(), ACC_PUBLIC);
        helper.methods.put("addEnum" + ADD, ACC_PUBLIC | ACC_STATIC);
        for (ClassInfo c : List.of(new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), tier, helper)) shim.put(c.name, c);
        Hierarchy h = new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_12_2);

        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "mod/Sample";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "add", "()L" + TIER + ";", null, null);
        n.methods.add(m);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKESTATIC, HELPER, "addEnum", ADD, false);
        if (guarded) m.visitMethodInsn(INVOKESTATIC, GUARD, "clientOnly", "()V", false);
        m.visitTypeInsn(CHECKCAST, TIER);
        m.visitInsn(ARETURN);
        h.addLocal(ClassInfo.of(n));
        ShimLinker.apply(n, h, new LinkReport(), new SynthDemand());

        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode c && !c.owner.equals(GUARD)) calls.add(c.owner + "." + c.name + c.desc);
        }
        return calls;
    }

    private static final List<String> EXPECTED = List.of("org/kylepitcock/legacyconnector/core/LegacyEnums.addClassConstant"
            + "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;");

    @Test
    void classTierCallBecomesAddClassConstant() {
        assertEquals(EXPECTED, calls(false));
    }

    @Test
    void clientGuardBeforeTheCastIsSteppedOver() {
        assertEquals(EXPECTED, calls(true));
    }
}
