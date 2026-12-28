package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.api.LegacyVersion;

/** The game's own recipe manager with vanilla items standing for the mods' ones. */
class SameGridRecipesTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Optional<LegacyVersion> version(String namespace) {
        return switch (namespace) {
            case "old" -> Optional.of(LegacyVersion.V1_7_10);
            case "middle" -> Optional.of(LegacyVersion.V1_12_2);
            case "inplace" -> Optional.of(LegacyVersion.V1_20_1);
            default -> Optional.empty();
        };
    }

    private static RecipeHolder<?> square(String id, Item result, int count, Item... taken) {
        var pattern = ShapedRecipePattern.of(Map.of('#', Ingredient.of(taken)), "##", "##");
        return new RecipeHolder<>(Identifier.parse(id), new ShapedRecipe("", CraftingBookCategory.MISC, pattern, new ItemStack(result, count)));
    }

    private static RecipeHolder<?> loose(String id, Item result, int count, Item... taken) {
        NonNullList<Ingredient> list = NonNullList.create();
        for (Item i : taken) list.add(Ingredient.of(i));
        return new RecipeHolder<>(Identifier.parse(id), new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(result, count), list));
    }

    private static RecipeManager manager(RecipeHolder<?>... recipes) {
        RecipeManager m = new RecipeManager(RegistryAccess.EMPTY);
        m.replaceRecipes(List.of(recipes));
        SameGridRecipes.apply(m, SameGridRecipesTest::version);
        return m;
    }

    private static ItemStack craft(RecipeManager m, int w, int h, Item... grid) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Item i : grid) stacks.add(new ItemStack(i));
        var input = CraftingInput.of(w, h, stacks);
        return m.getRecipeFor(RecipeType.CRAFTING, input, null).map(r -> r.value().assemble(input, RegistryAccess.EMPTY)).orElse(ItemStack.EMPTY);
    }

    private static boolean made(ItemStack stack, Item item, int count) {
        return stack.is(item) && stack.getCount() == count;
    }

    @Test
    void theItemsOfTheOldGames() {
        for (Item i : List.of(Items.OAK_PLANKS, Items.DARK_OAK_PLANKS, Items.IRON_INGOT, Items.RED_WOOL, Items.STONE_BRICKS, Items.STICK, Items.LAPIS_LAZULI, Items.COOKED_SALMON, Items.SMOOTH_STONE_SLAB)) {
            assertTrue(OldItems.of1710().contains(i), i.toString());
            assertTrue(OldItems.of1122().contains(i), i.toString());
        }
        for (Item i : List.of(Items.PRISMARINE, Items.IRON_NUGGET, Items.PURPUR_BLOCK, Items.MUTTON, Items.RED_CONCRETE, Items.GRANITE)) {
            assertFalse(OldItems.of1710().contains(i), i.toString());
            assertTrue(OldItems.of1122().contains(i), i.toString());
        }
        for (Item i : List.of(Items.CRIMSON_PLANKS, Items.DEEPSLATE, Items.RAW_IRON, Items.COPPER_INGOT, Items.STRIPPED_OAK_LOG)) {
            assertFalse(OldItems.of1710().contains(i), i.toString());
            assertFalse(OldItems.of1122().contains(i), i.toString());
        }
    }

    /** A name of the list that is no item would be skipped without a word. */
    @Test
    void everyNameOfTheListIsAnItem() throws Exception {
        try (var in = OldItems.class.getResourceAsStream("/legacyconnector/old-items.tsv")) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#")).toList()) {
                String[] cols = line.split("\t");
                assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(cols[0])), line);
                assertTrue(cols[1].equals("1.7.10") || cols[1].equals("1.12.2"), line);
            }
        }
    }

    @Test
    void vanillasOldRecipeStaysInFrontAndTheModsItemIsMadeFromIt() {
        for (boolean modFirst : new boolean[] {true, false}) {
            var mod = square("old:shaped/x", Items.SPONGE, 1, Items.STICK);
            var vanilla = square("minecraft:torch_block", Items.TORCH, 4, Items.STICK);
            RecipeManager m = modFirst ? manager(mod, vanilla) : manager(vanilla, mod);
            assertTrue(made(craft(m, 2, 2, Items.STICK, Items.STICK, Items.STICK, Items.STICK), Items.TORCH, 4));
            // four torches of the grid stand for the one sponge
            assertTrue(made(craft(m, 2, 2, Items.TORCH, Items.TORCH, Items.TORCH, Items.TORCH), Items.SPONGE, 1));
            assertTrue(SameGridRecipes.isBehind(Identifier.parse("old:shaped/x")));
            assertEquals(3, m.getRecipes().size());
        }
    }

    @Test
    void aModsRecipeGoesBeforeWhatItsGameDidNotHave() {
        RecipeManager m = manager(square("minecraft:prismarine", Items.PRISMARINE, 1, Items.STICK), square("modern:y", Items.CLAY, 1, Items.BRICK),
                square("old:x", Items.SPONGE, 1, Items.STICK), square("old:y", Items.COBWEB, 1, Items.BRICK));
        assertTrue(made(craft(m, 2, 2, Items.STICK, Items.STICK, Items.STICK, Items.STICK), Items.SPONGE, 1));
        assertTrue(made(craft(m, 1, 1, Items.SPONGE), Items.PRISMARINE, 1));
        assertTrue(made(craft(m, 2, 2, Items.BRICK, Items.BRICK, Items.BRICK, Items.BRICK), Items.COBWEB, 1));
        assertTrue(made(craft(m, 1, 1, Items.COBWEB), Items.CLAY, 1));
        assertFalse(SameGridRecipes.isBehind(Identifier.parse("old:x")));
    }

    @Test
    void anyPlanksRecipeLeavesTheNewWoodItsOwnItems() {
        RecipeManager m = manager(square("old:x", Items.SPONGE, 1, Items.OAK_PLANKS, Items.CRIMSON_PLANKS), square("minecraft:crimson", Items.CRIMSON_PRESSURE_PLATE, 1, Items.CRIMSON_PLANKS));
        Item c = Items.CRIMSON_PLANKS;
        Item o = Items.OAK_PLANKS;
        assertTrue(made(craft(m, 2, 2, c, c, c, c), Items.CRIMSON_PRESSURE_PLATE, 1));
        assertTrue(made(craft(m, 2, 2, o, o, o, o), Items.SPONGE, 1));
        assertEquals(2, m.getRecipes().size());
    }

    @Test
    void theOlderModGoesBeforeTheNewerOne() {
        RecipeManager m = manager(square("middle:x", Items.SPONGE, 1, Items.STICK), square("old:x", Items.COBWEB, 1, Items.STICK));
        assertTrue(made(craft(m, 2, 2, Items.STICK, Items.STICK, Items.STICK, Items.STICK), Items.COBWEB, 1));
        assertTrue(made(craft(m, 1, 1, Items.COBWEB), Items.SPONGE, 1));
    }

    @Test
    void recipesOfTheOtherKindsStay() {
        var smelt = new RecipeHolder<>(Identifier.parse("old:smelt"), new net.minecraft.world.item.crafting.SmeltingRecipe("",
                net.minecraft.world.item.crafting.CookingBookCategory.MISC, Ingredient.of(Items.STICK), new ItemStack(Items.COAL), 0, 200));
        RecipeManager m = manager(smelt, square("old:x", Items.SPONGE, 1, Items.STICK), square("minecraft:t", Items.TORCH, 1, Items.STICK));
        assertTrue(m.byKey(Identifier.parse("old:smelt")).isPresent());
        assertEquals(1, m.getAllRecipesFor(RecipeType.SMELTING).size());
        // applied again (a second reload hands in the same recipes): nothing more is added
        assertEquals(4, m.getRecipes().size());
    }

    @Test
    void whatAnAddonPutsLastGoesLast() {
        SameGridRecipes.putLast(id -> id.getPath().equals("putlast"));
        RecipeManager m = manager(square("old:putlast", Items.SPONGE, 1, Items.STICK), square("minecraft:prismarine", Items.PRISMARINE, 1, Items.STICK),
                loose("inplace:putlast", Items.COBWEB, 1, Items.BRICK), loose("modern:b", Items.CLAY, 1, Items.BRICK));
        assertTrue(made(craft(m, 2, 2, Items.STICK, Items.STICK, Items.STICK, Items.STICK), Items.PRISMARINE, 1));
        assertTrue(made(craft(m, 1, 1, Items.PRISMARINE), Items.SPONGE, 1));
        assertTrue(made(craft(m, 1, 1, Items.BRICK), Items.CLAY, 1));
        assertTrue(made(craft(m, 1, 1, Items.CLAY), Items.COBWEB, 1));
    }

    @Test
    void legacyRecipesPutLastKeepTheirOrderAndOnlyVanillaGoesInFront() {
        SameGridRecipes.putLast(id -> id.getPath().equals("behind"));
        Item[] grid = {Items.STICK, Items.STICK, Items.STICK, Items.STICK};
        var older = square("old:behind", Items.COBWEB, 1, Items.STICK);
        var newer = square("middle:behind", Items.SPONGE, 1, Items.STICK);
        var modern = square("modern:x", Items.CLAY, 1, Items.STICK);
        var vanilla = square("minecraft:raw_iron", Items.RAW_IRON, 1, Items.STICK);
        for (boolean turned : new boolean[] {false, true}) {
            assertTrue(made(craft(turned ? manager(modern, newer, older) : manager(older, newer, modern), 2, 2, grid), Items.COBWEB, 1));
            assertTrue(made(craft(turned ? manager(modern, newer) : manager(newer, modern), 2, 2, grid), Items.SPONGE, 1));
            assertTrue(made(craft(turned ? manager(modern, newer, older, vanilla) : manager(vanilla, older, newer, modern), 2, 2, grid), Items.RAW_IRON, 1));
        }
    }

    @Test
    void theExchangeRecipesHaveNamesOfTheirOwn() {
        RecipeManager m = manager(square("old:x", Items.SPONGE, 1, Items.STICK), square("minecraft:t", Items.TORCH, 1, Items.STICK));
        assertTrue(m.byKey(Identifier.fromNamespaceAndPath("legacyconnector", "same_grid/minecraft/" + BuiltInRegistries.ITEM.getKey(Items.SPONGE).getPath())).isPresent());
    }
}
