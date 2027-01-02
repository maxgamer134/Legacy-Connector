package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

class VertexConsumerBridge1201Test {
    private static final String VC = "com/mojang/blaze3d/vertex/VertexConsumer";

    private static MethodNode stub(String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        if (desc.endsWith(")V")) m.instructions.add(new InsnNode(Opcodes.RETURN));
        else {
            m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
        }
        m.maxStack = 1;
        m.maxLocals = 20;
        return m;
    }

    @Test
    void oneCallFormIsBridgedToTheLegacyWholeVertexOverride() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V21;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "x/Capture";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(java.util.List.of(VC));
        n.methods.add(stub("vertex", "(DDD)L" + VC + ";"));
        n.methods.add(stub("vertex", "(FFFFFFFFFIIFFF)V"));
        VertexConsumerBridge1201.apply(n);
        MethodNode bridge = n.methods.stream().filter(m -> m.name.equals("addVertex") && m.desc.equals("(FFFIFFIIFFF)V")).findFirst().orElse(null);
        assertTrue(bridge != null, "addVertex one-call form bridged");
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(cw);
        assertEquals(cw.toByteArray().length > 0, true);
    }

    @Test
    void noBridgeWithoutTheLegacyOverride() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V21;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "x/Plain";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(java.util.List.of(VC));
        n.methods.add(stub("vertex", "(DDD)L" + VC + ";"));
        VertexConsumerBridge1201.apply(n);
        assertTrue(n.methods.stream().noneMatch(m -> m.name.equals("addVertex") && m.desc.equals("(FFFIFFIIFFF)V")));
    }

    /** The table's setNormal -> normal bridge ran first: the vertex is still ended after the normal, once (1.21.1 callers end no vertex). */
    @Test
    void aTableSetNormalBridgeAlsoEndsTheVertex() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V21;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "x/Unpacker";
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(java.util.List.of(VC));
        n.methods.add(stub("vertex", "(DDD)L" + VC + ";"));
        n.methods.add(stub("normal", "(FFF)L" + VC + ";"));
        n.methods.add(stub("endVertex", "()V"));
        MethodNode table = new MethodNode(Opcodes.ACC_PUBLIC, "setNormal", "(FFF)L" + VC + ";", null, null);
        table.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        for (int slot = 1; slot <= 3; slot++) table.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.FLOAD, slot));
        table.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, "x/Unpacker", "normal", "(FFF)L" + VC + ";", false));
        table.instructions.add(new InsnNode(Opcodes.ARETURN));
        n.methods.add(table);
        VertexConsumerBridge1201.apply(n);
        VertexConsumerBridge1201.apply(n);
        long ends = 0;
        for (var insn : table.instructions) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("endVertex")) ends++;
        }
        assertEquals(1, ends);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(cw);
    }

    /** 1.21.1's putBulkData (with alpha) calls the class's override of 1.20.1's, in a subclass of the mod's consumer too; each argument from its own slot. */
    @Test
    void theGamesPutBulkDataCallsTheLegacyOverride() {
        String quad = "(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;";
        ClassNode n = new ClassNode();
        n.version = Opcodes.V21;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "x/Separating";
        n.superName = "x/Base";
        n.interfaces = new ArrayList<>();
        n.methods.add(stub("putBulkData", quad + "[FFFF[IIZ)V"));
        n.methods.add(stub("putBulkData", quad + "FFFII)V"));
        assertEquals(2, VertexConsumerBridge1201.apply(n));
        assertEquals(0, VertexConsumerBridge1201.apply(n));
        assertEquals("25:0 25:1 25:2 25:3 23:4 23:5 23:6 25:8 21:9 21:10", loads(n, quad + "[FFFFF[IIZ)V"));
        assertEquals("25:0 25:1 25:2 23:3 23:4 23:5 21:7 21:8", loads(n, quad + "FFFFII)V"));
    }

    private static String loads(ClassNode n, String desc) {
        MethodNode bridge = n.methods.stream().filter(m -> m.name.equals("putBulkData") && m.desc.equals(desc)).findFirst().orElseThrow();
        java.util.StringJoiner out = new java.util.StringJoiner(" ");
        for (var insn : bridge.instructions) if (insn instanceof org.objectweb.asm.tree.VarInsnNode v) out.add(v.getOpcode() + ":" + v.var);
        return out.toString();
    }
}
