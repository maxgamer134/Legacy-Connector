package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IGlobalGuiHandler;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeRegistryPlugin;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What JEI and EMI both ask of the 1.12.2 plugins' host, asked without either. */
public class Jei1122HostTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        game();
    }

    public static void game() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Three planks or logs in, the matching sticks or apples out, as a wrapper that folds two recipes into one page. */
    public static final class Folded implements IRecipeWrapper {
        @Override
        public void getIngredients(IIngredients ingredients) {
            ingredients.setInputLists(ItemStack.class, List.of(List.of(new ItemStack(Items.STICK), new ItemStack(Items.APPLE))));
            ingredients.setOutputLists(ItemStack.class, List.of(List.of(new ItemStack(Items.COAL), new ItemStack(Items.DIAMOND))));
        }
    }

    /** Takes coal ore. */
    public static final class Ore implements IRecipeWrapper {
        @Override
        public void getIngredients(IIngredients ingredients) {
            ingredients.setInputLists(ItemStack.class, List.of(List.of(new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.COAL_ORE))));
            ingredients.setOutputLists(ItemStack.class, List.of(List.of(new ItemStack(Items.COAL))));
        }
    }

    public static final class Category implements IRecipeCategory<IRecipeWrapper> {
        @Override
        public String getUid() {
            return "mod.folded";
        }

        @Override
        public String getTitle() {
            return "Folded";
        }

        @Override
        public IDrawable getBackground() {
            return null;
        }

        @Override
        public void setRecipe(IRecipeLayout layout, IRecipeWrapper wrapper, IIngredients ingredients) {
            layout.getItemStacks().init(0, true, 4, 5);
            layout.getItemStacks().init(1, false, 60, 5);
            layout.getItemStacks().set(ingredients);
        }
    }

    /** Gives JEI 4's internals the ingredient registry, and a test of another package the helper of transfer handlers. */
    public static legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper internals() {
        legacyconnector.v1_12_2.mezz.jei.Internal.setIngredientRegistry(Jei1122Host.Helpers.INGREDIENTS);
        return Jei1122Host.Helpers.INSTANCE.recipeTransferHandlerHelper();
    }

    /** JEI 4's recipe registry over the host made last, with this viewer; for a test of another package. */
    public static legacyconnector.v1_12_2.mezz.jei.api.IRecipeRegistry recipes(Jei1122Viewer viewer) {
        internals();
        Jei1122Host.viewer = viewer;
        return Jei1122Host.Helpers.RECIPES;
    }

    public static final class Host extends Jei1122Host {
        @Override
        protected Page page(IRecipeCategory<IRecipeWrapper> legacy, String namespace, String path, String uid) {
            return new Page(legacy, uid);
        }

        @Override
        protected Layout drawable(Page page, Recipe recipe, IFocus<?> focus) {
            throw new UnsupportedOperationException();
        }

        public Page folded() {
            return page(new Category(), "mod", "folded", "mod.folded");
        }
    }

    @Test
    void aRecipeIsFoundByWhatItsWrapperSays() {
        var page = new Host().folded();
        var parts = Jei1122Host.partsOf(new Jei1122Host.Recipe(new Folded(), page));
        assertEquals(1, parts.in().size());
        assertEquals(List.of(net.minecraft.world.item.Items.STICK, net.minecraft.world.item.Items.APPLE),
                parts.in().get(0).stream().map(o -> ((net.minecraft.world.item.ItemStack) o).getItem()).toList());
        assertSame(net.minecraft.world.item.Items.DIAMOND, ((net.minecraft.world.item.ItemStack) parts.made().get(0).get(1)).getItem());
    }

    @Test
    void aWrapperThatThrowsHasNoPartsInsteadOfStoppingTheOthers() {
        IRecipeWrapper broken = new IRecipeWrapper() {
            @Override
            public void getIngredients(IIngredients ingredients) {
                throw new IllegalStateException("broken");
            }
        };
        var parts = Jei1122Host.partsOf(new Jei1122Host.Recipe(broken, new Host().folded()));
        assertTrue(parts.in().isEmpty() && parts.made().isEmpty());
    }

    @Test
    void hiddenRecipesAreNotShown() {
        var page = new Host().folded();
        var kept = new Jei1122Host.Recipe(new Folded(), page);
        var hidden = new Jei1122Host.Recipe(new Folded(), page);
        page.recipes.add(kept);
        page.recipes.add(hidden);
        page.hidden.add(hidden.wrapper());
        assertEquals(List.of(kept), page.shown());
    }

    @Test
    void registryPluginsListTheirRecipesAndABrokenOneIsPassedOver() {
        var host = new Host();
        var wrapper = new Folded();
        host.registry.registryPlugins.add(plugin(null));
        host.registry.registryPlugins.add(plugin(wrapper));
        var page = host.folded();
        var found = host.pluginRecipes(page);
        assertEquals(1, found.size());
        assertSame(wrapper, found.get(0).wrapper());
        assertSame(page, found.get(0).category());
    }

    @SuppressWarnings("unchecked")
    private static IRecipeRegistryPlugin plugin(IRecipeWrapper listed) {
        return new IRecipeRegistryPlugin() {
            @Override
            public <V> List<String> getRecipeCategoryUids(IFocus<V> focus) {
                return List.of();
            }

            @Override
            public <T extends IRecipeWrapper, V> List<T> getRecipeWrappers(IRecipeCategory<T> category, IFocus<V> focus) {
                return List.of();
            }

            @Override
            public <T extends IRecipeWrapper> List<T> getRecipeWrappers(IRecipeCategory<T> category) {
                if (listed == null) throw new IllegalStateException("broken");
                return List.of((T) listed);
            }
        };
    }

    @Test
    void globalHandlersKeepTheirAreasClearAndNameWhatIsUnderTheMouse() {
        var host = new Host();
        var stick = new ItemStack(Items.STICK);
        host.registry.globalHandlers.add(new IGlobalGuiHandler() {
            @Override
            public java.util.Collection<java.awt.Rectangle> getGuiExtraAreas() {
                return List.of(new java.awt.Rectangle(1, 2, 3, 4));
            }

            @Override
            public Object getIngredientUnderMouse(int mouseX, int mouseY) {
                return mouseX == 7 ? stick : null;
            }
        });
        assertEquals(List.of(new java.awt.Rectangle(1, 2, 3, 4)), host.globalAreas());
        assertSame(stick, host.ingredientAt(null, 7, 0));
        assertNull(host.ingredientAt(null, 8, 0));
        assertNull(host.placeOf(null));
    }

    /** The placeholder of a fluid whose real stacks carry a tag: filling a bucket with it is no use of its own, making something of it is. */
    @Test
    void aPlaceholderFluidCountsOnlyWhenARecipeReallyUsesIt() {
        var water = new FluidStack(Fluids.WATER, 1000);
        Object bucket = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET);
        Object stick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        assertTrue(Jei1122Host.usesPlain(new Jei1122Host.Parts(List.of(List.of((Object) water)), List.of(List.of(stick))), water));
        assertFalse(Jei1122Host.usesPlain(new Jei1122Host.Parts(List.of(List.of(bucket)), List.of(List.of(stick))), water));
        var lava = new FluidStack(Fluids.LAVA, 1000);
        assertFalse(Jei1122Host.usesPlain(new Jei1122Host.Parts(List.of(List.of((Object) lava)), List.of(List.of(stick))), water));
    }

    public static class Window extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen {}

    public static final class OtherWindow extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen {}

    /** A window that takes any ingredient on one place and counts the drags that ended. */
    public static final class Ghosts implements legacyconnector.v1_12_2.mezz.jei.api.gui.IGhostIngredientHandler<Window> {
        final List<Object> taken = new java.util.ArrayList<>();
        int ended;

        @Override
        public <I> List<Target<I>> getTargets(Window gui, I ingredient, boolean doStart) {
            return List.of(new Target<I>() {
                @Override
                public java.awt.Rectangle getArea() {
                    return new java.awt.Rectangle(10, 20, 16, 16);
                }

                @Override
                public void accept(I dropped) {
                    taken.add(dropped);
                }
            });
        }

        @Override
        public void onComplete() {
            ended++;
        }
    }

    @Test
    void aDraggedIngredientGoesToThePlacesItsWindowNames() {
        var host = new Host();
        var ghosts = new Ghosts();
        host.registry.addGhostIngredientHandler(Window.class, ghosts);
        var stick = new ItemStack(Items.STICK);
        assertTrue(host.ghostTargets(new OtherWindow(), stick, true).isEmpty());
        assertTrue(host.ghostTargets(null, stick, true).isEmpty());
        var targets = host.ghostTargets(new Window(), stick, true);
        assertEquals(1, targets.size());
        assertEquals(new java.awt.Rectangle(10, 20, 16, 16), targets.get(0).area());
        targets.get(0).accept().accept(stick);
        assertEquals(List.of(stick), ghosts.taken);
        host.ghostsDone();
        assertEquals(1, ghosts.ended);
    }

    /** An ingredient type of a mod's own, with a renderer that says its name. */
    public record Gas(String name) {}

    record GasRenderer(String says) implements legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<Gas> {
        @Override
        public void render(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int x, int y, Gas gas) {}

        @Override
        public List<String> getTooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, Gas gas,
                legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flag) {
            return List.of(says);
        }
    }

    /** A category draws one gas in a tank and another as the type's icon: each slot keeps what it was given. */
    @Test
    void aSlotIsDrawnByTheRendererItsCategoryGaveIt() {
        Jei1122Host.OWN_TYPES.add(Gas.class);
        try {
            GasRenderer icon = new GasRenderer("icon"), tank = new GasRenderer("tank");
            var layout = new Jei1122Host.Layout(new Category()) {};
            var group = layout.getIngredientsGroup(Gas.class);
            group.init(0, true, tank, 10, 20, 18, 60, 1, 1);
            group.init(1, true, 40, 20);
            group.set(0, new Gas("a"));
            group.set(1, new Gas("b"));
            var type = new Jei1122Host.OwnType(Gas.class, null, icon, List.of());
            var placed = layout.placed();
            assertEquals(2, placed.size());
            assertSame(tank, placed.get(0).drawnAs(type).renderer());
            assertSame(icon, placed.get(1).drawnAs(type).renderer());
            assertEquals(List.of(11, 21, 16, 58), List.of(placed.get(0).x, placed.get(0).y, placed.get(0).width(), placed.get(0).height()));
        } finally {
            Jei1122Host.OWN_TYPES.remove(Gas.class);
        }
    }

    /** An item renderer of a mod's own over JEI's (GregTech writes the chance over the item), and JEI's own two. */
    @Test
    void anItemOrFluidSlotKeepsAModsOwnRendererAndLeavesJeisToTheViewer() {
        class Chance extends legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.item.ItemStackRenderer {}
        IDrawable marks = new Jei1122Host.TextureDrawable(null, 0, 0, 1, 1, 0, 0, 0, 0, 256, 256);
        var layout = new Jei1122Host.Layout(new Category()) {};
        layout.getItemStacks().init(0, true, new Chance(), 0, 0, 18, 18, 1, 1);
        layout.getItemStacks().init(1, true, new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.item.ItemStackRenderer(), 20, 0, 18, 18, 1, 1);
        layout.getItemStacks().init(2, true, 40, 0);
        layout.getFluidStacks().init(0, true,
                new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer(500, true, 16, 58, marks), 60, 0, 18, 60, 1, 1);
        var placed = layout.placed();
        assertEquals(List.of(true, false, false, false), placed.stream().map(Jei1122Host.Placed::drawsItself).toList());
        var tank = placed.get(3);
        assertSame(marks, tank.overlay());
        assertEquals(List.of(61, 1, 16, 58, 500), List.of(tank.x, tank.y, tank.width(), tank.height(), tank.capacity()));
    }

    /** A fluid slot drawn by a renderer that is not JEI's fluid renderer: the modern JEI throws for a fluid slot of capacity 0 (#342). */
    @Test
    void aFluidSlotWithARendererOfTheModsOwnStillHasACapacity() {
        class Plain implements legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack> {
            @Override
            public void render(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, int x, int y, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack fluid) {}

            @Override
            public List<String> getTooltip(legacyconnector.v1_12_2.net.minecraft.client.Minecraft minecraft, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack fluid,
                    legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flag) {
                return List.of();
            }
        }
        var layout = new Jei1122Host.Layout(new Category()) {};
        layout.getFluidStacks().init(0, true, new Plain(), 0, 0, 16, 16, 0, 0);
        assertEquals(1, layout.placed().get(0).capacity());
    }

    @Test
    void anAnvilRecipeKeepsItsThreeLists() {
        var modern = VanillaRecipes.modern(VanillaRecipes.FACTORY.createAnvilRecipe(new ItemStack(Items.STICK), List.of(new ItemStack(Items.COAL)), List.of(new ItemStack(Items.DIAMOND))), null, 0);
        assertSame(net.minecraft.world.item.Items.STICK, modern.first().get(0).getItem());
        assertSame(net.minecraft.world.item.Items.COAL, modern.second().get(0).getItem());
        assertSame(net.minecraft.world.item.Items.DIAMOND, modern.made().get(0).getItem());
        assertNull(VanillaRecipes.modern("not a recipe", null, 0));
    }

}
