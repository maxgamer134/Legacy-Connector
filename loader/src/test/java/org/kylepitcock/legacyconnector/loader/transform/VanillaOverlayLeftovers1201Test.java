package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Enum-shaped uses of Forge's VanillaGuiOverlay that survive the class alias go back to the shim enum; ResourceLocation layer ids stay native. */
class VanillaOverlayLeftovers1201Test implements Opcodes {
    private static final String NATIVE = "net/neoforged/neoforge/client/gui/VanillaGuiLayers";
    private static final String SHIM = "legacyconnector/v1_20_1/net/minecraftforge/client/gui/overlay/VanillaGuiOverlay";

    @Test
    void enumUsesAreRepointedAndLayerIdsAreLeftAlone() {
        ClassNode node = new ClassNode();
        node.name = "example/Hud";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, "check", "()V", null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, NATIVE, "HOTBAR", "L" + NATIVE + ";"));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, NATIVE, "id", "()Lnet/minecraft/resources/ResourceLocation;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new FieldInsnNode(GETSTATIC, NATIVE, "CROSSHAIR", "Lnet/minecraft/resources/ResourceLocation;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        node.methods.add(m);

        int changed = VanillaOverlayLeftovers1201.apply(node);

        FieldInsnNode constant = (FieldInsnNode) m.instructions.getFirst();
        MethodInsnNode id = (MethodInsnNode) constant.getNext();
        FieldInsnNode layerId = (FieldInsnNode) id.getNext().getNext();
        assertEquals(2, changed);
        assertEquals(SHIM, constant.owner);
        assertEquals("L" + SHIM + ";", constant.desc);
        assertEquals(SHIM, id.owner);
        assertEquals(NATIVE, layerId.owner);
        assertEquals("Lnet/minecraft/resources/ResourceLocation;", layerId.desc);
    }

    /**
     * Zeta: a method typed as the enum produces an overlay that a lambda captures. The call site, the implementation's handle and the lambda method itself
     * follow the method's type, or the JVM rejects the call (VerifyError: shim enum not assignable to VanillaGuiLayers).
     */
    @Test
    void aLambdaCapturingAnOverlayFollowsTheShimEnum() {
        String nativeDesc = "L" + NATIVE + ";";
        String shimDesc = "L" + SHIM + ";";
        ClassNode node = new ClassNode();
        node.name = "example/Remapper";
        node.superName = "java/lang/Object";
        String implDesc = "(" + nativeDesc + "Lnet/neoforged/bus/api/Event;)V";
        MethodNode lambda = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lambda$0", implDesc, null, null);
        lambda.instructions.add(new InsnNode(RETURN));
        node.methods.add(lambda);
        MethodNode m = new MethodNode(ACC_PRIVATE, "consumer", "(" + nativeDesc + ")Ljava/util/function/Consumer;", null, null);
        org.objectweb.asm.Handle meta = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept",
                "(" + nativeDesc + ")Ljava/util/function/Consumer;", meta, org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;)V"),
                new org.objectweb.asm.Handle(H_INVOKESTATIC, node.name, "lambda$0", implDesc, false),
                org.objectweb.asm.Type.getMethodType("(Lnet/neoforged/bus/api/Event;)V"));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        m.instructions.add(indy);
        m.instructions.add(new InsnNode(ARETURN));
        node.methods.add(m);

        VanillaOverlayLeftovers1201.apply(node);

        assertEquals("(" + shimDesc + ")Ljava/util/function/Consumer;", indy.desc);
        assertEquals("(" + shimDesc + "Lnet/neoforged/bus/api/Event;)V", ((org.objectweb.asm.Handle) indy.bsmArgs[1]).getDesc());
        assertEquals("(" + shimDesc + "Lnet/neoforged/bus/api/Event;)V", lambda.desc);
        assertEquals("(Ljava/lang/Object;)V", ((org.objectweb.asm.Type) indy.bsmArgs[0]).getDescriptor(), "the erased interface type is left alone");
    }

    /** Arrays of overlays, method type constants and local variable tables move with the rest. */
    @Test
    void arraysConstantsAndLocalsFollowTheShimEnum() {
        String nativeDesc = "L" + NATIVE + ";";
        String shimDesc = "L" + SHIM + ";";
        ClassNode node = new ClassNode();
        node.name = "example/Arrays";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "cast", "(Ljava/lang/Object;)V", null, null);
        org.objectweb.asm.tree.TypeInsnNode cast = new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "[" + nativeDesc);
        org.objectweb.asm.tree.LdcInsnNode type = new org.objectweb.asm.tree.LdcInsnNode(org.objectweb.asm.Type.getMethodType("(" + nativeDesc + ")V"));
        org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode();
        m.instructions.add(start);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(cast);
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(type);
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.localVariables = new java.util.ArrayList<>(java.util.List.of(new org.objectweb.asm.tree.LocalVariableNode("o", nativeDesc, null, start, start, 0)));
        node.methods.add(m);

        VanillaOverlayLeftovers1201.apply(node);

        assertEquals("[" + shimDesc, cast.desc);
        assertEquals("(" + shimDesc + ")V", ((org.objectweb.asm.Type) type.cst).getDescriptor());
        assertEquals(shimDesc, m.localVariables.get(0).desc);
    }
}
