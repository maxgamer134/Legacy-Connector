package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's vanilla recipe builders saved to a {@code Consumer<FinishedRecipe>} at run time, through {@link RecipeBuilders1201}. */
class RecipeBuilders1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** 1.20.1's {@code CriterionTriggerInstance.serializeToJson(context)} on a vanilla condition: the "conditions" object its trigger's codec writes. */
    @Test
    void aVanillaConditionIsWrittenAsItsConditionsJson() {
        var condition = Round6Compat.conditionOf(InventoryChangeTrigger.TriggerInstance.hasItems(Items.OAK_PLANKS));

        JsonObject json = CritCompat.conditionsToJson((net.minecraft.advancements.CriterionTriggerInstance) condition, null);

        assertTrue(json.has("items"), json.toString());
        assertTrue(json.toString().contains("minecraft:oak_planks"), json.toString());
    }

    /** 1.20.1's {@code Advancement.Builder.getCriteria()}: the criteria added so far, by name. */
    @Test
    void anAdvancementBuildersCriteriaAreRead() {
        var builder = net.minecraft.advancements.Advancement.Builder.advancement();
        builder.addCriterion("has_planks", InventoryChangeTrigger.TriggerInstance.hasItems(Items.OAK_PLANKS));

        var criteria = AdvancementCompat.builderCriteria(builder);

        assertEquals(java.util.Set.of("has_planks"), criteria.keySet());
    }

    /** A shaped recipe a mod builds and saves to a consumer: the consumer gets the recipe as 1.20.1 JSON (mods read result.item) and its unlock advancement. */
    @Test
    void aShapedRecipeSavedToAConsumerIsHandedOverAsJson() {
        ShapedRecipeBuilder b = new ShapedRecipeBuilder(RecipeCategory.BUILDING_BLOCKS, Items.OAK_STAIRS, 4);
        b.define('#', Ingredient.of(Items.OAK_PLANKS));
        b.pattern("#  ").pattern("## ").pattern("###");
        RecipeBuilders1201.unlockedBy(b, "has_item", InventoryChangeTrigger.TriggerInstance.hasItems(Items.OAK_PLANKS).triggerInstance());
        List<Object> out = new ArrayList<>();

        RecipeBuilders1201.save(b, out::add, "pack:oak_stairs_copy");

        assertEquals(1, out.size());
        LegacyRecipeResult r = (LegacyRecipeResult) out.get(0);
        assertEquals(ResourceLocation.parse("pack:oak_stairs_copy"), r.getId());
        JsonObject json = r.serializeRecipe();
        assertEquals("minecraft:crafting_shaped", json.get("type").getAsString());
        assertEquals("minecraft:oak_stairs", json.getAsJsonObject("result").get("item").getAsString());
        assertEquals(4, json.getAsJsonObject("result").get("count").getAsInt());
        assertEquals(3, json.getAsJsonArray("pattern").size());
        assertNotNull(r.serializeAdvancement());
        assertTrue(r.getAdvancementId().getPath().startsWith("recipes/building_blocks/"), r.getAdvancementId().toString());
        JsonObject data = new JsonObject();
        r.serializeRecipeData(data);
        assertTrue(!data.has("type") && data.has("key"));
    }

    /** A cooking builder made from a serializer (1.21.1's needs the recipe's factory) makes that serializer's recipe. */
    @Test
    void aCookingBuilderMadeFromASerializerMakesThatRecipe() {
        SimpleCookingRecipeBuilder b = RecipeBuilders1201.newCooking(RecipeCategory.MISC, CookingBookCategory.MISC, Items.CHARCOAL,
                Ingredient.of(Items.OAK_LOG), 0.15f, 100, RecipeSerializer.BLASTING_RECIPE);
        RecipeBuilders1201.unlockedBy(b, "has_log", InventoryChangeTrigger.TriggerInstance.hasItems(Items.OAK_LOG).triggerInstance());
        List<Object> out = new ArrayList<>();

        RecipeBuilders1201.save(b, out::add, ResourceLocation.parse("pack:charcoal_blasting"));

        JsonObject json = ((LegacyRecipeResult) out.get(0)).serializeRecipe();
        assertEquals("minecraft:blasting", json.get("type").getAsString());
        assertEquals(100, json.get("cookingtime").getAsInt());
        assertEquals("minecraft:charcoal", json.get("result").getAsString());
    }

    /** 1.20.1 wrote a stonecutting result as the id with its count beside it. */
    @Test
    void aStonecuttingResultIsTheIdWithItsCountBeside() {
        JsonObject modern = com.google.gson.JsonParser.parseString(
                "{\"type\":\"minecraft:stonecutting\",\"ingredient\":{\"item\":\"minecraft:stone\"},\"result\":{\"id\":\"minecraft:stone_slab\",\"count\":2}}")
                .getAsJsonObject();

        JsonObject legacy = LegacyRecipeResult.legacyShape(modern);

        assertEquals("minecraft:stone_slab", legacy.get("result").getAsString());
        assertEquals(2, legacy.get("count").getAsInt());
        assertEquals("minecraft:stone", legacy.getAsJsonObject("ingredient").get("item").getAsString());
    }
}
