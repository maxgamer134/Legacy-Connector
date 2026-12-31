package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.IRecipeRegistry;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeRegistryPlugin;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Lookups in JEI 4's (1.12.2) recipe registry: the same wrapper each time, by subtype, by machine and through registry plugins. */
class Jei1122LookupTest {
    private static final IRecipeRegistry RECIPES = Jei1122Host.Helpers.RECIPES;
    private Jei1122HostTest.Host host;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Internal.setIngredientRegistry(Jei1122Host.Helpers.INGREDIENTS);
    }

    @BeforeEach
    void start() {
        host = new Jei1122HostTest.Host();
        Jei1122Host.viewer = null;
    }

    record Job(String name) {}

    /** Takes the first stack, makes the others. */
    record Makes(ItemStack in, ItemStack... out) implements IRecipeWrapper {
        @Override
        public void getIngredients(IIngredients ingredients) {
            ingredients.setInput(ItemStack.class, in);
            ingredients.setOutputs(ItemStack.class, Arrays.asList(out));
        }
    }

    static IRecipeCategory<IRecipeWrapper> category(String uid) {
        return new IRecipeCategory<>() {
            @Override public String getUid() { return uid; }
            @Override public String getTitle() { return uid; }
            @Override public String getModName() { return "test"; }
            @Override public IDrawable getBackground() { return null; }
            @Override public void setRecipe(IRecipeLayout layout, IRecipeWrapper wrapper, IIngredients ingredients) {}
        };
    }

    private Jei1122Host.Page page(String uid, IRecipeWrapper... wrappers) {
        var page = host.page(category(uid), "test", uid, uid);
        for (var w : wrappers) page.recipes.add(new Jei1122Host.Recipe(w, page));
        host.categories.add(page);
        return page;
    }

    /** What collecting the plugins' registrations puts into a category. */
    @SuppressWarnings("unchecked")
    private List<Jei1122Host.Recipe> registered(Jei1122Host.Page page) {
        try {
            var wrappers = Jei1122Host.class.getDeclaredMethod("wrappers", Jei1122Host.Page.class);
            wrappers.setAccessible(true);
            return (List<Jei1122Host.Recipe>) wrappers.invoke(host, page);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static ItemStack stack(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        return new ItemStack(item);
    }

    private static <V> IFocus<V> input(V of) {
        return RECIPES.createFocus(IFocus.Mode.INPUT, of);
    }

    private static <V> IFocus<V> output(V of) {
        return RECIPES.createFocus(IFocus.Mode.OUTPUT, of);
    }

    @Test
    void theWrapperOfARecipeIsTheStoredOneAndCanBeHidden() {
        var job = new Job("one");
        host.registry.handleRecipes(Job.class, j -> new Makes(stack(Items.APPLE), stack(Items.STICK)), "test.jobs");
        host.registry.addRecipes(List.of(job, new Job("one")), "test.jobs");
        var page = page("test.jobs");
        page.recipes.addAll(registered(page));
        var wrapper = RECIPES.getRecipeWrapper(job, "test.jobs");
        assertNotNull(wrapper);
        assertSame(wrapper, RECIPES.getRecipeWrapper(job, "test.jobs"));
        assertSame(wrapper, RECIPES.getRecipeWrappers(page.legacy).get(0));
        RECIPES.hideRecipe(wrapper, "test.jobs");
        assertEquals(1, RECIPES.getRecipeWrappers(page.legacy).size(), "the equal one stays");
        RECIPES.hideRecipe(RECIPES.getRecipeWrappers(page.legacy).get(0), "test.jobs");
        assertFalse(RECIPES.getRecipeCategories(output(stack(Items.STICK))).contains(page.legacy));
        RECIPES.unhideRecipe(wrapper, "test.jobs");
        assertTrue(RECIPES.getRecipeCategories(output(stack(Items.STICK))).contains(page.legacy));
        assertEquals(List.of(wrapper), RECIPES.getRecipeWrappers(page.legacy, output(stack(Items.STICK))));
    }

    @Test
    void theHandlerOfJustThatClassIsAskedBeforeThatOfAParent() {
        IRecipeWrapper any = new Makes(stack(Items.APPLE)), own = new Makes(stack(Items.COAL));
        host.registry.handleRecipes(Object.class, o -> any, "test.jobs");
        host.registry.handleRecipes(Job.class, o -> own, "test.jobs");
        page("test.jobs");
        assertSame(own, RECIPES.getRecipeWrapper(new Job("a"), "test.jobs"));
        assertSame(any, RECIPES.getRecipeWrapper(new StringBuilder(), "test.jobs"));
    }

    private static ItemStack tagged(String value) {
        var stack = stack(Items.BLAZE_ROD);
        var tag = new NBTTagCompound();
        tag.setString("kind", value);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void aSubtypeFindsItsOwnRecipesOnly() {
        Jei1122Host.Helpers.SUBTYPES.registerSubtypeInterpreter(Items.BLAZE_ROD, s -> s.hasTagCompound() ? s.getTagCompound().getString("kind") : "");
        var one = new Makes(tagged("1"), stack(Items.STICK));
        var two = new Makes(tagged("2"), stack(Items.STICK));
        var page = page("test.kinds", one, two);
        assertEquals(List.of(one), RECIPES.getRecipeWrappers(page.legacy, input(tagged("1"))));
        assertEquals(List.of(two), RECIPES.getRecipeWrappers(page.legacy, input(tagged("2"))));
        assertTrue(RECIPES.getRecipeWrappers(page.legacy, input(stack(Items.BLAZE_ROD))).isEmpty());
        assertEquals(List.of(one, two), RECIPES.getRecipeWrappers(page.legacy, output(stack(Items.STICK))));
    }

    @Test
    void aMachineLeadsToAllRecipesOfItsCategory() {
        var other = new Makes(stack(Items.APPLE), stack(Items.STICK));
        var takesIt = new Makes(new ItemStack(Blocks.DISPENSER), stack(Items.COAL));
        var page = page("test.machine", other, takesIt);
        host.registry.addRecipeCatalyst(new ItemStack(Blocks.DISPENSER), "test.machine");
        var focus = input(new ItemStack(Blocks.DISPENSER));
        assertEquals(List.of(takesIt, other), RECIPES.getRecipeWrappers(page.legacy, focus), "those that take it come first");
        assertTrue(RECIPES.getRecipeCategories(focus).contains(page.legacy));
        assertTrue(RECIPES.getRecipeWrappers(page.legacy, output(new ItemStack(Blocks.DISPENSER))).isEmpty());
    }

    @Test
    void aRecipeIsFoundByEachOfItsResults() {
        ItemStack[] results = {stack(Items.STICK), stack(Items.COAL), stack(Items.DIAMOND), stack(Items.BONE)};
        var many = new Makes(stack(Items.APPLE), results);
        var page = page("test.many", many);
        for (var result : results) assertEquals(List.of(many), RECIPES.getRecipeWrappers(page.legacy, output(result)));
    }

    @Test
    void aRegistryPluginAnswersLookups() {
        var page = page("test.plugin");
        var recipe = new Makes(stack(Items.APPLE), stack(Items.STICK));
        List<IFocus<?>> asked = new ArrayList<>();
        host.registry.addRecipeRegistryPlugin(new IRecipeRegistryPlugin() {
            @Override
            public <V> List<String> getRecipeCategoryUids(IFocus<V> focus) {
                return focus.getValue() instanceof ItemStack s && s.getItem() == Items.APPLE ? List.of("test.plugin") : List.of();
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T extends IRecipeWrapper, V> List<T> getRecipeWrappers(IRecipeCategory<T> category, IFocus<V> focus) {
                asked.add(focus);
                return category.getUid().equals("test.plugin") ? List.of((T) recipe) : List.of();
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T extends IRecipeWrapper> List<T> getRecipeWrappers(IRecipeCategory<T> category) {
                return category.getUid().equals("test.plugin") ? List.of((T) recipe) : List.of();
            }
        });
        var focus = input(stack(Items.APPLE));
        assertTrue(RECIPES.getRecipeCategories(focus).contains(page.legacy));
        assertEquals(1, RECIPES.getRecipeWrappers(page.legacy, focus).size());
        assertSame(recipe, RECIPES.getRecipeWrappers(page.legacy, focus).get(0));
        assertTrue(asked.stream().allMatch(f -> f.getMode() == IFocus.Mode.INPUT));
        RECIPES.hideRecipe(recipe, "test.plugin");
        assertTrue(RECIPES.getRecipeWrappers(page.legacy, focus).isEmpty());
        assertTrue(!RECIPES.getRecipeCategories(focus).contains(page.legacy));
    }

    @Test
    void recipesOfOldPluginsHaveTheWrapperTheirHandlerMadeOnce() {
        int[] made = {0};
        host.registry.addRecipeHandlers(new legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<Job>() {
            @Override public Class<Job> getRecipeClass() { return Job.class; }
            @Override public String getRecipeCategoryUid() { return "test.old"; }
            @Override public IRecipeWrapper getRecipeWrapper(Job recipe) { made[0]++; return new Makes(stack(Items.APPLE), stack(Items.STICK)); }
            @Override public boolean isRecipeValid(Job recipe) { return true; }
        });
        var job = new Job("old");
        host.registry.addRecipes(List.of(job));
        host.registry.resolvePending();
        var page = page("test.old");
        page.recipes.addAll(registered(page));
        assertSame(page.recipes.get(0).wrapper(), RECIPES.getRecipeWrapper(job, "test.old"));
        assertEquals(1, made[0]);
        RECIPES.removeRecipe(job);
        assertTrue(RECIPES.getRecipeWrappers(page.legacy).isEmpty());
    }

    @Test
    void theGamesOwnCategoriesAreThere() {
        for (String uid : List.of("minecraft.crafting", "minecraft.smelting", "minecraft.fuel", "minecraft.brewing", "minecraft.anvil", "jei.information")) {
            var category = RECIPES.getRecipeCategory(uid);
            assertNotNull(category, uid);
            assertEquals(uid, category.getUid());
            assertSame(category, RECIPES.getRecipeCategory(uid));
        }
    }
}
