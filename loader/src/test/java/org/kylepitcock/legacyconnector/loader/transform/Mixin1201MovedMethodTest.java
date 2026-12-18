package org.kylepitcock.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** C rows: a mixin of WorldStem.load (1.18.2; moved to WorldLoader.load in 1.19) targets WorldLoader (ATM7: KubeJS's server script manager). */
class Mixin1201MovedMethodTest {
    private static ClassNode mixin(boolean withShadow) {
        return mixin(withShadow, "Lnet/minecraft/server/packs/resources/CloseableResourceManager;", false);
    }

    private static ClassNode mixin(boolean withShadow, String localType, boolean ordinal) {
        ClassNode node = new ClassNode();
        node.name = "test/WorldStemMixin";
        node.access = Opcodes.ACC_PUBLIC;
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/server/WorldStem")))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "inject", "(" + localType + ")" + localType, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "STORE"));
        AnnotationNode modify = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");
        modify.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("load(Lnet/minecraft/server/packs/repository/PackRepository;)V")), "at", at));
        if (ordinal) modify.values.addAll(List.of("ordinal", 1));
        m.visibleAnnotations = new ArrayList<>(List.of(modify));
        node.methods.add(m);
        if (withShadow) {
            FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, "x", "I", null, null);
            f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
            node.fields.add(f);
        }
        return node;
    }

    @Test
    void aMixinOfTheMovedMethodTargetsTheNewClass() {
        ClassNode node = mixin(false);
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(node, node.invisibleAnnotations.get(0), "net/minecraft/server/WorldStem"));
        assertEquals(List.of("net/minecraft/server/WorldLoader"), Mixin1201.targetsOf(node));
        assertEquals(List.of("load"), node.methods.get(0).visibleAnnotations.get(0).values.get(1));
    }

    @Test
    void aMixinOfARenamedMovedMethodTargetsTheNewNameAndAModifyVariableThereIsLeftOut() {
        // 1.19.2 BuiltinRegistries.bootstrap is 1.21.1 BuiltInRegistries.createContents: an @Inject at its return follows (Repurposed Structures)
        ClassNode node = new ClassNode();
        node.name = "test/BuiltinRegistriesMixin";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/data/BuiltinRegistries")))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "init", "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "RETURN"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("bootstrap()V")), "at", new ArrayList<>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        node.methods.add(m);
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(node, node.invisibleAnnotations.get(0), "net/minecraft/data/BuiltinRegistries"));
        assertEquals(List.of("net/minecraft/core/registries/BuiltInRegistries"), Mixin1201.targetsOf(node));
        assertEquals(List.of("createContents"), inject.values.get(1));

        // the row stores no local ("-"): a @ModifyVariable of the old method has nothing certain to hook
        ClassNode modify = new ClassNode();
        modify.name = "test/BuiltinRegistriesModify";
        AnnotationNode t2 = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        t2.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/data/BuiltinRegistries")))));
        modify.invisibleAnnotations = new ArrayList<>(List.of(t2));
        MethodNode mv = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "mod", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        AnnotationNode mvAnn = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");
        mvAnn.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("bootstrap()V")), "at", at));
        mv.visibleAnnotations = new ArrayList<>(List.of(mvAnn));
        modify.methods.add(mv);
        String why = Mixin1201.retargetMovedMethod(modify, modify.invisibleAnnotations.get(0), "net/minecraft/data/BuiltinRegistries");
        assertTrue(why != null && !why.equals(Mixin1201.RETARGETED), why);
    }

    @Test
    void aMixinWithShadowsKeepsItsTarget() {
        ClassNode node = mixin(true);
        org.junit.jupiter.api.Assertions.assertNull(Mixin1201.retargetMovedMethod(node, node.invisibleAnnotations.get(0), "net/minecraft/server/WorldStem"));
        assertEquals(List.of("net/minecraft/server/WorldStem"), Mixin1201.targetsOf(node));
    }
    @Test
    void aModifyVariableThatMightHitAnotherLocalIsNotRetargeted() {
        // another type than the one the new method stores once
        ClassNode other = mixin(false, "Lnet/minecraft/server/packs/repository/PackRepository;", false);
        org.junit.jupiter.api.Assertions.assertNotNull(Mixin1201.retargetMovedMethod(other, other.invisibleAnnotations.get(0), "net/minecraft/server/WorldStem"));
        org.junit.jupiter.api.Assertions.assertNotEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(other, other.invisibleAnnotations.get(0), "net/minecraft/server/WorldStem"));
        assertEquals(List.of("net/minecraft/server/WorldStem"), Mixin1201.targetsOf(other));
        // the right type, but an ordinal of the old body
        ClassNode byOrdinal = mixin(false, "Lnet/minecraft/server/packs/resources/CloseableResourceManager;", true);
        String why = Mixin1201.retargetMovedMethod(byOrdinal, byOrdinal.invisibleAnnotations.get(0), "net/minecraft/server/WorldStem");
        assertTrue(why != null && why.contains("ordinal"), why);
    }
}
