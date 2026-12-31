package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/** Mixins into a class the layer hosts with its own stand-in apply there when the stand-in declares every member they reach. */
class StandInTargets1201Test implements Opcodes {
    private static final String MIG = "org/kylebeep/legacyconnector/v1_20_1/migrate/";

    private static ClassNode mixin(String superName, int access) {
        ClassNode n = new ClassNode();
        n.name = "mod/mixin/M";
        n.superName = superName;
        n.access = access;
        n.methods = new ArrayList<>();
        n.fields = new ArrayList<>();
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc, String annotation, Object... values) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        AnnotationNode a = new AnnotationNode(annotation);
        if (values.length > 0) a.values = new ArrayList<>(List.of(values));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    @Test
    void classStandInsAreListed() {
        for (String s : List.of("LegacyCheckbox", "LegacyImageButton", "LegacyProjectileDispenseBehavior", "LegacyBowlFoodItem", "LegacyHorseArmorItem")) {
            assertTrue(StandInTargets1201.listed(MIG + s), s);
        }
        // the game does the work of this one elsewhere in 1.21.1: a mixin there would only change the mods' own calls
        assertFalse(StandInTargets1201.listed(MIG + "LegacyBookAccess"));
    }

    /** A disc's use on a jukebox, its tooltip name and its constructors are the stand-in's own; a render entry's private bits are too. */
    @Test
    void theDiscAndTheRenderEntryTakeMixins() {
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";
        ClassNode disc = mixin("java/lang/Object", ACC_PUBLIC);
        method(disc, ACC_PUBLIC, "use", "(Lnet/minecraft/world/item/context/UseOnContext;" + cir, "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("useOn"));
        method(disc, ACC_PUBLIC, "name", "(" + cir, "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("getDisplayName"));
        assertNull(StandInTargets1201.unmet(disc, MIG + "LegacyRecordItem", null));
        ClassNode make = mixin("java/lang/Object", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        method(make, ACC_PUBLIC | ACC_STATIC, "create", "(ILnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/item/Item$Properties;I)L" + MIG + "LegacyRecordItem;",
                "Lorg/spongepowered/asm/mixin/gen/Invoker;", "value", "<init>");
        assertNull(StandInTargets1201.unmet(make, MIG + "LegacyRecordItem", null));
        ClassNode entry = mixin("java/lang/Object", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        method(entry, ACC_PUBLIC | ACC_ABSTRACT, "getChunk", "()Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;",
                "Lorg/spongepowered/asm/mixin/gen/Accessor;", "value", "chunk");
        assertNull(StandInTargets1201.unmet(entry, MIG + "ClientRenderChunkInfo1201", null));
        method(entry, ACC_PUBLIC | ACC_ABSTRACT, "getOther", "()I", "Lorg/spongepowered/asm/mixin/gen/Accessor;", "value", "gone");
        assertNotNull(StandInTargets1201.unmet(entry, MIG + "ClientRenderChunkInfo1201", null));
    }

    @Test
    void aHookIntoTreeGrowthGoesToTheGamesOwnGrower() {
        String cir = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";
        ClassNode grow = mixin("java/lang/Object", ACC_PUBLIC);
        method(grow, ACC_PUBLIC, "cypress", "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;" + cir, "Lorg/spongepowered/asm/mixin/injection/Inject;",
                "method", List.of("growTree"));
        assertEquals("net/minecraft/world/level/block/grower/TreeGrower", StandInTargets1201.workingClass(grow, MIG + "LegacyTreeGrower", c -> true));
        assertNull(StandInTargets1201.workingClass(grow, MIG + "LegacyCheckbox", c -> true));
        // the game's grower has no getConfiguredFeature of the old shape
        ClassNode feature = mixin("java/lang/Object", ACC_PUBLIC);
        method(feature, ACC_PUBLIC, "feature", "(Lnet/minecraft/util/RandomSource;Z" + cir, "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("getConfiguredFeature"));
        assertNull(StandInTargets1201.workingClass(feature, MIG + "LegacyTreeGrower", c -> true));
    }

    @Test
    void potionTooltipMixinsApplyToThePutBack() {
        // the potion utilities' put-back addPotionTooltip takes the potion items' tooltips when hooked: a redirect of its attribute list's isEmpty with the
        // stack descriptor, and a variable change selected by name, both apply
        assertTrue(StandInTargets1201.listed(MIG + "LegacyPotionUtils"));
        ClassNode redirect = mixin("java/lang/Object", ACC_PUBLIC);
        method(redirect, ACC_PRIVATE | ACC_STATIC, "formatted", "(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;Ljava/util/List;F)Z",
                "Lorg/spongepowered/asm/mixin/injection/Redirect;", "method", List.of("addPotionTooltip(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;F)V"));
        assertNull(StandInTargets1201.unmet(redirect, MIG + "LegacyPotionUtils", null));
        ClassNode variable = mixin("java/lang/Object", ACC_PUBLIC);
        method(variable, ACC_PRIVATE | ACC_STATIC, "hide", "(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
                "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "method", List.of("addPotionTooltip"));
        assertNull(StandInTargets1201.unmet(variable, MIG + "LegacyPotionUtils", null));
    }

    @Test
    void injectionIntoThePotionColourAppliesToTheStandInsStaticCopy() {
        // PotionUtils is the layer's stand-in: a library's @Inject into the static getColor(Collection) selected by its 1.20.1 owner and descriptor applies to the
        // stand-in's own static method (a mixin target that is a stand-in, not a vanilla class)
        ClassNode color = mixin("java/lang/Object", ACC_PUBLIC);
        method(color, ACC_PRIVATE | ACC_STATIC, "ac_getColor", "(Ljava/util/Collection;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V",
                "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("Lnet/minecraft/world/item/alchemy/PotionUtils;getColor(Ljava/util/Collection;)I"));
        assertNull(StandInTargets1201.unmet(color, MIG + "LegacyPotionUtils", null));
    }

    @Test
    void enumExtensionMixinAppliesToTheMapDecorationTypeStandIn() {
        // the 1.20.1 idiom that adds an enum constant (Alex's Caves' MapDecoration.Type mixin): a shadowed $VALUES and a constructor invoker that takes the
        // enum's name and ordinal first; both are members of the stand-in enum (its compiler-made $VALUES, and the constructor of the 1.20.1 shape)
        String type = MIG + "LegacyMapDecorationType";
        ClassNode ext = mixin("java/lang/Object", ACC_PUBLIC);
        FieldNode values = new FieldNode(ACC_PRIVATE | ACC_STATIC, "$VALUES", "[L" + type + ";", null, null);
        values.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        ext.fields.add(values);
        method(ext, ACC_PUBLIC | ACC_STATIC, "create", "(Ljava/lang/String;IZIZ)L" + type + ";", "Lorg/spongepowered/asm/mixin/gen/Invoker;", "value", "<init>");
        assertTrue(StandInTargets1201.listed(type));
        assertNull(StandInTargets1201.unmet(ext, type, null));
        // an invoker of a constructor shape the stand-in lacks is still named as the reason
        ClassNode other = mixin("java/lang/Object", ACC_PUBLIC);
        method(other, ACC_PUBLIC | ACC_STATIC, "create", "(Ljava/lang/String;IJ)L" + type + ";", "Lorg/spongepowered/asm/mixin/gen/Invoker;", "value", "<init>");
        assertEquals("invoker create(Ljava/lang/String;IJ)L" + type + ";", StandInTargets1201.unmet(other, type, null));
    }

    @Test
    void accessorOfADeclaredFieldApplies() {
        // a setter accessor without a value: the field name comes from the method name
        ClassNode n = mixin("java/lang/Object", ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE);
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "setSelected", "(Z)V", "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        assertNull(StandInTargets1201.unmet(n, MIG + "LegacyCheckbox", null));
        ClassNode wrongType = mixin("java/lang/Object", ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE);
        method(wrongType, ACC_PUBLIC | ACC_ABSTRACT, "setSelected", "(I)V", "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        assertEquals("accessor setSelected(I)V", StandInTargets1201.unmet(wrongType, MIG + "LegacyCheckbox", null));
    }

    @Test
    void brewingMixAccessorApplies() {
        // a 1.16 accessor of PotionBrewing$MixPredicate's reagent (refmap name "ingredient"): every mix the layer lists is its LegacyBrewing$Mix, so the
        // accessor must apply there, or the mod's cast to its accessor interface fails with Mixin's IllegalClassLoadError while recipes are sent
        assertTrue(StandInTargets1201.listed(MIG + "LegacyBrewing$Mix"));
        ClassNode n = mixin("java/lang/Object", ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE);
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "getIngredient", "()Lnet/minecraft/world/item/crafting/Ingredient;", "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        assertNull(StandInTargets1201.unmet(n, MIG + "LegacyBrewing$Mix", null));
    }

    @Test
    void invokersAndInjectorsNeedTheirMethods() {
        ClassNode n = mixin("java/lang/Object", ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE);
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "callGetPower", "()F", "Lorg/spongepowered/asm/mixin/gen/Invoker;", "value", "getPower");
        assertNull(StandInTargets1201.unmet(n, MIG + "LegacyProjectileDispenseBehavior", null));
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "callGone", "()F", "Lorg/spongepowered/asm/mixin/gen/Invoker;", "value", "gone");
        assertEquals("invoker callGone()F", StandInTargets1201.unmet(n, MIG + "LegacyProjectileDispenseBehavior", null));

        ClassNode soup = mixin("net/minecraft/world/item/Item", ACC_PUBLIC | ACC_ABSTRACT);
        method(soup, ACC_PRIVATE, "onFinish", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;"
                + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("finishUsingItem"));
        assertNull(StandInTargets1201.unmet(soup, MIG + "LegacyBowlFoodItem", null));
        ClassNode other = mixin("net/minecraft/world/item/Item", ACC_PUBLIC | ACC_ABSTRACT);
        method(other, ACC_PRIVATE, "onUse", "()V", "Lorg/spongepowered/asm/mixin/injection/Inject;", "method", List.of("use"));
        assertEquals("injector target use", StandInTargets1201.unmet(other, MIG + "LegacyBowlFoodItem", null));
    }

    @Test
    void parentMustBeAboveTheStandIn() {
        ClassNode n = mixin("net/minecraft/world/level/block/Block", ACC_PUBLIC | ACC_ABSTRACT);
        assertEquals("super class net/minecraft/world/level/block/Block", StandInTargets1201.unmet(n, MIG + "LegacyBowlFoodItem", null));
    }

    @Test
    void selectorForms() {
        Set<String> members = Set.of("getProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Position;Lnet/minecraft/world/item/ItemStack;)"
                + "Lnet/minecraft/world/entity/projectile/Projectile;", "getPower()F");
        assertTrue(StandInTargets1201.selects(members, "getPower"));
        assertTrue(StandInTargets1201.selects(members, "getPower()F"));
        assertTrue(StandInTargets1201.selects(members, "getProjectile*"));
        assertTrue(StandInTargets1201.selects(members, "Lsome/Owner;getPower()F"));
        assertFalse(StandInTargets1201.selects(members, "getPower()I"));
        assertFalse(StandInTargets1201.selects(members, "getUncertainty"));
    }
}
