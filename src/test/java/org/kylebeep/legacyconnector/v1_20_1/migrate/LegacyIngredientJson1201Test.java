package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1 ingredient JSON a hosted mod's serializer reads at run time (ATM8 1.19.2 recipe parse errors). */
class LegacyIngredientJson1201Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack withTag(ItemStack stack, String key, int value) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(key, value);
        ItemStackNbt.setTag(stack, tag);
        return stack;
    }

    /** Tinkers' Construct's stone (1.16.5): Forge read an array inside an ingredient array as more alternatives. */
    @Test
    void anArrayInsideAnIngredientArrayIsMoreAlternatives() {
        String json = "[{\"item\":\"minecraft:stone\"},[{\"item\":\"minecraft:blackstone\"},[{\"item\":\"minecraft:polished_blackstone\"}]]]";
        for (Ingredient ingredient : new Ingredient[] {MiscCompat.ingredientFromJson(JsonParser.parseString(json)),
                MiddleCompat.ingredientFromJson(JsonParser.parseString(json), false)}) {
            assertTrue(ingredient.test(new ItemStack(Items.STONE)));
            assertTrue(ingredient.test(new ItemStack(Items.BLACKSTONE)));
            assertTrue(ingredient.test(new ItemStack(Items.POLISHED_BLACKSTONE)));
            assertFalse(ingredient.test(new ItemStack(Items.STICK)));
        }
        var plain = JsonParser.parseString("[{\"item\":\"minecraft:stone\"}]");
        assertSame(plain, MiscCompat.oneArray(plain));
    }

    /** Forge's default ingredient type written out, as a mod builds it in code ({@code CraftingHelper.getIngredient} read the type or this default). */
    @Test
    void theVanillaTypeNamedInTheJsonIsThePlainIngredient() {
        for (String type : List.of("minecraft:item", "item")) {
            String stone = "{\"type\":\"" + type + "\",\"item\":\"minecraft:stone\"}";
            for (String json : List.of(stone, "[" + stone + ",{\"item\":\"minecraft:stick\"}]")) {
                var given = JsonParser.parseString(json);
                for (Ingredient ingredient : new Ingredient[] {MiscCompat.ingredientFromJson(given), MiddleCompat.ingredientFromJson(given, false),
                        legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(given, false)}) {
                    assertTrue(ingredient.test(new ItemStack(Items.STONE)), json);
                    assertFalse(ingredient.test(new ItemStack(Items.APPLE)), json);
                }
                assertEquals(JsonParser.parseString(json), given, "the caller's JSON is not changed");
            }
        }
        // a type of another name is still the codec's to refuse, and JSON without the vanilla type is passed on as it is
        assertThrows(RuntimeException.class, () -> MiscCompat.ingredientFromJson(JsonParser.parseString("{\"type\":\"minecraft:other\",\"item\":\"minecraft:stone\"}")));
        var plain = JsonParser.parseString("[{\"item\":\"minecraft:stone\"}]");
        assertSame(plain, MiscCompat.withoutVanillaType(plain));
        // the parts of NeoForge's own types (which a game without mods has not registered)
        String parts = "{\"type\":\"neoforge:difference\",\"base\":{\"type\":\"neoforge:compound\",\"children\":[{%1$s\"item\":\"a:b\"}]},\"subtracted\":{%1$s\"tag\":\"c:d\"}}";
        assertEquals(JsonParser.parseString(parts.formatted("")), MiscCompat.withoutVanillaType(JsonParser.parseString(parts.formatted("\"type\":\"minecraft:item\","))));
    }

    @Test
    void forgeNbtIngredientIsAComponentIngredient() {
        // the data converter's id mapping writes forge:nbt as neoforge:nbt in the original JSON a hosted serializer reads
        Ingredient ingredient = MiscCompat.ingredientFromJson(JsonParser.parseString(
                "{\"type\":\"neoforge:nbt\",\"item\":\"minecraft:stick\",\"nbt\":{\"Kind\":3}}"));
        assertTrue(ingredient.isCustom());
        assertTrue(ingredient.test(withTag(new ItemStack(Items.STICK), "Kind", 3)));
        assertFalse(ingredient.test(withTag(new ItemStack(Items.STICK), "Kind", 4)));
        assertFalse(ingredient.test(new ItemStack(Items.STICK)));
        assertFalse(ingredient.test(withTag(new ItemStack(Items.APPLE), "Kind", 3)));
    }

    @Test
    void partialNbtIngredientWithSeveralItemsAndSnbtText() {
        Ingredient ingredient = MiscCompat.legacyNbtIngredient(JsonParser.parseString(
                "{\"type\":\"forge:partial_nbt\",\"items\":[\"minecraft:stick\",\"minecraft:apple\"],\"nbt\":\"{Kind:3}\"}"));
        assertTrue(ingredient.test(withTag(new ItemStack(Items.APPLE), "Kind", 3)));
        assertTrue(ingredient.test(withTag(new ItemStack(Items.STICK), "Kind", 3)));
        assertFalse(ingredient.test(new ItemStack(Items.APPLE)));
    }

    @Test
    void otherIngredientsAreNoNbtIngredient() {
        assertNull(MiscCompat.legacyNbtIngredient(JsonParser.parseString("{\"item\":\"minecraft:stick\"}")));
        assertNull(MiscCompat.legacyNbtIngredient(JsonParser.parseString("{\"type\":\"neoforge:components\",\"items\":\"minecraft:stick\"}")));
        assertThrows(com.google.gson.JsonSyntaxException.class, () -> MiscCompat.legacyNbtIngredient(JsonParser.parseString(
                "{\"type\":\"forge:nbt\",\"item\":\"nomod:nothing\",\"nbt\":{}}")));
    }

    /** A 1.20.1 ingredient class that extends Ingredient directly and inherits test, getItems and isSimple. */
    static final class Direct extends Ingredient {
        Direct() {
            super(Stream.empty());
        }
    }

    /** One that overrides test and calls super.test for anything else. */
    static final class SuperCalling extends Ingredient {
        SuperCalling() {
            super(Stream.empty());
        }

        @Override
        public boolean test(ItemStack stack) {
            return stack != null && stack.is(Items.STICK) || super.test(stack);
        }
    }

    @Test
    void directIngredientSubclassBecomesCustomWithoutRecursion() {
        Direct direct = new Direct();
        assertFalse(direct.isCustom());
        var bridge = AbstractIngredient.Bridge.adopt(direct, null);
        // a custom ingredient now: NeoForge's map codec no longer rejects it as an empty vanilla ingredient
        assertTrue(direct.isCustom());
        assertFalse(direct.isEmpty());
        assertSame(bridge, direct.getCustomIngredient());
        assertSame(direct, bridge.toVanilla());
        // inherited methods come back to the bridge once and answer the 1.20.1 base behaviour
        assertEquals(0, direct.getItems().length);
        assertTrue(direct.isSimple());
        assertFalse(direct.test(new ItemStack(Items.STICK)));
        assertTrue(direct.test(ItemStack.EMPTY));

        SuperCalling calling = new SuperCalling();
        AbstractIngredient.Bridge.adopt(calling, null);
        assertTrue(calling.test(new ItemStack(Items.STICK)));
        assertFalse(calling.test(new ItemStack(Items.APPLE)));
        assertTrue(calling.getCustomIngredient().test(new ItemStack(Items.STICK)));
    }

    @Test
    void plainIngredientIsNotAdopted() {
        Ingredient plain = Ingredient.of(Items.STICK);
        AbstractIngredient.Bridge.adopt(plain, null);
        assertFalse(plain.isCustom());
    }

    @Test
    void modernFormOfAWrappedVanillaRecipe() {
        JsonObject shaped = JsonParser.parseString("{\"type\":\"m:wrapper\",\"pattern\":[\"#\"],\"key\":{\"#\":{\"item\":\"minecraft:stick\"}},"
                + "\"result\":{\"item\":\"minecraft:apple\",\"count\":2}}").getAsJsonObject();
        JsonObject modern = RecipeCompat.modernForm(net.minecraft.world.item.crafting.RecipeSerializer.SHAPED_RECIPE, shaped);
        assertEquals("minecraft:apple", modern.getAsJsonObject("result").get("id").getAsString());
        assertFalse(modern.has("template"));
        assertTrue(shaped.getAsJsonObject("result").has("item")); // the caller's JSON is not changed

        JsonObject upgrade = JsonParser.parseString("{\"base\":{\"item\":\"minecraft:stick\"},\"addition\":{\"item\":\"minecraft:apple\"},"
                + "\"result\":{\"item\":\"minecraft:apple\"}}").getAsJsonObject();
        JsonObject smithing = RecipeCompat.modernForm(net.minecraft.world.item.crafting.RecipeSerializer.SMITHING_TRANSFORM, upgrade);
        assertTrue(smithing.get("template").isJsonArray());
        assertFalse(upgrade.has("template"));
    }

    @Test
    void legacyResultReadsNbtWrittenAsAnObject() {
        JsonObject recipe = JsonParser.parseString("{\"result\":{\"item\":\"minecraft:stick\",\"nbt\":{\"Kind\":3}}}").getAsJsonObject();
        JsonObject result = RecipeSerializerCompat.legacyResult(recipe).getAsJsonObject("result");
        assertEquals("minecraft:stick", result.get("id").getAsString());
        assertEquals("{Kind:3}", result.getAsJsonObject("components").get("minecraft:custom_data").getAsString());
    }
}
