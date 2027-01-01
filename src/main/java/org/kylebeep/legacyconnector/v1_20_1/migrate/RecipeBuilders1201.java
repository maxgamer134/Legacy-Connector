package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.data.recipes.SingleItemRecipeBuilder;
import net.minecraft.data.recipes.SmithingTransformRecipeBuilder;
import net.minecraft.data.recipes.SmithingTrimRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * 1.20.1's vanilla recipe builders as mods use them at run time. 1.21.1 kept the builders but they save to a {@code RecipeOutput} (the recipe object
 * and its advancement) where 1.20.1's handed a {@code FinishedRecipe} (JSON writers) to a {@code Consumer}, took a {@code CriterionTriggerInstance}
 * where 1.21.1 takes a {@code Criterion}, and made cooking and stonecutting recipes from a serializer where 1.21.1 takes the recipe's factory.
 * {@code save(Consumer...)} saves to an output that turns each recipe into a {@link LegacyRecipeResult} for the consumer, so a mod reading the result's
 * JSON (a dynamic data pack of recipes for every wood type) gets the recipe the builder made.
 */
public final class RecipeBuilders1201 {
    private RecipeBuilders1201() {}

    // ---- save(Consumer<FinishedRecipe>) --------------------------------------------------------------------------------------------------------

    public static void save(RecipeBuilder builder, Consumer<Object> out) {
        builder.save(output(out));
    }

    public static void save(RecipeBuilder builder, Consumer<Object> out, String id) {
        builder.save(output(out), id);
    }

    public static void save(RecipeBuilder builder, Consumer<Object> out, ResourceLocation id) {
        builder.save(output(out), id);
    }

    public static void save(SmithingTransformRecipeBuilder builder, Consumer<Object> out, String id) {
        builder.save(output(out), id);
    }

    public static void save(SmithingTransformRecipeBuilder builder, Consumer<Object> out, ResourceLocation id) {
        builder.save(output(out), id);
    }

    public static void save(SmithingTrimRecipeBuilder builder, Consumer<Object> out, ResourceLocation id) {
        builder.save(output(out), id);
    }

    /** A recipe output that hands each saved recipe to the 1.20.1 consumer as a {@link LegacyRecipeResult}. */
    static RecipeOutput output(Consumer<Object> out) {
        return new RecipeOutput() {
            @Override
            public Advancement.Builder advancement() {
                // what 1.21.1's RecipeProvider hands its builders: the recipe advancements hang under the recipes root
                return Advancement.Builder.recipeAdvancement().parent(RecipeBuilder.ROOT_RECIPE_ADVANCEMENT);
            }

            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, @Nullable AdvancementHolder advancement, ICondition... conditions) {
                out.accept(result(id, recipe, advancement));
            }
        };
    }

    static LegacyRecipeResult result(ResourceLocation id, Recipe<?> recipe, @Nullable AdvancementHolder advancement) {
        RegistryOps<com.google.gson.JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
        JsonObject json = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        JsonObject adv = advancement == null ? null : Advancement.CODEC.encodeStart(ops, advancement.value()).getOrThrow().getAsJsonObject();
        return new LegacyRecipeResult(id, json, recipe.getSerializer(), advancement == null ? null : advancement.id(), adv);
    }

    /** 1.20.1's special recipe builder: it knows the serializer only. */
    private static final class Special extends SpecialRecipeBuilder {
        final RecipeSerializer<?> serializer;

        Special(RecipeSerializer<?> serializer) {
            super(category -> null);
            this.serializer = serializer;
        }
    }

    public static SpecialRecipeBuilder special(RecipeSerializer<?> serializer) {
        return new Special(serializer);
    }

    /** The consumer gets a recipe of nothing but its type and the category "misc", without an advancement, as from 1.20.1's anonymous result. */
    public static void save(SpecialRecipeBuilder builder, Consumer<Object> out, String id) {
        if (!(builder instanceof Special special)) {
            builder.save(output(out), id);
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", net.minecraft.core.registries.BuiltInRegistries.RECIPE_SERIALIZER.getKey(special.serializer).toString());
        json.addProperty("category", CraftingBookCategory.MISC.getSerializedName());
        out.accept(new LegacyRecipeResult(ResourceLocation.parse(id), json, special.serializer, ResourceLocation.parse(""), null));
    }

    // ---- unlockedBy(String, CriterionTriggerInstance): one per builder, each answers its own type ----------------------------------------------

    public static RecipeBuilder unlockedBy(RecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlockedBy(name, Round6Compat.newCriterion(condition));
    }

    public static ShapedRecipeBuilder unlockedBy(ShapedRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlockedBy(name, Round6Compat.newCriterion(condition));
    }

    public static ShapelessRecipeBuilder unlockedBy(ShapelessRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlockedBy(name, Round6Compat.newCriterion(condition));
    }

    public static SimpleCookingRecipeBuilder unlockedBy(SimpleCookingRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlockedBy(name, Round6Compat.newCriterion(condition));
    }

    public static SingleItemRecipeBuilder unlockedBy(SingleItemRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlockedBy(name, Round6Compat.newCriterion(condition));
    }

    public static SmithingTransformRecipeBuilder unlocks(SmithingTransformRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlocks(name, Round6Compat.newCriterion(condition));
    }

    public static SmithingTrimRecipeBuilder unlocks(SmithingTrimRecipeBuilder b, String name, CriterionTriggerInstance condition) {
        return b.unlocks(name, Round6Compat.newCriterion(condition));
    }

    // ---- builders made from a serializer ------------------------------------------------------------------------------------------------------

    /**
     * {@code new SimpleCookingRecipeBuilder(category, bookCategory, result, ingredient, experience, time, serializer)}: 1.21.1's builder is made through
     * {@code generic} with the recipe's factory, found from the vanilla serializer (smelting, blasting, smoking, campfire). 1.21.1 derives the recipe book
     * category from the serializer and the result as 1.20.1's own factories did; the category the mod passed is not kept (it only picks the recipe book tab).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static SimpleCookingRecipeBuilder newCooking(RecipeCategory category, CookingBookCategory bookCategory, ItemLike result, Ingredient ingredient,
            float experience, int time, RecipeSerializer<?> serializer) {
        return SimpleCookingRecipeBuilder.generic(ingredient, category, result, experience, time, (RecipeSerializer) serializer, cookingFactory(serializer));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static SimpleCookingRecipeBuilder generic(Ingredient ingredient, RecipeCategory category, ItemLike result, float experience, int time,
            RecipeSerializer<?> serializer) {
        return SimpleCookingRecipeBuilder.generic(ingredient, category, result, experience, time, (RecipeSerializer) serializer, cookingFactory(serializer));
    }

    /** The vanilla cooking recipe the serializer reads; a mod's own cooking serializer is not known here, so its recipe is made as smelting. */
    static AbstractCookingRecipe.Factory<?> cookingFactory(RecipeSerializer<?> serializer) {
        if (serializer == RecipeSerializer.BLASTING_RECIPE) return BlastingRecipe::new;
        if (serializer == RecipeSerializer.SMOKING_RECIPE) return SmokingRecipe::new;
        if (serializer == RecipeSerializer.CAMPFIRE_COOKING_RECIPE) return CampfireCookingRecipe::new;
        return SmeltingRecipe::new;
    }

    /** {@code new SingleItemRecipeBuilder(category, serializer, ingredient, result, count)}: the stonecutter's factory for its serializer. */
    public static SingleItemRecipeBuilder newSingleItem(RecipeCategory category, RecipeSerializer<?> serializer, Ingredient ingredient, ItemLike result,
            int count) {
        SingleItemRecipe.Factory<?> factory = StonecutterRecipe::new;
        return new SingleItemRecipeBuilder(category, factory, ingredient, result, count);
    }

    /** {@code CraftingRecipeBuilder.determineBookCategory}: 1.21.1 moved it to {@code RecipeBuilder}. */
    public static CraftingBookCategory determineBookCategory(RecipeCategory category) {
        return RecipeBuilder.determineBookCategory(category);
    }
}
