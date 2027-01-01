package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemSnow;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which kinds of an item an ingredient takes: one item by {@code fromItem} all of them, several by {@code fromItems} the plain one of each. */
class KindsOfAnIngredient1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static final JsonContext CONTEXT = new JsonContext("testmod");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static ItemStack dye(int kind) {
        return new ItemStack(Items.DYE, 1, kind);
    }

    private static JsonElement written(String name, Ingredient ingredient) {
        NonNullList<Ingredient> slots = NonNullList.create();
        slots.add(ingredient);
        var recipe = new ShapelessRecipes("", new ItemStack(Items.DIAMOND), slots);
        recipe.setRegistryName(new ResourceLocation("kindsofaningredient", name));
        Registries1122.RECIPES.register(recipe);
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        RecipeBridge1122.generate(out);
        return json(new String(out.get("data/kindsofaningredient/recipe/" + name + "_code.json").get(), StandardCharsets.UTF_8)).getAsJsonArray("ingredients").get(0);
    }

    @Test
    void severalItemsStandForTheirPlainKind() {
        var plain = Ingredient.fromItems(Items.DYE, Items.APPLE);
        assertTrue(plain.apply(dye(0)));
        assertTrue(plain.apply(new ItemStack(Items.APPLE)));
        assertFalse(plain.apply(dye(4)));
        assertEquals(List.of(0, 0), Arrays.stream(plain.getMatchingStacks()).map(ItemStack::getMetadata).toList());
        assertFalse(Ingredient.fromItems(Items.DYE).apply(dye(4)), "one item given this way too");
        assertTrue(Ingredient.fromItem(Items.DYE).apply(dye(4)));
    }

    @Test
    void aRecipeAsksForThoseKinds() {
        assertEquals("{\"item\":\"minecraft:ink_sac\"}", written("plain", Ingredient.fromItems(Items.DYE)).toString());
        var all = written("all", Ingredient.fromItem(Items.DYE)).toString();
        assertTrue(all.contains("minecraft:ink_sac") && all.contains("minecraft:lapis_lazuli"), all);
    }

    @Test
    void nothingButEmptyStacksIsTheEmptyIngredient() {
        assertSame(Ingredient.EMPTY, Ingredient.fromStacks(ItemStack.EMPTY, ItemStack.EMPTY));
        var some = Ingredient.fromStacks(ItemStack.EMPTY, new ItemStack(Items.APPLE));
        assertEquals(1, some.getMatchingStacks().length);
        assertSame(Items.APPLE, some.getMatchingStacks()[0].getItem());
    }

    @Test
    void aWildcardIsWhatTheItemListsForTheSearchTab() {
        assertEquals(16, Ingredient.fromItem(Items.DYE).getMatchingStacks().length);
        var hidden = Ingredient.fromItem(new Item());
        assertEquals(0, hidden.getMatchingStacks().length, "an item without a creative tab lists nothing");
        assertFalse(hidden.isSimple());
    }

    @Test
    void anOreNamesWildcardIsPackedAsEveryKind() {
        OreDictionary.registerOre("testKindsOfAnIngredient", new ItemStack(Items.DYE, 1, OreDictionary.WILDCARD_VALUE));
        var packed = new OreIngredient("testKindsOfAnIngredient").getValidItemStacksPacked();
        assertEquals(16, packed.size());
        assertEquals(Ingredient.fromItem(Items.DYE).getValidItemStacksPacked(), packed);
    }

    @Test
    void theDataOfARecipeFile() {
        assertEquals(32767, CraftingHelper.getItemStackBasic(json("{'item':'minecraft:dye','data':32767}"), CONTEXT).mcc$rawDamage());
        assertTrue(CraftingHelper.getIngredient(json("{'item':'minecraft:dye','data':32767}"), CONTEXT).apply(dye(4)));
        assertFalse(CraftingHelper.getIngredient(json("{'item':'minecraft:dye','data':0}"), CONTEXT).apply(dye(4)));
        var missing = assertThrows(JsonParseException.class, () -> CraftingHelper.getIngredient(json("{'item':'minecraft:dye'}"), CONTEXT));
        assertEquals("Missing data for item 'minecraft:dye'", missing.getMessage());
        assertThrows(JsonParseException.class, () -> CraftingHelper.getItemStack(json("{'item':'minecraft:dye'}"), CONTEXT));
    }

    @Test
    void theCountIsTheResultsAlone() {
        assertEquals(1, CraftingHelper.getItemStackBasic(json("{'item':'minecraft:apple','count':3}"), CONTEXT).getCount());
        assertEquals(3, CraftingHelper.getItemStack(json("{'item':'minecraft:apple','count':3}"), CONTEXT).getCount());
    }

    /** Neither has subtypes in 1.12.2, so a recipe names no data for them. The bucket says here that it has. */
    @Test
    void whatNeedsNoData() throws Exception {
        var ours = CraftingHelper.class.getDeclaredMethod("mcc$subtypesOfOurs", Item.class);
        ours.setAccessible(true);
        assertEquals(true, ours.invoke(null, new UniversalBucket()));
        assertEquals(false, ours.invoke(null, Items.DYE));
        assertFalse(new ItemSnow(Blocks.SNOW_LAYER).getHasSubtypes());
    }

    @Test
    void aStackGivenToForgeIsCopied() {
        var stack = new ItemStack(Items.APPLE);
        var ingredient = CraftingHelper.getIngredient(stack);
        stack.setCount(0);
        assertTrue(ingredient.apply(new ItemStack(Items.APPLE)));
    }
}
