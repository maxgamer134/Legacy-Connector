package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.19.2 code sees only the smithing recipes 1.19.2 had: a trim recipe failed its cast to the upgrade recipe (pack client run 42). */
class SmithingAsIn1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void smithingKeepsOnlyTheTransformRecipes() {
        var transform = new SmithingTransformRecipe(Ingredient.EMPTY, Ingredient.of(Items.DIAMOND_SWORD), Ingredient.of(Items.NETHERITE_INGOT),
                new ItemStack(Items.NETHERITE_SWORD));
        var trim = new SmithingTrimRecipe(Ingredient.EMPTY, Ingredient.of(Items.DIAMOND_CHESTPLATE), Ingredient.of(Items.REDSTONE));
        assertEquals(List.of(transform), Common1192.smithingAsIn1192(RecipeType.SMITHING, List.of(transform, trim)));
    }

    /** 1.16's {@code byType(SMITHING)} (JEI 1.16's smithing category read it and cast each recipe): the trim recipes are left out of the map too. */
    @Test
    void theSmithingMapKeepsOnlyTheTransformRecipes() {
        var transform = new SmithingTransformRecipe(Ingredient.EMPTY, Ingredient.of(Items.DIAMOND_SWORD), Ingredient.of(Items.NETHERITE_INGOT),
                new ItemStack(Items.NETHERITE_SWORD));
        var trim = new SmithingTrimRecipe(Ingredient.EMPTY, Ingredient.of(Items.DIAMOND_CHESTPLATE), Ingredient.of(Items.REDSTONE));
        var up = net.minecraft.resources.Identifier.withDefaultNamespace("netherite_sword_smithing");
        var tr = net.minecraft.resources.Identifier.withDefaultNamespace("coast_armor_trim_smithing_template_smithing_trim");
        java.util.Map<Object, Object> all = new java.util.LinkedHashMap<>();
        all.put(up, transform);
        all.put(tr, trim);
        assertEquals(java.util.Map.of(up, transform), Common1192.smithingAsIn1192(RecipeType.SMITHING, all));
        java.util.Map<Object, Object> other = java.util.Map.of(up, "anything");
        assertSame(other, Common1192.smithingAsIn1192(RecipeType.CRAFTING, other));
    }

    @Test
    void otherTypesAreUnchanged() {
        List<Object> list = List.of("anything");
        assertSame(list, Common1192.smithingAsIn1192(RecipeType.CRAFTING, list));
    }
}
