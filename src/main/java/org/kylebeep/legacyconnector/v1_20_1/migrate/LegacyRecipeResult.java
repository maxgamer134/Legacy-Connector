package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Stands in for the recipe outputs of 1.20.1's vanilla recipe builders ({@code ShapedRecipeBuilder.Result}, {@code ShapelessRecipeBuilder.Result},
 * {@code SimpleCookingRecipeBuilder.Result}, {@code SingleItemRecipeBuilder.Result}, the smithing builders' results): what
 * {@code builder.save(Consumer<FinishedRecipe>)} handed to its consumer. 1.21.1's builders save to a {@code RecipeOutput} instead; the layer saves them
 * to one that keeps the built recipe and its unlock advancement here ({@link RecipeBuilders1201}). Mods build recipes this way at run time and write
 * them into a data pack they fill themselves (a dynamic pack of recipes for every wood type), reading {@link #serializeRecipe()} and
 * {@link #serializeAdvancement()}.
 *
 * <p>The JSON is the recipe in 1.20.1's shape ({@link #legacyShape}), as the vanilla 1.20.1 builders wrote it: mods read it back themselves (a recipe
 * template that takes {@code result.item}), and a pack a 1.20.1 mod fills at run time goes through the layer's recipe conversion like the recipe files of
 * its jar, so 1.21.1 reads the converted recipe.
 *
 * <p>1.16.5's results were classes of their own that mods extended in their data generators (a stonecutting result without advancement, a shaped
 * result writing an NBT result): the constructors those subclasses call are here with 1.16.5's arguments. They write the recipe the 1.16.5 result
 * wrote ({@code serializeRecipeData}); a subclass that overrides {@code serializeRecipeData} has its own JSON in {@link #serializeRecipe()}.
 */
public class LegacyRecipeResult implements LegacyFinishedRecipe {
    private final Identifier id;
    private final JsonObject recipe;
    private final RecipeSerializer<?> serializer;
    @Nullable
    private final Identifier advancementId;
    @Nullable
    private JsonObject advancement;
    @Nullable
    private net.minecraft.advancements.Advancement.Builder advancementBuilder;

    /** @param recipe the recipe as 1.21.1 encodes it ({@code Recipe.CODEC}) */
    public LegacyRecipeResult(Identifier id, JsonObject recipe, RecipeSerializer<?> serializer, @Nullable Identifier advancementId,
            @Nullable JsonObject advancement) {
        this.id = id;
        this.recipe = legacyShape(recipe);
        this.serializer = serializer;
        this.advancementId = advancementId;
        this.advancement = advancement;
    }

    /** 1.16.5 {@code SingleItemRecipeBuilder.Result} (stonecutting). */
    public LegacyRecipeResult(Identifier id, RecipeSerializer<?> serializer, String group, Ingredient ingredient, Item result, int count,
            net.minecraft.advancements.Advancement.Builder advancement, Identifier advancementId) {
        this(id, serializer, advancement, advancementId);
        group(group);
        recipe.add("ingredient", MiscCompat.ingredientToJson(ingredient));
        recipe.addProperty("result", itemId(result));
        recipe.addProperty("count", count);
    }

    /** 1.16.5 {@code ShapedRecipeBuilder.Result} (an inner class: the builder comes first). */
    public LegacyRecipeResult(net.minecraft.data.recipes.ShapedRecipeBuilder builder, Identifier id, Item result, int count, String group,
            List<String> pattern, Map<Character, Ingredient> key, net.minecraft.advancements.Advancement.Builder advancement, Identifier advancementId) {
        this(id, RecipeSerializer.SHAPED_RECIPE, advancement, advancementId);
        group(group);
        JsonArray rows = new JsonArray();
        for (String row : pattern) rows.add(row);
        recipe.add("pattern", rows);
        JsonObject keys = new JsonObject();
        for (Map.Entry<Character, Ingredient> e : key.entrySet()) keys.add(String.valueOf(e.getKey()), MiscCompat.ingredientToJson(e.getValue()));
        recipe.add("key", keys);
        recipe.add("result", itemResult(result, count));
    }

    /** 1.16.5 {@code ShapelessRecipeBuilder.Result}. */
    public LegacyRecipeResult(Identifier id, Item result, int count, String group, List<Ingredient> ingredients,
            net.minecraft.advancements.Advancement.Builder advancement, Identifier advancementId) {
        this(id, RecipeSerializer.SHAPELESS_RECIPE, advancement, advancementId);
        group(group);
        JsonArray list = new JsonArray();
        for (Ingredient ingredient : ingredients) list.add(MiscCompat.ingredientToJson(ingredient));
        recipe.add("ingredients", list);
        recipe.add("result", itemResult(result, count));
    }

    /** 1.16.5 {@code CookingRecipeBuilder.Result} (smelting, blasting, smoking, campfire). */
    public LegacyRecipeResult(Identifier id, String group, Ingredient ingredient, Item result, float experience, int cookingTime,
            net.minecraft.advancements.Advancement.Builder advancement, Identifier advancementId, RecipeSerializer<?> serializer) {
        this(id, serializer, advancement, advancementId);
        group(group);
        recipe.add("ingredient", MiscCompat.ingredientToJson(ingredient));
        recipe.addProperty("result", itemId(result));
        recipe.addProperty("experience", experience);
        recipe.addProperty("cookingtime", cookingTime);
    }

    private LegacyRecipeResult(Identifier id, RecipeSerializer<?> serializer, @Nullable net.minecraft.advancements.Advancement.Builder advancement,
            @Nullable Identifier advancementId) {
        this.id = id;
        this.serializer = serializer;
        this.advancementId = advancementId;
        this.advancementBuilder = advancement;
        this.recipe = new JsonObject();
        Identifier type = serializer == null ? null : BuiltInRegistries.RECIPE_SERIALIZER.getKey(serializer);
        if (type != null) recipe.addProperty("type", type.toString());
    }

    private void group(@Nullable String group) {
        if (group != null && !group.isEmpty()) recipe.addProperty("group", group);
    }

    private static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static JsonObject itemResult(Item item, int count) {
        JsonObject result = new JsonObject();
        result.addProperty("item", itemId(item));
        if (count > 1) result.addProperty("count", count);
        return result;
    }

    private static final java.util.Set<String> STRING_RESULTS = java.util.Set.of("minecraft:smelting", "minecraft:blasting", "minecraft:smoking",
            "minecraft:campfire_cooking", "minecraft:stonecutting");

    /**
     * A vanilla recipe as 1.21.1 encodes it, in the shape 1.20.1 wrote it: an object result {@code {id, count, components}} is {@code {item, count, nbt}}
     * ({@link RecipeCompat#legacyFile}); a cooking recipe's result is the item id alone, and a stonecutting recipe's is the id with {@code count} beside it.
     */
    static JsonObject legacyShape(JsonObject modern) {
        JsonObject out = RecipeCompat.legacyFile(modern);
        String type = out.get("type") instanceof com.google.gson.JsonPrimitive t ? t.getAsString() : "";
        if (STRING_RESULTS.contains(type) && out.get("result") instanceof JsonObject result && result.get("item") instanceof com.google.gson.JsonPrimitive item) {
            out.add("result", item);
            if (type.equals("minecraft:stonecutting")) out.addProperty("count", result.has("count") ? result.get("count").getAsInt() : 1);
        }
        return out;
    }

    /** The recipe; a 1.16.5 subclass that writes its own fields is asked for them, as 1.16.5's {@code getRecipeJson} did. */
    @Override
    public JsonObject serializeRecipe() {
        return getClass() == LegacyRecipeResult.class ? recipe.deepCopy() : LegacyFinishedRecipe.super.serializeRecipe();
    }

    /** The recipe's own fields, without its {@code type} (1.20.1's {@code serializeRecipeData}: a wrapper adds the type itself). */
    @Override
    public void serializeRecipeData(JsonObject json) {
        for (Map.Entry<String, com.google.gson.JsonElement> e : recipe.entrySet()) {
            if (!e.getKey().equals("type")) json.add(e.getKey(), e.getValue().deepCopy());
        }
    }

    @Override
    public Identifier id() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getType() {
        return serializer;
    }

    @Override
    @Nullable
    public JsonObject serializeAdvancement() {
        if (advancement == null && advancementBuilder != null) {
            advancement = AdvancementCompat.builderToJson(advancementBuilder);
            advancementBuilder = null;
        }
        return advancement == null ? null : advancement.deepCopy();
    }

    @Override
    @Nullable
    public Identifier getAdvancementId() {
        return advancementId;
    }
}
