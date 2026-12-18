package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_INTERFACE;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.V1_8;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.11.2 recipe classes on 1.12's IRecipe: the size check and, for a class that implements IRecipe itself, the registry entry members. */
class Forward1112Test {
    private static final String P12 = "legacyconnector/v1_12_2/net/minecraft/";
    private static final String RECIPE = P12 + "item/crafting/IRecipe";
    private static final String SHAPED = P12 + "item/crafting/ShapedRecipes";

    private static Hierarchy hierarchy() {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo recipe = new ClassInfo(RECIPE, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        ClassInfo shaped = new ClassInfo(SHAPED, "java/lang/Object", List.of(RECIPE), ACC_PUBLIC);
        ClassInfo name = new ClassInfo(P12 + "util/ResourceLocation", "java/lang/Object", List.of(), ACC_PUBLIC);
        for (ClassInfo c : List.of(new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), recipe, shaped, name)) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_12_2);
    }

    private static ClassNode recipe(Hierarchy h, String name, String sup, String... itf) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        n.interfaces.addAll(List.of(itf));
        MethodNode size = new MethodNode(ACC_PUBLIC, "getRecipeSize", "()I", null, null);
        n.methods.add(size);
        h.addLocal(ClassInfo.of(n));
        return n;
    }

    private static Set<String> added(ClassNode n) {
        return n.methods.stream().map(m -> m.name + m.desc).collect(Collectors.toSet());
    }

    @Test
    void aRecipeImplementingIRecipeItselfBecomesARegistryEntry() {
        Hierarchy h = hierarchy();
        ClassNode own = recipe(h, "mod/OwnRecipe", "java/lang/Object", RECIPE);
        assertEquals(4, Forward1112.apply(own, h, LegacyVersion.V1_11_2));
        Set<String> methods = added(own);
        assertTrue(methods.contains("canFit(II)Z"));
        assertTrue(methods.contains("setRegistryName(L" + P12 + "util/ResourceLocation;)Ljava/lang/Object;"), methods.toString());
        assertTrue(methods.contains("getRegistryName()L" + P12 + "util/ResourceLocation;"), methods.toString());
        assertTrue(methods.contains("getRegistryType()Ljava/lang/Class;"));
        assertEquals(1, own.fields.size());
    }

    @Test
    void aRecipeExtendingAShimRecipeInheritsItsRegistryName() {
        Hierarchy h = hierarchy();
        ClassNode sub = recipe(h, "mod/SubRecipe", SHAPED);
        assertEquals(1, Forward1112.apply(sub, h, LegacyVersion.V1_11_2)); // canFit only
        assertTrue(sub.fields.isEmpty());
    }

    @Test
    void a1122RecipeIsLeftAlone() {
        Hierarchy h = hierarchy();
        ClassNode own = recipe(h, "mod/Recipe1122", "java/lang/Object", RECIPE);
        assertEquals(0, Forward1112.apply(own, h, LegacyVersion.V1_12_2));
    }
}
