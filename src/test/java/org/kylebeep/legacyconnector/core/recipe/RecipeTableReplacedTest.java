package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710;
import org.kylebeep.legacyconnector.vb1_7_3.RecipesB173;

/** One recipe manager can get another table of recipes; what was answered from the table before no longer counts. */
class RecipeTableReplacedTest {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("test", "smelted");
    private final RecipeManager manager = new RecipeManager(net.minecraft.core.RegistryAccess.EMPTY);
    private Object serverBefore;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.vb1_7_3.VanillaB173.init();
    }

    private static java.lang.reflect.Field field(Class<?> of, String name) throws ReflectiveOperationException {
        var field = of.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static java.lang.reflect.Field currentServer() throws ReflectiveOperationException {
        return field(net.neoforged.neoforge.server.ServerLifecycleHooks.class, "currentServer");
    }

    @BeforeEach
    void aServer() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        MinecraftServer server = level.getServer();
        Allocated.set(server, MinecraftServer.class, "levels", Map.of(net.minecraft.world.level.Level.OVERWORLD, level));
        Allocated.set(server, MinecraftServer.class, "registries", new net.minecraft.core.LayeredRegistryAccess<net.minecraft.server.RegistryLayer>(List.of())); // the real ones cannot be closed while a test left a block unregistered
        var data = Allocated.of(ReloadableServerResources.class);
        Allocated.set(data, ReloadableServerResources.class, "recipes", manager);
        var packs = Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources").getDeclaredConstructors()[0];
        packs.setAccessible(true);
        Allocated.set(server, MinecraftServer.class, "resources", packs.newInstance(null, data));
        serverBefore = currentServer().get(null);
        currentServer().set(null, server);
    }

    @AfterEach
    void theServerBefore() throws ReflectiveOperationException {
        currentServer().set(null, serverBefore);
    }

    private static SmeltingRecipe smelting(Item from, Item to) {
        return new SmeltingRecipe("", CookingBookCategory.MISC, Ingredient.of(from), new ItemStack(to), 0.1F, 200);
    }

    @Test
    void anOldRecipeThatIsTakenOutIsGone() throws ReflectiveOperationException {
        var ids = field(RecipeBridge.class, "idOf");
        Object idsBefore = ids.get(null);
        Object source = new Object();
        ids.set(null, Map.of(source, ID));
        try {
            manager.replaceRecipes(List.of(new RecipeHolder<>(ID, smelting(Items.COAL, Items.DIAMOND))));
            assertNull(RecipeBridge.replacementOf(source), "it stands as it was translated");
            manager.replaceRecipes(List.of());
            assertEquals(new RecipeBridge.Replacement(null), RecipeBridge.replacementOf(source));
        } finally {
            ids.set(null, idsBefore);
        }
    }

    @Test
    void aBetaFurnaceFollowsTheTable() {
        int iron = 15; // iron ore
        manager.replaceRecipes(List.of(new RecipeHolder<>(ID, smelting(Items.IRON_ORE, Items.DIAMOND))));
        assertEquals(264, RecipesB173.smeltResult(iron, null).itemId);
        manager.replaceRecipes(List.of(new RecipeHolder<>(ID, smelting(Items.IRON_ORE, Items.COAL))));
        assertEquals(263, RecipesB173.smeltResult(iron, null).itemId);
        manager.replaceRecipes(List.of());
        assertNull(RecipesB173.smeltResult(iron, null));
    }

    @Test
    void aRecipeForTheItemListIsFoundInTheTableOfNow() throws ReflectiveOperationException {
        var holder = Class.forName("org.kylebeep.legacyconnector.v1_20_1.migrate.JeiCompat")
                .getDeclaredMethod("holder", mezz.jei.api.recipe.RecipeType.class, Object.class);
        holder.setAccessible(true);
        var type = mezz.jei.api.recipe.RecipeType.create("test", "smelting", RecipeHolder.class);
        var before = smelting(Items.COAL, Items.DIAMOND);
        manager.replaceRecipes(List.of(new RecipeHolder<>(ID, before)));
        assertEquals(ID, ((RecipeHolder<?>) holder.invoke(null, type, before)).id());
        var now = smelting(Items.COAL, Items.EMERALD);
        var otherId = ID.withSuffix("_anew");
        manager.replaceRecipes(List.of(new RecipeHolder<>(otherId, now)));
        var found = (RecipeHolder<?>) holder.invoke(null, type, now);
        assertEquals(otherId, found.id());
        assertSame(now, found.value());
    }

    private static RecipeHolder<?> crafting(String name, Item from) {
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("test", name), new net.minecraft.world.item.crafting.ShapelessRecipe("",
                net.minecraft.world.item.crafting.CraftingBookCategory.MISC, new ItemStack(Items.STICK), net.minecraft.core.NonNullList.of(Ingredient.EMPTY, Ingredient.of(from))));
    }

    /** What is read between a reload and the recipes the layer adds after it must not stay. */
    @Test
    void theCraftingListFollowsTheTable() {
        var form = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOreForms1710.Form.V1_7_10;
        manager.replaceRecipes(List.of(crafting("one", Items.DIRT)));
        var first = VanillaRecipes1710.views(form);
        assertEquals(1, first.size());
        assertSame(first, VanillaRecipes1710.views(form), "the same table, the same list");
        assertFalse(VanillaRecipes1710.changed(form, first));
        manager.replaceRecipes(List.of(crafting("one", Items.DIRT), crafting("two", Items.SAND)));
        assertTrue(VanillaRecipes1710.changed(form, first));
        var second = VanillaRecipes1710.views(form);
        assertEquals(2, second.size());
        assertFalse(VanillaRecipes1710.changed(form, second));
    }
}
