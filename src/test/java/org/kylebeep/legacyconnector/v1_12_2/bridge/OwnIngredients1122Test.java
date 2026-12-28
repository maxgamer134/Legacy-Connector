package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CompoundIngredient;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IngredientNBT;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.OwnIngredient;
import testmod1122.OwnIngredients1122;

/** What a recipe's data pack ingredient takes is what the legacy ingredient took: every part of a mixed one, and a mod's own rule. */
class OwnIngredients1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static NonNullList<Ingredient> slots(Ingredient... in) {
        NonNullList<Ingredient> out = NonNullList.create();
        for (Ingredient i : in) out.add(i);
        return out;
    }

    /** The data pack recipe of a registered legacy recipe. */
    private static JsonObject written(String name, IRecipe recipe) {
        recipe.setRegistryName(new ResourceLocation("owningredients", name));
        Registries1122.RECIPES.register(recipe);
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        RecipeBridge1122.generate(out);
        var bytes = out.get("data/owningredients/recipe/" + name + "_code.json");
        return bytes == null ? null : JsonParser.parseString(new String(bytes.get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static ItemStack result() {
        return new ItemStack(Items.DIAMOND);
    }

    private static ItemStack tiered() {
        var stack = new ItemStack(Items.DIAMOND);
        stack.setTagInfo("tier", new NBTTagInt(2));
        return stack;
    }

    @Test
    void aMixedIngredientKeepsEachPart() {
        var mixed = new CompoundIngredient(List.of(new OreIngredient("stickWood"), Ingredient.fromStacks(new ItemStack(Items.APPLE))));
        var json = written("mixed", new ShapelessRecipes("", result(), slots(mixed))).getAsJsonArray("ingredients").get(0).getAsJsonArray();
        assertEquals(2, json.size());
        assertTrue(json.get(0).getAsJsonObject().has("tag"));
        assertEquals("minecraft:apple", json.get(1).getAsJsonObject().get("item").getAsString());
    }

    /** The component ingredient of a stack with NBT is written by hand: its type is registered by NeoForge's mod, which no unit test loads. */
    @Test
    void aPartWithNbtKeepsItsNbt() {
        var tiered = JsonParser.parseString("{\"type\":\"neoforge:components\",\"items\":\"minecraft:diamond\"}");
        var two = JsonParser.parseString("[{\"item\":\"minecraft:apple\"},{\"tag\":\"c:rods/wooden\"}]");
        var json = RecipeBridge1122.compound(java.util.Arrays.asList(tiered, null, two)).getAsJsonObject();
        assertEquals("neoforge:compound", json.get("type").getAsString());
        var parts = json.getAsJsonArray("children");
        assertEquals(3, parts.size());
        assertEquals(tiered, parts.get(0));
        assertEquals("minecraft:apple", parts.get(1).getAsJsonObject().get("item").getAsString());
        assertEquals(json, RecipeBridge1122.compound(List.of(json, tiered)), "a compound in a compound is one list, each part once");
        assertEquals(two, RecipeBridge1122.compound(List.of(two)), "plain parts stay the game's own list");
    }

    @Test
    void aModsRuleIsAsked() {
        var named = new OwnIngredients1122.Named();
        var recipe = new ShapedRecipes("", 3, 1, slots(Ingredient.fromStacks(new ItemStack(Items.APPLE)), named, named), result());
        var json = written("named", recipe);
        assertEquals("ABB", json.getAsJsonArray("pattern").get(0).getAsString());
        var own = json.getAsJsonObject("key").getAsJsonObject("B");
        assertEquals("legacyconnector:legacy_ingredient", own.get("type").getAsString());
        var ingredient = OwnIngredient.CODEC.codec().parse(JsonOps.INSTANCE, own).getOrThrow();
        assertEquals(1, ingredient.slot());
        var stick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        assertFalse(ingredient.test(stick));
        assertFalse(ingredient.test(net.minecraft.world.item.ItemStack.EMPTY));
        stick.set(DataComponents.CUSTOM_NAME, Component.literal("Rod"));
        assertTrue(ingredient.test(stick));
    }

    @Test
    void aModsPartOfAMixedOneIsAskedToo() {
        var mixed = new CompoundIngredient(List.of(new OwnIngredients1122.Named(), Ingredient.fromStacks(new ItemStack(Items.APPLE))));
        var json = written("namedpart", new ShapelessRecipes("", result(), slots(mixed))).getAsJsonArray("ingredients").get(0).getAsJsonObject();
        var parts = json.getAsJsonArray("children");
        assertEquals("{\"item\":\"minecraft:apple\"}", parts.get(1).toString());
        var ingredient = OwnIngredient.CODEC.codec().parse(JsonOps.INSTANCE, parts.get(0)).getOrThrow();
        assertEquals(0, ingredient.part());
        var stick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        assertFalse(ingredient.test(stick));
        stick.set(DataComponents.CUSTOM_NAME, Component.literal("Rod"));
        assertTrue(ingredient.test(stick));
    }

    /** Forge's IngredientNBT.apply: the item, the metadata and a tag equal to the asked one, not one that merely holds it. */
    @Test
    void aStackWithNbtIsAskedForExactly() {
        var json = written("exact", new ShapelessRecipes("", result(), slots(new IngredientNBT(tiered())))).getAsJsonArray("ingredients").get(0);
        var ingredient = OwnIngredient.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(ingredient.test(Stacks1122.toModern(tiered())));
        assertTrue(ingredient.items().allMatch(ingredient::test), "what recipe viewers show is accepted");
        assertEquals(1, ingredient.items().count());
        var more = tiered();
        more.setTagInfo("owner", new NBTTagInt(1));
        assertFalse(ingredient.test(Stacks1122.toModern(more)));
        assertFalse(ingredient.test(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND)));
    }

    /** A potion brewed in the modern game reads as the tag a mod asks for. */
    @Test
    void aPotionIsTakenByItsTag() {
        var asked = new ItemStack(Items.POTIONITEM);
        asked.setTagInfo("Potion", new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString("minecraft:strength"));
        var json = written("potion", new ShapelessRecipes("", result(), slots(new IngredientNBT(asked)))).getAsJsonArray("ingredients").get(0);
        var ingredient = OwnIngredient.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(ingredient.test(net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.STRENGTH)));
        assertFalse(ingredient.test(net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.LONG_STRENGTH)));
    }

    /** The share tag is what the item sends to clients: a part the item keeps to itself does not count. */
    @Test
    void onlyTheShareTagCounts() {
        var item = new legacyconnector.v1_12_2.net.minecraft.item.Item() {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getNBTShareTag(ItemStack stack) {
                return null;
            }
        };
        var tagged = new ItemStack(item);
        tagged.setTagInfo("private", new NBTTagInt(1));
        assertTrue(new IngredientNBT(new ItemStack(item)).apply(tagged));
        assertFalse(ItemStack.areItemStackTagsEqual(new ItemStack(item), tagged));
    }

    /** 1.12.2 counted the items of a shapeless recipe whose ingredients are all simple and never asked {@code apply}. */
    @Test
    void aSimpleShapelessRecipeCountsItems() {
        var tagged = new OwnIngredients1122.Tagged(new ItemStack(Items.APPLE));
        assertTrue(tagged.isSimple());
        var json = written("simple", new ShapelessRecipes("", result(), slots(tagged))).getAsJsonArray("ingredients").get(0).getAsJsonObject();
        assertEquals("{\"item\":\"minecraft:apple\"}", json.toString());
        var asked = written("notsimple", new ShapelessRecipes("", result(), slots(tagged, new IngredientNBT(tiered())))).getAsJsonArray("ingredients").get(0).getAsJsonObject();
        assertEquals("legacyconnector:legacy_ingredient", asked.get("type").getAsString());
    }

    @Test
    void simpleAsInTheOriginal() {
        assertTrue(Ingredient.EMPTY.isSimple());
        assertTrue(new OreIngredient("nothingIsRegisteredHere").isSimple());
        assertFalse(new OwnIngredients1122.Named().isSimple());
        assertFalse(Ingredient.fromStacks(new ItemStack(Items.IRON_SWORD)).isSimple());
        assertFalse(RecipeBridge1122.ownMatching(new OwnIngredients1122.Plain(new ItemStack(Items.APPLE))));
    }
}
