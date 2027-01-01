package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** 1.13.2's render layers: made with the renderer class each was written for; the armor layer made its own models. */
class RenderLayers1132PassTest implements Opcodes {
    private static final String E = "net/minecraft/client/renderer/entity/", L = E + "layers/", PARENT = "(L" + E + "RenderLayerParent;)V",
            STRAY = "org/kylebeep/legacyconnector/v1_16_5/client/StrayClothingLayer1165", ARMOR = "org/kylebeep/legacyconnector/v1_13_2/client/ArmorLayer1132";

    @Test
    void theParameterIsTheInterface() {
        assertEquals(List.of(STRAY + PARENT), made(STRAY, E + "LivingEntityRenderer"));
        assertEquals(List.of(L + "SaddleLayer" + PARENT), made(L + "SaddleLayer", E + "PigRenderer"));
        assertEquals(List.of(L + "ItemInHandLayer" + PARENT), made(L + "ItemInHandLayer", E + "LivingEntityRenderer"));
    }

    @Test
    void whatKeepsItsParameter() {
        assertEquals(List.of(L + "ArrowLayer(L" + E + "LivingEntityRenderer;)V"), made(L + "ArrowLayer", E + "LivingEntityRenderer"));
        assertEquals(List.of("mod/OwnLayer(L" + E + "PigRenderer;)V"), made("mod/OwnLayer", E + "PigRenderer"));
        assertEquals(List.of(L + "ParrotOnShoulderLayer(L" + E + "EntityRenderDispatcher;)V"), made(L + "ParrotOnShoulderLayer", E + "EntityRenderDispatcher"));
    }

    @Test
    void theArmorLayer() {
        assertEquals(List.of(ARMOR + "(L" + E + "LivingEntityRenderer;)V"), made(L + "HumanoidArmorLayer", E + "LivingEntityRenderer"));
        ClassNode own = node(L + "HumanoidArmorLayer", L + "HumanoidArmorLayer", E + "LivingEntityRenderer", false);
        RenderLayers1132Pass.apply(own, new Mc1201Hierarchy());
        assertEquals(ARMOR, own.superName);
        assertEquals(List.of(ARMOR + "(L" + E + "LivingEntityRenderer;)V"), calls(own));
    }

    private static List<String> made(String layer, String renderer) {
        ClassNode node = node("java/lang/Object", layer, renderer, true);
        RenderLayers1132Pass.apply(node, new Mc1201Hierarchy());
        String type = Arrays.stream(node.methods.get(0).instructions.toArray()).filter(i -> i.getOpcode() == NEW).map(i -> ((TypeInsnNode) i).desc).findFirst().orElseThrow();
        assertEquals(calls(node).get(0).replaceAll("\\(.*", ""), type, "the class made is the one constructed");
        return calls(node);
    }

    private static List<String> calls(ClassNode node) {
        return Arrays.stream(node.methods.get(0).instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).owner + ((MethodInsnNode) i).desc).toList();
    }

    private static ClassNode node(String superName, String layer, String renderer, boolean make) {
        MethodNode m = new MethodNode(ACC_PUBLIC, "f", "()V", null, null);
        if (make) m.instructions.add(new TypeInsnNode(NEW, layer));
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, layer, "<init>", "(L" + renderer + ";)V", false));
        m.instructions.add(new InsnNode(RETURN));
        ClassNode node = new ClassNode();
        node.name = "mod/Layers";
        node.superName = superName;
        node.methods.add(m);
        return node;
    }
}
