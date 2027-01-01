package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnWoodRecipes1122;

/** The recipe registry holds the game's recipes as in 1.12.2, and what mods do to them there reaches the game. */
class GameRecipes1122Test {
    private static final Registries1122.Reg<IRecipe> RECIPES = Registries1122.RECIPES;
    private static Item swampPlanks;
    private static org.kylebeep.legacyconnector.BoundItemTags tags;
    private final Map<String, IRecipe> touched = new LinkedHashMap<>();

    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
        // the stick's recipe takes the game's planks by their tag, which no unit test loads
        var planks = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getPath().endsWith("_planks")).toList();
        tags = new org.kylebeep.legacyconnector.BoundItemTags(Map.of(net.minecraft.tags.ItemTags.PLANKS.location(), planks));
        swampPlanks = new Item();
        swampPlanks.setRegistryName(new ResourceLocation("gamerecipes", "swamp_planks"));
        OreDictionary.registerOre("plankWood", new ItemStack(swampPlanks));
    }

    @AfterAll
    @SuppressWarnings("unchecked")
    static void forgetThePlanks() throws ReflectiveOperationException {
        tags.close();
        var field = OreDictionary.class.getDeclaredField("idToStack");
        field.setAccessible(true);
        for (var list : (List<NonNullList<ItemStack>>) field.get(null)) list.removeIf(s -> s.getItem() == swampPlanks);
    }

    /** The game's entry of that name, put back after the test. */
    private IRecipe game(String name) {
        IRecipe r = RECIPES.getValue(new ResourceLocation("minecraft", name));
        assertNotNull(r, name);
        assertTrue(GameRecipes1122.isGame(r), name);
        touched.put(name, r);
        return r;
    }

    @AfterEach
    void putBack() {
        touched.forEach((name, r) -> {
            if (RECIPES.getValue(new ResourceLocation("minecraft", name)) == r) return;
            RECIPES.remove(new ResourceLocation("minecraft", name));
            RECIPES.registerVanilla(r);
        });
    }

    private static InventoryCrafting grid(ItemStack... rows) {
        var inv = new InventoryCrafting(null, 3, 3);
        for (int i = 0; i < rows.length; i++) inv.mcc$fill(i, rows[i]);
        return inv;
    }

    /** Two of the item, one above the other. */
    private static InventoryCrafting column(ItemStack stack) {
        return grid(stack, ItemStack.EMPTY, ItemStack.EMPTY, stack.copy());
    }

    private static ItemStack planks(int meta) {
        return new ItemStack(Blocks.PLANKS, 1, meta);
    }

    private static Map<String, Supplier<byte[]>> written() {
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        GameRecipes1122.generate(out);
        return out;
    }

    private static JsonObject json(Supplier<byte[]> bytes) {
        return JsonParser.parseString(new String(bytes.get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void everyRecipeOf1122IsThereUnderItsNameWithItemsOf1122() {
        List<String> wrong = new ArrayList<>();
        int ordinary = 0;
        for (String[] row : GameRecipes1122.names()) {
            String name = row[0].replace("*", "");
            IRecipe r = RECIPES.getValue(new ResourceLocation("minecraft", name));
            if (r == null || !GameRecipes1122.isGame(r)) {
                wrong.add(name + " is missing");
                continue;
            }
            assertEquals(row[0].startsWith("*"), r.isDynamic(), name);
            if (r.isDynamic()) continue;
            ordinary++;
            assertTrue(r.getClass() == ShapedRecipes.class || r.getClass() == ShapelessRecipes.class, name);
            if (!GameRecipes1122.in1122(r.getRecipeOutput())) wrong.add(name + " makes " + r.getRecipeOutput().getItem().getRegistryName());
            for (Ingredient ing : r.getIngredients()) {
                if (ing == Ingredient.EMPTY || ing instanceof OreIngredient) continue;
                for (ItemStack s : ing.getMatchingStacks()) if (!GameRecipes1122.in1122(s)) wrong.add(name + " takes " + s.getItem().getRegistryName());
            }
        }
        assertEquals(List.of(), wrong);
        assertEquals(432, ordinary);
        assertEquals(0, GameRecipes1122.removed());
    }

    @Test
    void ingredientsAreOreNamesWhereForgeMadeThemSo() {
        assertEquals("plankWood", ((OreIngredient) game("stick").getIngredients().get(0)).mcc$ore());
        assertEquals("plankWood", ((OreIngredient) game("chest").getIngredients().get(0)).mcc$ore());
        assertEquals("cobblestone", ((OreIngredient) game("furnace").getIngredients().get(0)).mcc$ore());
        assertEquals("ingotIron", ((OreIngredient) game("bucket").getIngredients().get(0)).mcc$ore());
        assertEquals("dyeRed", ((OreIngredient) game("red_bed_from_white_bed").getIngredients().stream()
                .filter(OreIngredient.class::isInstance).findFirst().orElseThrow()).mcc$ore());
        // Forge left these outputs alone
        for (String name : List.of("fence", "boat", "wooden_door", "oak_stairs", "cookie", "stone_slab", "stonebrick")) {
            for (Ingredient ing : game(name).getIngredients()) assertFalse(ing instanceof OreIngredient, name);
        }
    }

    @Test
    void anOreRegisteredLaterIsListed() {
        String ore = "gameRecipesTestOre";
        var ing = new OreIngredient(ore);
        assertEquals(0, ing.getMatchingStacks().length);
        OreDictionary.registerOre(ore, new ItemStack(Items.APPLE));
        assertEquals(1, ing.getMatchingStacks().length);
        assertTrue(ing.apply(new ItemStack(Items.APPLE)));
        assertFalse(ing.apply(ItemStack.EMPTY));
    }

    @Test
    void ofTheGamesOwnItemsARecipeTakesWhatTheGamesRecipeTakesNow() {
        var stick = game("stick");
        for (int meta = 0; meta < 6; meta++) assertTrue(stick.matches(column(planks(meta)), null), "planks " + meta);
        assertTrue(stick.matches(column(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHERRY_PLANKS))), null));
        assertTrue(stick.matches(column(new ItemStack(swampPlanks)), null), "another mod's planks, by their ore name");
        var button = game("wooden_button");
        assertTrue(button.matches(grid(planks(0)), null));
        assertFalse(button.matches(grid(planks(1)), null), "spruce planks have their own button now");
        assertTrue(button.matches(grid(new ItemStack(swampPlanks)), null));
    }

    @Test
    void aModsRecipeUnderTheNameTakesTheGamesPlace() {
        var stick = game("stick");
        int id = RECIPES.getID(stick);
        var cells = NonNullList.<Ingredient>create();
        for (int i = 0; i < 2; i++) cells.add(Ingredient.fromStacks(new ItemStack(swampPlanks)));
        var own = new ShapedRecipes("", 1, 2, cells, new ItemStack(Items.APPLE, 4));
        own.setRegistryName(new ResourceLocation("gamerecipes", "swamp_stick"));
        RECIPES.register(own);
        try {
            List<IRecipe> replaced = OwnWoodRecipes1122.yieldTo(own, RECIPES);
            assertTrue(replaced.contains(stick));
            for (IRecipe r : replaced) touched.put(r.getRegistryName().getPath(), r);
            IRecipe now = RECIPES.getValue(new ResourceLocation("minecraft", "stick"));
            assertTrue(now instanceof OwnWoodRecipes1122.Yielding);
            assertEquals(id, RECIPES.getID(now));
            // the grid of the mod's planks is the mod's recipe, the game's planks still make sticks
            assertSame(own, CraftingManager.findMatchingRecipe(column(new ItemStack(swampPlanks)), null));
            assertSame(now, CraftingManager.findMatchingRecipe(column(planks(1)), null));

            var file = json(written().get("data/minecraft/recipe/stick.json"));
            assertEquals("legacyconnector:legacy_shaped_1122", file.get("type").getAsString());
            assertEquals("minecraft:stick", file.get("legacy").getAsString());
            assertEquals(2, file.getAsJsonArray("pattern").size());
            assertEquals("minecraft:stick", file.getAsJsonObject("result").get("id").getAsString());
            Map<String, Supplier<byte[]>> others = new LinkedHashMap<>();
            RecipeBridge1122.generate(others);
            assertFalse(others.containsKey("data/minecraft/recipe/stick_code.json"), "not a second time beside it");
        } finally {
            RECIPES.remove(own.getRegistryName());
        }
    }

    @Test
    void aPlainRecipeInTheGamesPlaceIsWrittenUnderThePresentName() {
        game("speckled_melon");
        var cells = NonNullList.<Ingredient>create();
        cells.add(Ingredient.fromStacks(new ItemStack(Items.APPLE)));
        var own = new ShapelessRecipes("", new ItemStack(Items.SPECKLED_MELON), cells);
        own.setRegistryName(new ResourceLocation("minecraft", "speckled_melon"));
        RECIPES.register(own);
        assertSame(own, RECIPES.getValue(new ResourceLocation("minecraft", "speckled_melon")));
        var file = json(written().get("data/minecraft/recipe/glistering_melon_slice.json"));
        assertEquals("minecraft:crafting_shapeless", file.get("type").getAsString());
    }

    @Test
    void aRecipeAModTakesOutLeavesTheGame() {
        game("golden_rail");
        Map<String, Supplier<byte[]>> before = written();
        assertFalse(before.containsKey("data/minecraft/recipe/powered_rail.json"));
        RecipeBridge1122.generate(new LinkedHashMap<>());
        assertFalse(RecipeBridge1122.changedSinceGenerate());
        RECIPES.remove(new ResourceLocation("minecraft", "golden_rail"));
        assertTrue(RecipeBridge1122.changedSinceGenerate());
        assertTrue(json(written().get("data/minecraft/recipe/powered_rail.json")).has("neoforge:conditions"));
        assertNull(RECIPES.getValue(new ResourceLocation("minecraft", "golden_rail")));
    }

    @Test
    void theGamesIngredientInAModsRecipeKeepsTheTag() {
        var cells = NonNullList.<Ingredient>create();
        cells.add(game("stick").getIngredients().get(0));
        var own = new ShapelessRecipes("", new ItemStack(Items.APPLE), cells);
        own.setRegistryName(new ResourceLocation("gamerecipes", "borrowed"));
        RECIPES.register(own);
        try {
            Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
            RecipeBridge1122.generate(out);
            var parts = json(out.get("data/gamerecipes/recipe/borrowed_code.json")).getAsJsonArray("ingredients").get(0).toString();
            assertTrue(parts.contains("\"minecraft:planks\""), parts);
        } finally {
            RECIPES.remove(own.getRegistryName());
        }
    }

    /** 1.12.2 dyed black, blue, brown and white with the ink sac, lapis, cocoa beans and bone meal ({@code dye:0, 4, 3, 15}). */
    @Test
    void theOldDyesColour() {
        Object[][] dyes = {{"black_wool", 0}, {"blue_wool", 4}, {"brown_wool", 3}, {"red_wool", 1}};
        for (Object[] dye : dyes) {
            IRecipe r = RECIPES.getValue(new ResourceLocation("minecraft", (String) dye[0]));
            var grid = grid(new ItemStack(Items.DYE, 1, (Integer) dye[1]), new ItemStack(Blocks.WOOL), ItemStack.EMPTY, ItemStack.EMPTY);
            assertTrue(r.matches(grid, null), (String) dye[0]);
        }
        IRecipe gray = RECIPES.getValue(new ResourceLocation("minecraft", "gray_dye"));
        assertTrue(gray.matches(grid(new ItemStack(Items.DYE, 1, 0), new ItemStack(Items.DYE, 1, 15), ItemStack.EMPTY, ItemStack.EMPTY), null));
        assertFalse(gray.matches(grid(new ItemStack(Items.DYE, 1, 0), new ItemStack(Items.DYE, 1, 0), ItemStack.EMPTY, ItemStack.EMPTY), null));
    }

    /** Fireworks are three recipes now, banner patterns none. */
    @Test
    void aSpecialRecipeOfSeveralNowGoesAsOne() {
        game("fireworks");
        game("banneraddpattern");
        RECIPES.remove(new ResourceLocation("minecraft", "fireworks"));
        RECIPES.remove(new ResourceLocation("minecraft", "banneraddpattern"));
        assertEquals(java.util.Set.of("data/minecraft/recipe/firework_rocket.json", "data/minecraft/recipe/firework_star.json",
                "data/minecraft/recipe/firework_star_fade.json"), written().keySet());
    }

    @Test
    void fireworksAndBooksAreMadeAsIn1122() {
        IRecipe fireworks = game("fireworks");
        var star = grid(new ItemStack(Items.GUNPOWDER), new ItemStack(Items.DYE, 1, 1), new ItemStack(Items.FEATHER), new ItemStack(Items.DIAMOND));
        assertTrue(fireworks.matches(star, null));
        ItemStack made = fireworks.getCraftingResult(star);
        assertSame(Items.FIREWORK_CHARGE, made.getItem());
        var explosion = made.getTagCompound().getCompoundTag("Explosion");
        assertEquals(4, explosion.getByte("Type"));
        assertTrue(explosion.getBoolean("Trail"));
        assertEquals(1, explosion.getIntArray("Colors").length);
        var rocket = grid(new ItemStack(Items.PAPER), new ItemStack(Items.GUNPOWDER), new ItemStack(Items.GUNPOWDER), made);
        assertTrue(fireworks.matches(rocket, null));
        ItemStack three = fireworks.getCraftingResult(rocket);
        assertEquals(3, three.getCount());
        assertEquals(2, three.getTagCompound().getCompoundTag("Fireworks").getByte("Flight"));
        assertFalse(fireworks.matches(grid(new ItemStack(Items.PAPER), new ItemStack(Items.GUNPOWDER), new ItemStack(Items.DIAMOND)), null));

        IRecipe books = game("bookcloning");
        ItemStack written = new ItemStack(Items.WRITTEN_BOOK);
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setInteger("generation", 1);
        written.setTagCompound(tag);
        var copying = grid(written, new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.WRITABLE_BOOK));
        assertTrue(books.matches(copying, null));
        ItemStack copies = books.getCraftingResult(copying);
        assertEquals(2, copies.getCount());
        assertEquals(2, copies.getTagCompound().getInteger("generation"));
        assertSame(Items.WRITTEN_BOOK, books.getRemainingItems(copying).get(0).getItem());
    }

    private static net.minecraft.world.item.crafting.RecipeManager reloaded(net.minecraft.resources.ResourceLocation id, net.minecraft.world.item.Item result) {
        var manager = new net.minecraft.world.item.crafting.RecipeManager(net.minecraft.core.RegistryAccess.EMPTY);
        manager.replaceRecipes(java.util.List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(id, new net.minecraft.world.item.crafting.ShapelessRecipe("",
                net.minecraft.world.item.crafting.CraftingBookCategory.MISC, new net.minecraft.world.item.ItemStack(result), net.minecraft.core.NonNullList.create()))));
        return manager;
    }

    /** The game takes two recipes of one id for equal: a data pack that changed one was not seen after a reload. */
    @Test
    void aReloadedRecipeIsTheNewOne() {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("changing", "one");
        var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("changing", "one");
        var access = net.minecraft.core.RegistryAccess.EMPTY;
        try {
            var first = reloaded(id, net.minecraft.world.item.Items.STICK);
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(first, access);
            var before = (GameRecipe1122) GameRecipe1122.byName(name);
            assertSame(first.byKey(id).orElseThrow(), before.mcc$holder());
            assertSame(before, GameRecipe1122.byName(name), "one view per recipe of a reload");
            var second = reloaded(id, net.minecraft.world.item.Items.BONE);
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(second, access);
            var after = (GameRecipe1122) GameRecipe1122.byName(name);
            assertSame(second.byKey(id).orElseThrow(), after.mcc$holder());
            assertSame(after, GameRecipe1122.byName(name));
        } finally {
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(null, null);
        }
    }

    /** Before the tags of a reload are bound, no recipe with a tag could be told from one a data pack took out. */
    @Test
    void nothingIsGoneBeforeTheTagsAreBound() {
        IRecipe stick = game("stick");
        try {
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(new net.minecraft.world.item.crafting.RecipeManager(net.minecraft.core.RegistryAccess.EMPTY),
                    net.minecraft.core.RegistryAccess.EMPTY);
            assertFalse(GameRecipes1122.gone(stick));
            GameRecipes1122.tagsBound();
            assertTrue(GameRecipes1122.gone(stick));
            // the pattern recipe has no recipe of the game behind it that a data pack could take out: it stays, and a banner with a stripe is made of it
            assertFalse(GameRecipes1122.gone(game("banneraddpattern")));
            ItemStack[] cells = new ItemStack[9];
            java.util.Arrays.fill(cells, ItemStack.EMPTY);
            cells[1] = new ItemStack(Items.BANNER, 1, 15);
            for (int i = 6; i < 9; i++) cells[i] = new ItemStack(Items.DYE, 1, 1);
            ItemStack striped = CraftingManager.findMatchingResult(grid(cells), null);
            assertSame(Items.BANNER, striped.getItem());
            var pattern = striped.getSubCompound("BlockEntityTag").getTagList("Patterns", 10).getCompoundTagAt(0);
            assertEquals("bs 1", pattern.getString("Pattern") + " " + pattern.getInteger("Color"));
        } finally {
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(null, null);
            GameRecipes1122.tagsBound();
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World holding(net.minecraft.resources.ResourceLocation id, net.minecraft.world.item.Item... cells)
            throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of());
        level.recipes = new net.minecraft.world.item.crafting.RecipeManager(net.minecraft.core.RegistryAccess.EMPTY);
        var list = net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();
        for (var cell : cells) list.add(net.minecraft.world.item.crafting.Ingredient.of(cell));
        level.recipes.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(id, new net.minecraft.world.item.crafting.ShapelessRecipe("",
                net.minecraft.world.item.crafting.CraftingBookCategory.MISC, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 4), list))));
        return WorldBridge1122.wrap(level);
    }

    /** 1.12.2 walked the registry: a recipe a mod removes while a world runs is gone at once, whatever the game holds until its data packs load again. */
    @Test
    void aRecipeOfTheGameRemovedLiveCraftsNoMore() throws ReflectiveOperationException {
        IRecipe stick = game("stick");
        var birch = net.minecraft.world.item.Items.BIRCH_PLANKS;
        var world = holding(net.minecraft.resources.ResourceLocation.withDefaultNamespace("stick"), birch, birch);
        assertEquals(4, Crafting1122.modernResult(column(planks(2)), world).getCount());
        RECIPES.remove(stick.getRegistryName());
        assertTrue(Crafting1122.modernResult(column(planks(2)), world).isEmpty());
        assertNull(Crafting1122.modernRemaining(column(planks(2)), world));
        var other = holding(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("another", "stick"), birch, birch);
        assertEquals(4, Crafting1122.modernResult(column(planks(2)), other).getCount(), "a data pack's recipe is no entry of the registry");
    }

    @Test
    void aModsRecipeRemovedLiveCraftsNoMore() throws ReflectiveOperationException {
        var cells = NonNullList.<Ingredient>create();
        cells.add(Ingredient.fromStacks(new ItemStack(Items.BONE)));
        var own = new ShapelessRecipes("", new ItemStack(Items.STICK, 4), cells);
        own.setRegistryName(new ResourceLocation("gamerecipes", "bone_stick"));
        var f = RecipeBridge1122.class.getDeclaredField("craftingIds");
        f.setAccessible(true);
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gamerecipes", "bone_stick_code");
        var world = holding(id, net.minecraft.world.item.Items.BONE);
        RECIPES.register(own);
        f.set(null, Map.of(id, own));
        try {
            assertEquals(4, Crafting1122.modernResult(grid(new ItemStack(Items.BONE)), world).getCount());
            RECIPES.remove(own.getRegistryName());
            assertTrue(Crafting1122.modernResult(grid(new ItemStack(Items.BONE)), world).isEmpty());
        } finally {
            RECIPES.remove(own.getRegistryName());
            f.set(null, Map.of());
        }
    }

    /** Forge's ore ingredient took whatever a mod gave the name, the game's own items too. */
    @Test
    void anItemOfTheGameAModGaveTheOreNameIsTaken() {
        var ing = game("bucket").getIngredients().get(0);
        var bone = new ItemStack(Items.BONE);
        assertFalse(ing.apply(bone));
        OreDictionary.registerOre("ingotIron", bone);
        try {
            assertTrue(ing.apply(bone));
            // Forge's own list does not widen a recipe that names one wood today
            assertFalse(OreDictionary.mcc$addedByMod("plankWood", planks(2)));
        } finally {
            OreDictionary.mcc$get$stackToId().remove(Item.getIdFromItem(Items.BONE) | 1 << 16);
        }
        assertFalse(ing.apply(bone));
    }
}
