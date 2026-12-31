package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.IRecipeRegistry;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.SmeltingRecipe;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** JEI 4's (1.12.2) recipe registry over its own categories: crafting, smelting, fuel, brewing, anvil and information. */
class Jei1122RecipesTest {
    private static final IRecipeRegistry RECIPES = Jei1122Host.Helpers.RECIPES;
    private Jei1122HostTest.Host host;
    /** What the viewer was told. */
    private final List<String> told = new ArrayList<>();
    private boolean viewerHasIt;
    private VanillaPages.Twin twin;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Internal.setIngredientRegistry(Jei1122Host.Helpers.INGREDIENTS);
        fuels().put(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS,
                java.util.Map.of(net.minecraft.world.item.Items.COAL.builtInRegistryHolder().key(), new net.neoforged.neoforge.registries.datamaps.builtin.FurnaceFuel(1600)));
        Jei1122Host.Helpers.fuels = null;
    }

    @org.junit.jupiter.api.AfterAll
    static void noFuels() {
        fuels().remove(net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS);
        Jei1122Host.Helpers.fuels = null;
    }

    /** What burns comes from a data pack, which no unit test loads: this is where the game keeps it. */
    @SuppressWarnings("unchecked")
    private static java.util.Map<Object, Object> fuels() {
        try {
            var field = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("dataMaps");
            field.setAccessible(true);
            return (java.util.Map<Object, Object>) field.get(net.minecraft.core.registries.BuiltInRegistries.ITEM);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @BeforeEach
    void start() {
        host = new Jei1122HostTest.Host();
        Jei1122Host.viewer = null;
    }

    @AfterEach
    void end() {
        Jei1122Host.viewer = null;
        Jei1122Host.Helpers.HIDDEN_CATEGORIES.clear();
    }

    private void viewer() {
        Jei1122Host.viewer = (Jei1122Viewer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Jei1122Viewer.class}, (proxy, method, args) -> {
            told.add(method.getName());
            if (method.getName().equals("twinHidden")) twin = (VanillaPages.Twin) args[1];
            if (method.getName().equals("shows") || method.getName().equals("addVanilla")) return true;
            if (method.getReturnType() == boolean.class) return viewerHasIt;
            return method.getReturnType() == List.class ? List.of() : null;
        });
    }

    private static ItemStack stack(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        return new ItemStack(item);
    }

    private static IFocus<?> output(ItemStack stack) {
        return RECIPES.createFocus(IFocus.Mode.OUTPUT, stack);
    }

    private static IFocus<?> input(ItemStack stack) {
        return RECIPES.createFocus(IFocus.Mode.INPUT, stack);
    }

    @SuppressWarnings("rawtypes")
    private static long count(String uid, IRecipeWrapper wrapper) {
        IRecipeCategory category = RECIPES.getRecipeCategory(uid);
        long n = 0;
        for (Object o : RECIPES.getRecipeWrappers(category)) if (o == wrapper) n++;
        return n;
    }

    @Test
    void theFactorysRecipesAreInTheirCategoriesOnce() {
        var factory = Jei1122Host.Helpers.INSTANCE.getVanillaRecipeFactory();
        var anvil = factory.createAnvilRecipe(List.of(stack(Items.IRON_SWORD)), List.of(stack(Items.BLAZE_ROD)), List.of(stack(Items.GOLDEN_SWORD)));
        var smelting = factory.createSmeltingRecipe(List.of(stack(Items.BLAZE_ROD)), stack(Items.BLAZE_POWDER));
        var brewing = factory.createBrewingRecipe(List.of(stack(Items.BLAZE_ROD)), stack(Items.POTIONITEM), stack(Items.EXPERIENCE_BOTTLE));
        assertTrue(anvil instanceof AnvilRecipeWrapper && smelting instanceof SmeltingRecipe && brewing instanceof BrewingRecipeWrapper);
        host.registry.addRecipes(List.of(anvil), "minecraft.anvil");
        host.registry.addRecipes(List.of(smelting), "minecraft.smelting");
        host.registry.addRecipes(List.of(brewing), "minecraft.brewing");
        assertEquals(1, count("minecraft.anvil", anvil));
        assertEquals(1, count("minecraft.smelting", smelting));
        assertEquals(1, count("minecraft.brewing", brewing));
        assertEquals(List.of(smelting), RECIPES.getRecipeWrappers(RECIPES.getRecipeCategory("minecraft.smelting"), output(stack(Items.BLAZE_POWDER))));
    }

    @Test
    void theFactoryRefusesWhatJei4Refused() {
        var factory = Jei1122Host.Helpers.INSTANCE.getVanillaRecipeFactory();
        var one = List.of(stack(Items.STICK));
        var two = List.of(stack(Items.STICK), stack(Items.APPLE));
        assertThrows(IllegalArgumentException.class, () -> factory.createAnvilRecipe(one, two, two));
        assertThrows(IllegalArgumentException.class, () -> factory.createAnvilRecipe(stack(Items.STICK), one, two));
        assertNotNull(factory.createAnvilRecipe(stack(Items.STICK), two, two));
        assertThrows(IllegalArgumentException.class, () -> factory.createSmeltingRecipe(List.of(), stack(Items.STICK)));
        assertThrows(IllegalArgumentException.class, () -> factory.createBrewingRecipe(one, ItemStack.EMPTY, stack(Items.STICK)));
    }

    @Test
    void theGamesSmeltingAndFuelsAreListed() {
        var smelting = RECIPES.getRecipeCategory("minecraft.smelting");
        assertEquals(1, RECIPES.getRecipeWrappers(smelting, input(new ItemStack(Blocks.IRON_ORE))).size());
        var fuel = RECIPES.getRecipeCategory("minecraft.fuel");
        assertEquals(1, RECIPES.getRecipeWrappers(fuel, input(stack(Items.COAL))).size());
        assertTrue(RECIPES.getRecipeWrappers(fuel, input(stack(Items.DIAMOND))).isEmpty());
    }

    @Test
    void anAnvilRepairsWithTheMaterial() {
        var anvil = RECIPES.getRecipeCategory("minecraft.anvil");
        assertFalse(RECIPES.getRecipeWrappers(anvil, input(stack(Items.DIAMOND))).isEmpty());
    }

    @Test
    void aMachineOfTheGameLeadsToItsCategories() {
        assertEquals(List.of("minecraft.fuel", "minecraft.smelting"),
                RECIPES.getRecipeCategories(input(new ItemStack(Blocks.FURNACE))).stream().map(IRecipeCategory::getUid).filter(u -> !u.equals("minecraft.crafting")).toList());
        var smelting = RECIPES.getRecipeCategory("minecraft.smelting");
        assertEquals(RECIPES.getRecipeWrappers(smelting).size(), RECIPES.getRecipeWrappers(smelting, input(new ItemStack(Blocks.FURNACE))).size());
    }

    @Test
    void machinesAreListedWithThoseOfOtherKinds() {
        Object own = new StringBuilder("a mod's own ingredient");
        host.registry.addRecipeCatalyst(new ItemStack(Blocks.DISPENSER), "minecraft.smelting");
        host.registry.addRecipeCatalyst(own, "minecraft.smelting");
        var smelting = RECIPES.getRecipeCategory("minecraft.smelting");
        var all = RECIPES.getRecipeCatalysts(smelting);
        assertEquals(3, all.size());
        assertSame(own, all.get(2));
        var items = RECIPES.getCraftingItems(smelting);
        assertEquals(2, items.size());
        assertEquals(1, RECIPES.getCraftingItems(smelting, input(new ItemStack(Blocks.DISPENSER))).size());
        assertEquals(2, RECIPES.getCraftingItems(smelting, output(new ItemStack(Blocks.DISPENSER))).size());
        assertEquals(2, RECIPES.getCraftingItems(smelting, null).size());
    }

    @Test
    void informationHasAPageForEachText() {
        assertFalse(RECIPES.getRecipeCategories().stream().anyMatch(c -> c.getUid().equals("jei.information")));
        host = new Jei1122HostTest.Host();
        host.registry.addIngredientInfo(List.of(stack(Items.APPLE), stack(Items.BONE)), legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes.ITEM, "some text");
        assertEquals(1, legacyconnector.v1_12_2.mezz.jei.plugins.jei.info.IngredientInfoRecipe.create(Jei1122Host.Helpers.INSTANCE, List.of(stack(Items.APPLE)),
                legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes.ITEM, "some text").size());
        var info = RECIPES.getRecipeCategory("jei.information");
        var apple = RECIPES.getRecipeWrappers(info, input(stack(Items.APPLE)));
        assertEquals(1, apple.size());
        assertEquals(apple, RECIPES.getRecipeWrappers(info, output(stack(Items.BONE))));
        assertTrue(RECIPES.getRecipeWrappers(info, input(stack(Items.COAL))).isEmpty());
        var all = RECIPES.getRecipeCategories();
        assertEquals("jei.information", all.get(all.size() - 1).getUid());
    }

    @Test
    void recipesAddedLaterAreFoundAndHiddenOnesNot() {
        var smelting = RECIPES.getRecipeCategory("minecraft.smelting");
        RECIPES.addSmeltingRecipe(List.of(stack(Items.BLAZE_ROD)), stack(Items.EXPERIENCE_BOTTLE));
        var found = RECIPES.getRecipeWrappers(smelting, output(stack(Items.EXPERIENCE_BOTTLE)));
        assertEquals(1, found.size());
        RECIPES.addSmeltingRecipe(List.of(stack(Items.BONE)), stack(Items.EXPERIENCE_BOTTLE));
        assertEquals(2, RECIPES.getRecipeWrappers(smelting, output(stack(Items.EXPERIENCE_BOTTLE))).size(), "also after the first question");
        RECIPES.removeRecipe((Object) found.get(0));
        assertEquals(1, RECIPES.getRecipeWrappers(smelting, output(stack(Items.EXPERIENCE_BOTTLE))).size());
    }

    @Test
    void aBrokenRecipeIsLeftOut() {
        IRecipeWrapper broken = new IRecipeWrapper() {
            @Override
            public void getIngredients(IIngredients ingredients) {
                throw new IllegalStateException("broken");
            }
        };
        RECIPES.addRecipe(broken, "minecraft.smelting");
        assertEquals(0, count("minecraft.smelting", broken));
    }

    @Test
    void theViewerHidesItsOwnRecipeForTheWrapperOfIt() {
        viewer();
        var smelting = RECIPES.getRecipeCategory("minecraft.smelting");
        var iron = RECIPES.getRecipeWrappers(smelting, input(new ItemStack(Blocks.IRON_ORE))).get(0);
        RECIPES.hideRecipe((IRecipeWrapper) iron, "minecraft.smelting");
        assertTrue(told.contains("twinHidden"), told.toString());
        var ore = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_ORE);
        var ingot = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
        var gold = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
        assertTrue(twin.is(ResourceLocation.parse("a:b"), List.of(List.of(ore)), List.of(List.of(ingot))));
        assertFalse(twin.is(ResourceLocation.parse("a:b"), List.of(List.of(ore)), List.of(List.of(gold))));
        assertFalse(twin.is(ResourceLocation.parse("a:b"), List.of(List.of(gold)), List.of(List.of(ingot))));
        assertTrue(RECIPES.getRecipeWrappers(smelting, input(new ItemStack(Blocks.IRON_ORE))).isEmpty());

        told.clear();
        viewerHasIt = true; // the viewer has a page of the plugin's own
        RECIPES.unhideRecipe((IRecipeWrapper) iron, "minecraft.smelting");
        assertTrue(told.contains("showVanilla") && !told.contains("twinHidden"), told.toString());
    }

    /** The game's recipes have a class JEI 4 did not know; by the object they go and come as its own did. */
    @Test
    void aCraftingRecipeOfTheGameIsRemovedAndAddedByItsObject() {
        var torch = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH);
        var made = new net.minecraft.world.item.crafting.ShapelessRecipe("", net.minecraft.world.item.crafting.CraftingBookCategory.MISC, torch,
                net.minecraft.core.NonNullList.of(net.minecraft.world.item.crafting.Ingredient.EMPTY, net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.NETHER_STAR)));
        var manager = new net.minecraft.world.item.crafting.RecipeManager(net.minecraft.core.RegistryAccess.EMPTY);
        manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(ResourceLocation.parse("test:star_torch"), made)));
        org.kylebeep.legacyconnector.core.ReloadRecipes.applied(manager, net.minecraft.core.RegistryAccess.EMPTY);
        try {
            var recipe = org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122.crafting(manager).stream()
                    .filter(r -> "test:star_torch".equals(String.valueOf(r.getRegistryName()))).findFirst().orElseThrow();
            var crafting = RECIPES.getRecipeCategory("minecraft.crafting");
            // other tests may have filled 1.12.2's own list, whose beacon takes the star too
            var wrapper = RECIPES.getRecipeWrapper(recipe, "minecraft.crafting");
            java.util.function.LongSupplier found = () -> RECIPES.getRecipeWrappers(crafting, input(stack(Items.NETHER_STAR))).stream().filter(w -> w == wrapper).count();
            assertNotNull(wrapper);
            assertEquals(1, found.getAsLong());
            RECIPES.removeRecipe(recipe);
            assertEquals(0, found.getAsLong());
            RECIPES.addRecipe(recipe);
            assertEquals(1, found.getAsLong());
        } finally {
            org.kylebeep.legacyconnector.core.ReloadRecipes.applied(null, null);
        }
    }

    @Test
    void anEnchantmentThatFailsLeavesOutItsOwnBooksOnly() {
        List<String> asked = new ArrayList<>();
        class Asked extends legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment {
            private final String name;

            Asked(String name) {
                super(Rarity.COMMON, legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.WEAPON,
                        new legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot[] {legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND});
                this.name = name;
            }

            @Override
            public boolean canApply(ItemStack stack) {
                asked.add(name);
                if (name.equals("bad")) throw new IllegalStateException("not for this one");
                return false;
            }
        }
        VanillaPages.books(new ArrayList<>(), stack(Items.IRON_SWORD), List.of(new Asked("bad"), new Asked("good")));
        assertEquals(List.of("bad", "good"), asked);
    }

    @Test
    void aKnownIdDecidesAlone() {
        var parts = new Jei1122Host.Parts(List.of(), List.of());
        var byId = new VanillaPages.Twin("minecraft.crafting", Set.of(ResourceLocation.parse("mod:thing")), parts);
        assertTrue(byId.is(ResourceLocation.parse("mod:thing"), List.of(), List.of()));
        assertFalse(byId.is(ResourceLocation.parse("mod:other"), List.of(), List.of()));
        assertFalse(new VanillaPages.Twin("minecraft.crafting", Set.of(), parts).is(null, List.of(), List.of()), "nothing known is like nothing");
    }

    @Test
    void everyStackOfTheViewersFuelPageMustBurnLikeThat() {
        var coal = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL);
        var charcoal = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHARCOAL);
        var stick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        var fuel = new VanillaPages.Twin("minecraft.fuel", Set.of(), new Jei1122Host.Parts(List.of(List.of(coal, charcoal)), List.of()));
        assertTrue(fuel.is(null, List.of(List.of(coal)), List.of()));
        assertFalse(fuel.is(null, List.of(List.of(coal, stick)), List.of()));
    }

    @Test
    void aHiddenCategoryIsNotListed() {
        assertTrue(RECIPES.getRecipeCategories().stream().anyMatch(c -> c.getUid().equals("minecraft.brewing")));
        RECIPES.hideRecipeCategory("minecraft.brewing");
        assertFalse(RECIPES.getRecipeCategories().stream().anyMatch(c -> c.getUid().equals("minecraft.brewing")));
        RECIPES.unhideRecipeCategory("minecraft.brewing");
        assertTrue(RECIPES.getRecipeCategories().stream().anyMatch(c -> c.getUid().equals("minecraft.brewing")));
    }

    @Test
    void aCraftingRecipeIsLaidOutAsJei4NumberedIt() {
        var plank = List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS));
        List<List<?>> grid = new ArrayList<>(java.util.Collections.nCopies(9, List.of()));
        grid.set(1, plank);
        grid.set(4, plank);
        var recipe = host.vanilla.recipeOf("minecraft.crafting", grid, List.of(List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 4))));
        var slots = recipe.category().layoutOf(recipe).getItemStacks().getGuiIngredients();
        assertEquals(10, slots.size());
        assertFalse(slots.get(0).isInput());
        assertEquals(4, slots.get(0).getAllIngredients().get(0).getCount());
        for (int i = 1; i <= 9; i++) assertEquals(i == 2 || i == 5, !slots.get(i).getAllIngredients().isEmpty(), "slot " + i);
        assertNull(host.vanilla.recipeOf("minecraft.smelting", List.of(List.of()), List.of()));
    }

    @Test
    void aNewStartForgetsTheOldRecipes() {
        var before = RECIPES.getRecipeCategory("minecraft.smelting");
        host.vanilla.clear();
        assertNotSame(before, RECIPES.getRecipeCategory("minecraft.smelting"));
    }
}
