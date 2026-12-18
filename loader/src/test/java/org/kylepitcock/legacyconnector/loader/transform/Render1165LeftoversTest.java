package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The 1.16.5 rendering leftovers of 2026-12-17 (stage A1 rows, renderer constructor references): what a 1.16 call becomes. */
class Render1165LeftoversTest {
    private static final String GL = "org/kylepitcock/legacyconnector/v1_16_5/client/GlState1165";
    private static final String DISPATCHER = "net/minecraft/client/renderer/entity/EntityRenderDispatcher";

    private static ClassNode modClass(String name) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = "java/lang/Object";
        return node;
    }

    private static List<MethodInsnNode> calls(MethodNode m) {
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
    }

    private static void migrate(ClassNode node) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.load(ForwardStage.A1_1165));
    }

    @Test
    void fogAndAttributeCallsGoToTheGlStateHelper() {
        ClassNode node = modClass("mod/FogUser");
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "fog", "()V", null, null);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/mojang/blaze3d/systems/RenderSystem", "pushLightingAttributes", "()V", false));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(8.0F));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/mojang/blaze3d/systems/RenderSystem", "fogStart", "(F)V", false));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/mojang/blaze3d/systems/RenderSystem", "popAttributes", "()V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 1;
        node.methods.add(m);
        migrate(node);
        List<MethodInsnNode> c = calls(m);
        assertEquals(List.of("pushAttributes", "fogStart", "popAttributes"), c.stream().map(x -> x.name).toList());
        assertTrue(c.stream().allMatch(x -> x.owner.equals(GL)), "every call reaches GlState1165");
    }

    @Test
    void forge36RenderModelBecomesTheHelperWithTheModelData() {
        String desc = "(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;"
                + "Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLjava/util/Random;JI"
                + "Lnet/neoforged/neoforge/client/model/data/ModelData;)Z";
        ClassNode node = modClass("mod/BlockDrawer");
        String owner = "net/minecraft/client/renderer/block/ModelBlockRenderer";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "draw", "(L" + owner + ";" + desc.substring(1, desc.length() - 1) + "Z", null, null);
        int slot = 0;
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot++));
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "renderModel", desc, false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = slot;
        m.maxLocals = slot;
        node.methods.add(m);
        migrate(node);
        MethodInsnNode call = calls(m).get(0);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("org/kylepitcock/legacyconnector/v1_16_5/client/BlockRender1165", call.owner);
        assertEquals("(L" + owner + ";" + desc.substring(1), call.desc);
    }

    @Test
    void theNoTextureConstantOfType16IsTheStandIn() {
        ClassNode node = modClass("mod/Types");
        node.superName = "net/minecraft/client/renderer/RenderType";
        String shard = "Lnet/minecraft/client/renderer/RenderStateShard$TextureStateShard;";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "none", "()" + shard, null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "mod/Types", "NO_TEXTURE", shard));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        node.methods.add(m);
        migrate(node);
        MethodInsnNode call = calls(m).get(0);
        assertEquals("org/kylepitcock/legacyconnector/v1_16_5/client/NoTexture1165", call.owner);
        assertEquals("noTexture", call.name);
    }

    @Test
    void aSubclassOfModelRendererCallsTheCubesAndChildrenConstructor() {
        ClassNode node = modClass("mod/Part");
        node.superName = "net/minecraft/client/model/geom/ModelPart";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/client/model/Model;)V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "net/minecraft/client/model/geom/ModelPart", "<init>", "(Lnet/minecraft/client/model/Model;)V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        init.maxStack = 2;
        init.maxLocals = 2;
        node.methods.add(init);
        migrate(node);
        List<String> names = calls(init).stream().map(x -> x.owner.substring(x.owner.lastIndexOf('/') + 1) + "." + x.name + x.desc).toList();
        assertTrue(names.contains("ModelPart.<init>(Ljava/util/List;Ljava/util/Map;)V"), names.toString());
        assertTrue(names.contains("Parts1165.adoptSubclass(Ljava/lang/Object;Ljava/lang/Object;)V"), names.toString());
    }

    /** 1.16 mods registered renderers as {@code TippableArrowRenderer::new}; 1.21.1 has only the context constructor. */
    @Test
    void aRendererConstructorReferenceGetsTheContext() {
        ClassNode node = modClass("mod/ClientSetup");
        String renderer = "net/minecraft/client/renderer/entity/TippableArrowRenderer";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "factory", "()Ljava/lang/Object;", null, null);
        Handle bsm = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        Handle ctor = new Handle(Opcodes.H_NEWINVOKESPECIAL, renderer, "<init>", "(L" + DISPATCHER + ";)V", false);
        m.instructions.add(new InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;", bsm,
                Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"), ctor, Type.getType("(L" + DISPATCHER + ";)L" + renderer + ";")));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        assertEquals(1, RendererContext1165Pass.handles(node, h));
        MethodNode trampoline = node.methods.stream().filter(x -> x.name.startsWith("lambda$ctx1165$")).findFirst().orElseThrow();
        RendererContext1165Pass.apply(node, h);
        MethodInsnNode made = calls(trampoline).stream().filter(x -> x.name.equals("<init>")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;)V", made.desc);
        assertTrue(Arrays.stream(trampoline.instructions.toArray()).anyMatch(i -> i instanceof TypeInsnNode t && t.desc.equals(renderer)));
    }
}
