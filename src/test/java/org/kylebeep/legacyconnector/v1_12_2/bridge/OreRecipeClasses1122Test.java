package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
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
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IShapedRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112;

/** Forge's ore recipes are no subclasses of the game's recipes, and each way to make a recipe makes the class it made: mods choose recipes by class. */
class OreRecipeClasses1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static final Object[] NINE = {"III", "III", "III", 'I', "ingotIron"};

    private static ItemStack result() {
        return new ItemStack(Items.DIAMOND);
    }

    private static ResourceLocation name(String path) {
        return new ResourceLocation("orerecipeclasses", path);
    }

    private static IRecipe parsed(String type) {
        String body = type.endsWith("shaped") ? "'pattern':['##','# '],'key':{'#':{'item':'minecraft:stick'}}" : "'ingredients':[{'item':'minecraft:stick'}]";
        return CraftingHelper.getRecipe(JsonParser.parseString(("{'type':'" + type + "'," + body + ",'result':{'item':'minecraft:apple'}}").replace('\'', '"')).getAsJsonObject(),
                new JsonContext("orerecipeclasses"));
    }

    @Test
    void forgesClassesStandBesideTheGames() {
        assertSame(IForgeRegistryEntry.Impl.class, ShapedOreRecipe.class.getSuperclass());
        assertSame(IForgeRegistryEntry.Impl.class, ShapelessOreRecipe.class.getSuperclass());
        assertTrue(IShapedRecipe.class.isAssignableFrom(ShapedOreRecipe.class));
        assertFalse(IShapedRecipe.class.isAssignableFrom(ShapelessOreRecipe.class));
        assertEquals(List.of("output", "input", "group", "isSimple"),
                Arrays.stream(ShapelessOreRecipe.class.getDeclaredFields()).map(java.lang.reflect.Field::getName).toList());
    }

    @Test
    void aFileOfTheGamesTypeMakesTheGamesClass() {
        assertSame(ShapedRecipes.class, parsed("minecraft:crafting_shaped").getClass());
        assertSame(ShapelessRecipes.class, parsed("minecraft:crafting_shapeless").getClass());
        assertSame(ShapedOreRecipe.class, parsed("forge:ore_shaped").getClass());
        assertSame(ShapelessOreRecipe.class, parsed("forge:ore_shapeless").getClass());
        var shaped = (ShapedRecipes) parsed("minecraft:crafting_shaped");
        assertEquals(2, shaped.recipeWidth);
        assertEquals(4, shaped.recipeItems.size());
        assertSame(Items.APPLE, shaped.getRecipeOutput().getItem());
    }

    @Test
    void theRegistrysHelpersMakeTheGamesClass() {
        GameRegistry.addShapedRecipe(name("helper"), null, result(), NINE);
        assertSame(ShapedRecipes.class, Registries1122.RECIPES.getValue(name("helper")).getClass());
        // up to 1.11.2 the same through CraftingManager
        assertSame(ShapedRecipes.class, Redirects1112.addShapedRecipe(result(), NINE).getClass());
        var answered = Redirects1112.addRecipeShaped(null, result(), NINE);
        assertNotNull(answered);
        assertTrue(Registries1122.RECIPES.containsValue(answered));
        List<IRecipe> before = new ArrayList<>(Registries1122.RECIPES.getValuesCollection());
        Redirects1112.addShapelessRecipe0(result(), new Object[] {new ItemStack(Items.STICK), Items.APPLE});
        var added = new ArrayList<>(Registries1122.RECIPES.getValuesCollection());
        added.removeAll(before);
        assertEquals(1, added.size());
        assertSame(ShapelessRecipes.class, added.get(0).getClass());
        assertEquals(2, added.get(0).getIngredients().size());
    }

    /** PneumaticCraft's loop: each of the game's shaped recipes of nine equal inputs becomes a pressure chamber recipe. */
    private static int chamberRecipes(List<IRecipe> recipes) {
        int made = 0;
        for (IRecipe recipe : recipes) {
            if (!(recipe instanceof ShapedRecipes)) continue;
            var in = recipe.getIngredients();
            ItemStack first = in.get(0).getMatchingStacks()[0];
            if (first.isEmpty() || in.size() < 9) continue;
            boolean same = true;
            for (int i = 0; i < 9 && same; i++) same = in.get(i).getMatchingStacks()[0].isItemEqual(first);
            if (same) made++;
        }
        return made;
    }

    /** Thermal Expansion's: the ingredients of the game's shaped and shapeless recipes, read from their fields. */
    private static int factorizerRecipes(List<IRecipe> recipes) {
        int made = 0;
        for (IRecipe recipe : recipes) {
            List<Ingredient> in = recipe instanceof ShapedRecipes s ? s.recipeItems : recipe instanceof ShapelessRecipes s ? s.recipeItems : List.of();
            if (in.size() == 9) made++;
        }
        return made;
    }

    @Test
    void modsLoopsFindNoOreRecipeAmongTheGames() {
        Object[] ingots = {"III", "III", "III", 'I', new ItemStack(Items.IRON_INGOT)};
        Object[] nine = new Object[9];
        Arrays.fill(nine, new ItemStack(Items.IRON_INGOT));
        List<IRecipe> ore = List.of(new ShapedOreRecipe((legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) null, result(), ingots), new ShapelessOreRecipe(null, result(), nine));
        assertEquals(0, chamberRecipes(ore));
        assertEquals(0, factorizerRecipes(ore));
        GameRegistry.addShapedRecipe(name("games"), null, result(), ingots);
        List<IRecipe> games = List.of(Registries1122.RECIPES.getValue(name("games")));
        assertEquals(1, chamberRecipes(games));
        assertEquals(1, factorizerRecipes(games));
    }

    /** The data pack recipe of a registered legacy recipe. */
    private static JsonObject written(String path, IRecipe recipe) {
        recipe.setRegistryName(name(path));
        Registries1122.RECIPES.register(recipe);
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        RecipeBridge1122.generate(out);
        var bytes = out.get("data/orerecipeclasses/recipe/" + path + "_code.json");
        assertNotNull(bytes, path);
        return JsonParser.parseString(new String(bytes.get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** A mod's own ore recipe class with its own result. */
    public static class Upgrade extends ShapelessOreRecipe {
        public Upgrade(ItemStack result, Object... recipe) {
            super((ResourceLocation) null, result, recipe);
        }

        @Override
        public ItemStack getCraftingResult(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv) {
            return super.getCraftingResult(inv);
        }
    }

    @Test
    void anOreRecipeIsStillCraftedAsBefore() {
        var shaped = written("shaped", new ShapedOreRecipe((legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) null, result(), "II ", " S ", 'I', "ingotIron", 'S', Items.STICK));
        assertEquals("minecraft:crafting_shaped", shaped.get("type").getAsString());
        assertEquals("[\"AA \",\" B \"]", shaped.getAsJsonArray("pattern").toString());
        assertTrue(shaped.getAsJsonObject("key").getAsJsonObject("A").has("tag"));
        var shapeless = written("shapeless", new ShapelessOreRecipe((legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) null, result(), "ingotIron", Items.STICK));
        assertEquals("minecraft:crafting_shapeless", shapeless.get("type").getAsString());
        assertEquals(2, shapeless.getAsJsonArray("ingredients").size());
        var own = written("own", new Upgrade(result(), "ingotIron", Items.STICK));
        assertEquals("legacyconnector:legacy_shapeless_1122", own.get("type").getAsString());
        assertEquals("orerecipeclasses:own", own.get("legacy").getAsString());
    }

    @Test
    void theResultIsACopyAndTheSizesAreThePatterns() {
        ItemStack given = result();
        var shaped = new ShapedOreRecipe(name("group"), given, "II", 'I', Items.STICK);
        given.setCount(5);
        assertEquals(1, shaped.getRecipeOutput().getCount());
        assertEquals("orerecipeclasses:group", shaped.getGroup());
        assertEquals(2, shaped.getRecipeWidth());
        assertEquals(1, shaped.getRecipeHeight());
        assertEquals(2, shaped.getRecipeSize());
        assertTrue(shaped.canFit(2, 1));
        assertFalse(shaped.canFit(1, 2));
        var shapeless = new ShapelessOreRecipe((legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) null, result(), Items.STICK, Items.STICK, Items.STICK);
        assertEquals("", shapeless.getGroup());
        assertTrue(shapeless.canFit(3, 1));
        assertFalse(shapeless.canFit(2, 1));
    }
}
