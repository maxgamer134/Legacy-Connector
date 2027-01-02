package org.kylebeep.legacyconnector.loader.transform;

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
    @Test
    void aConstructorMixinOfTheOldWorldSettingsTargetsWorldOptions() {
        // 1.19.2 WorldGenSettings(seed, structures, bonusChest, dimensions, legacyCustomOptions): its options live in WorldOptions since 1.19.3
        ClassNode node = new ClassNode();
        node.name = "test/WorldGenSettingsMixin";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/level/levelgen/WorldGenSettings")))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "seed", "(JZZLnet/minecraft/core/Registry;Ljava/util/Optional;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "TAIL"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("<init>(JZZLnet/minecraft/core/Registry;Ljava/util/Optional;)V")), "at", new ArrayList<>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        node.methods.add(m);
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(node, node.invisibleAnnotations.get(0), "net/minecraft/world/level/levelgen/WorldGenSettings"));
        assertEquals(List.of("net/minecraft/world/level/levelgen/WorldOptions"), Mixin1201.targetsOf(node));
        assertEquals(List.of("<init>"), inject.values.get(1));
    }

    /**
     * A skin texture mixin whose selector still holds the jar's SRG name: the method moved to SkinManager$TextureCache (C row with two local types), and
     * the handler's two @Local captures are of those types, so the class moves.
     */
    @Test
    void anSrgSelectorOfAMovedMethodMovesWithItsLocals() {
        ClassNode node = new ClassNode();
        node.name = "test/SkinManagerMixin";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/client/resources/SkinManager")))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        String rl = "Lnet/minecraft/resources/ResourceLocation;", tex = "Lnet/minecraft/client/renderer/texture/HttpTexture;";
        MethodNode h = new MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, "remember",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;" + rl + tex + ")V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/client/renderer/texture/TextureManager;register(" + rl
                + "Lnet/minecraft/client/renderer/texture/AbstractTexture;)V"));
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inj.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("m_118828_(Lcom/mojang/authlib/minecraft/MinecraftProfileTexture;)" + rl)),
                "at", new ArrayList<>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inj));
        AnnotationNode local = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;");
        h.invisibleParameterAnnotations = new List[] {null, new ArrayList<>(List.of(local)), new ArrayList<>(List.of(local))};
        node.methods.add(h);
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(node, target, "net/minecraft/client/resources/SkinManager", null, null,
                java.util.Map.of("m_118828_", "registerTexture")));
        assertEquals(List.of("net/minecraft/client/resources/SkinManager$TextureCache"), Mixin1201.targetsOf(node));
        assertEquals(List.of("registerTexture"), inj.values.get(1));
    }

    /** The same mixin with a @Local of another type (not one the moved method stores once) stays out. */
    @Test
    void aLocalOfAnotherTypeKeepsTheMixinOut() {
        ClassNode node = new ClassNode();
        node.name = "test/SkinManagerMixin";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/client/resources/SkinManager")))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        MethodNode h = new MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, "remember",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;Ljava/lang/String;)V", null, null);
        AnnotationNode inj = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        inj.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("registerTexture")), "at", new ArrayList<>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(inj));
        h.invisibleParameterAnnotations = new List[] {null, new ArrayList<>(List.of(new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Local;")))};
        node.methods.add(h);
        String why = Mixin1201.retargetMovedMethod(node, target, "net/minecraft/client/resources/SkinManager", null, null, java.util.Map.of());
        org.junit.jupiter.api.Assertions.assertTrue(why != null && why.contains("@Local"), why);
    }

    @Test
    void aHookOfTheOldRecipeReaderGetsTheOverloadOfItsArgumentsOrIsLeftOut() {
        String manager = "net/minecraft/world/item/crafting/RecipeManager", stand = "org/kylebeep/legacyconnector/v1_20_1/migrate/RecipeJson1201";
        String id = "Lnet/minecraft/resources/ResourceLocation;", json = "Lcom/google/gson/JsonObject;";
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
        // the game's own two arguments (a Fabric mod): the two-argument method, not whichever of the name comes first
        ClassNode two = hook(manager, "(" + id + json + cir + ")V");
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(two, two.invisibleAnnotations.get(0), manager));
        assertEquals(List.of(stand), Mixin1201.targetsOf(two));
        assertEquals(List.of("fromJson(" + id + json + ")Lnet/minecraft/world/item/crafting/Recipe;"), two.methods.get(0).visibleAnnotations.get(0).values.get(1));
        // the callback alone says nothing of the overload
        ClassNode none = hook(manager, "(" + cir + ")V");
        assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(none, none.invisibleAnnotations.get(0), manager));
        assertEquals(List.of("fromJson"), none.methods.get(0).visibleAnnotations.get(0).values.get(1));
        // one argument fits neither: the mixin is left out, not applied and refused
        ClassNode one = hook(manager, "(" + id + cir + ")V");
        String why = Mixin1201.retargetMovedMethod(one, one.invisibleAnnotations.get(0), manager);
        assertTrue(why != null && why.contains("no overload"), why);
        assertEquals(List.of(manager), Mixin1201.targetsOf(one));
    }

    private static ClassNode hook(String owner, String handlerDesc) {
        ClassNode node = new ClassNode();
        node.name = "test/RecipeManagerMixin";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(owner)))));
        node.invisibleAnnotations = new ArrayList<>(List.of(target));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "deserialize", handlerDesc, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "RETURN"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("fromJson")), "at", new ArrayList<>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        node.methods.add(m);
        return node;
    }

    @Test
    void aMixinThatSaysWhichSlotAnItemGoesToMovesFromMobToLivingEntity() {
        // 1.16.5 Campanion: the static Mob.getEquipmentSlotForItem; 1.21.1 asks LivingEntity's instance method
        for (String selector : new String[] {"getEquipmentSlotForItem",
                "Lnet/minecraft/world/entity/Mob;getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;",
                "getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;"}) {
            ClassNode node = new ClassNode();
            node.name = "test/MobMixin";
            AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
            target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Mob")))));
            node.invisibleAnnotations = new ArrayList<>(List.of(target));
            MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "slot",
                    "(Lnet/minecraft/world/item/ItemStack;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", null, null);
            AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
            at.values = new ArrayList<>(List.of("value", "HEAD"));
            AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
            inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector)), "at", new ArrayList<>(List.of(at))));
            m.visibleAnnotations = new ArrayList<>(List.of(inject));
            node.methods.add(m);
            assertEquals(Mixin1201.RETARGETED, Mixin1201.retargetMovedMethod(node, node.invisibleAnnotations.get(0), "net/minecraft/world/entity/Mob"));
            assertEquals(List.of("net/minecraft/world/entity/LivingEntity"), Mixin1201.targetsOf(node));
        }
    }
}
