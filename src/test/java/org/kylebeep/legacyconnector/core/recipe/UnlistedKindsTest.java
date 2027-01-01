package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/** An item with subtypes lists kind 0 alone; its kind 3 is kind 0's modern item with the number beside it, and no recipe of kind 0. */
class UnlistedKindsTest {
    private static final ResourceLocation ID = ResourceLocation.parse("kinds:made");
    private static OpenItemRegistry items;
    private static legacyconnector.v1_7_10.net.minecraft.item.Item wood;
    private static legacyconnector.v1_12_2.net.minecraft.item.Item plank;
    private static LegacyItemAdapter woodItem;
    private static Legacy1122Item plankItem;
    private static final Map<java.lang.reflect.Field, Object> BEFORE = new HashMap<>();

    @BeforeAll
    static void open() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
        wood = new legacyconnector.v1_7_10.net.minecraft.item.Item().setHasSubtypes(true);
        woodItem = new LegacyItemAdapter(wood, 0, new net.minecraft.world.item.Item.Properties());
        wood.mcc$variants.put(0, woodItem);
        plank = new legacyconnector.v1_12_2.net.minecraft.item.Item().setHasSubtypes(true);
        plankItem = new Legacy1122Item(plank, 0, new net.minecraft.world.item.Item.Properties());
        variants().put(plank, Map.of(0, plankItem));
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> variants() throws Exception {
        return (Map<Object, Object>) field(ItemBridge1122.class, "VARIANTS").get(null);
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws Exception {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void set(Class<?> owner, String name, Object value) throws Exception {
        var f = field(owner, name);
        BEFORE.putIfAbsent(f, f.get(null));
        f.set(null, value);
    }

    @AfterEach
    void asBefore() throws Exception {
        for (var e : BEFORE.entrySet()) e.getKey().set(null, e.getValue());
        BEFORE.clear();
    }

    @AfterAll
    static void close() throws Exception {
        if (plank != null) variants().remove(plank);
        if (items != null) items.restore();
    }

    private static BlocksLevel level(Recipe<?> recipe) throws ReflectiveOperationException {
        BlocksLevel level = BlocksLevel.of(Map.of());
        level.recipes = new RecipeManager(RegistryAccess.EMPTY);
        level.recipes.replaceRecipes(List.of(new RecipeHolder<>(ID, recipe)));
        return level;
    }

    private static ShapedRecipe two(net.minecraft.world.item.Item of) {
        return new ShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(Map.of('X', Ingredient.of(of)), "XX"), new ItemStack(Items.DIAMOND));
    }

    private static CraftingInput grid(ItemStack a, ItemStack b) {
        return CraftingInput.of(2, 1, List.of(a, b));
    }

    /** The last recipe given to the bridge, as the one {@link #ID} was made from. */
    private static void bridged() throws Exception {
        List<?> all = new ArrayList<>((List<?>) field(RecipeBridge.class, "RECIPES").get(null));
        set(RecipeBridge.class, "specOf", Map.of(ID, all.get(all.size() - 1)));
    }

    private static ItemStack wood(int meta) {
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, meta));
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack diamond() {
        return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond);
    }

    @Test
    void aGridOf1710() throws Exception {
        RecipeBridge.addShaped(diamond(), new Object[] {"XX", 'X', new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, 0)}, true);
        bridged();
        var recipe = two(woodItem);
        var level = level(recipe);
        var other = grid(wood(0), wood(3));
        assertTrue(recipe.matches(other, level) || UnlistedKinds.refused(recipe, other, level), "the ingredient names the item alone");
        assertTrue(UnlistedKinds.refused(recipe, other, level), "1.7.10 compared the metadata");
        assertFalse(UnlistedKinds.refused(recipe, grid(wood(0), wood(0)), level));
    }

    @Test
    void anyKindIsAnyKind() throws Exception {
        RecipeBridge.addShaped(diamond(), new Object[] {"XX", 'X', new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, 32767)}, true);
        bridged();
        var recipe = two(woodItem);
        assertFalse(UnlistedKinds.refused(recipe, grid(wood(0), wood(3)), level(recipe)));
    }

    /** An empty column at the recipe's edge is cut off in the present game: the old recipe is asked at every place of the grid. */
    @Test
    void whereverTheGridStands() throws Exception {
        RecipeBridge.addShaped(diamond(), new Object[] {" XX", 'X', new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, 3)}, false);
        bridged();
        var recipe = two(woodItem);
        assertFalse(UnlistedKinds.refused(recipe, grid(wood(3), wood(3)), level(recipe)));
        assertTrue(UnlistedKinds.refused(recipe, grid(wood(3), wood(4)), level(recipe)));
    }

    @Test
    void aFurnaceOf1710() throws Exception {
        RecipeBridge.addSmelting(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, 0), diamond(), 0.1F);
        bridged();
        var recipe = new SmeltingRecipe("", CookingBookCategory.MISC, Ingredient.of(woodItem), new ItemStack(Items.DIAMOND), 0.1F, 200);
        var level = level(recipe);
        assertTrue(UnlistedKinds.refused(recipe, new SingleRecipeInput(wood(3)), level));
        assertFalse(UnlistedKinds.refused(recipe, new SingleRecipeInput(wood(0)), level));
    }

    private static ItemStack plank(int meta) {
        return Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(plank, 1, meta));
    }

    @Test
    void aGridAndAFurnaceOf1122() throws Exception {
        var in = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(plank, 1, 0);
        var out = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND);
        var old = new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes(2, 1,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] {in, in}, out);
        set(RecipeBridge1122.class, "craftingIds", Map.of(ID, old));
        var recipe = two(plankItem);
        var level = level(recipe);
        assertTrue(UnlistedKinds.carried(plank(3)));
        assertTrue(UnlistedKinds.refused(recipe, grid(plank(0), plank(3)), level));
        assertFalse(UnlistedKinds.refused(recipe, grid(plank(0), plank(0)), level));

        set(RecipeBridge1122.class, "smeltingIds", Map.of(in, ID));
        var smelting = new SmeltingRecipe("", CookingBookCategory.MISC, Ingredient.of(plankItem), new ItemStack(Items.DIAMOND), 0.1F, 200);
        assertTrue(UnlistedKinds.refused(smelting, new SingleRecipeInput(plank(3)), level(smelting)));
        assertFalse(UnlistedKinds.refused(smelting, new SingleRecipeInput(plank(0)), level(smelting)));
    }

    /** Where the items lie is known: the old recipe is asked there and in a grid of that size, the player's 2x2 as well. */
    @Test
    void aKnownPlaceIsTheOnlyOneAsked() throws Exception {
        RecipeBridge.addShaped(diamond(), new Object[] {"  ", "XX", 'X', new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(wood, 1, 3)}, false);
        bridged();
        var recipe = two(woodItem);
        var level = level(recipe);
        for (int side = 2; side <= 3; side++) {
            assertFalse(UnlistedKinds.refused(recipe, PlacedInput.of(side, side, side, wood(3), side + 1, wood(3)), level), "the second row of " + side);
            assertTrue(UnlistedKinds.refused(recipe, PlacedInput.of(side, side, 0, wood(3), 1, wood(3)), level), "no empty row above, " + side);
            assertTrue(UnlistedKinds.refused(recipe, PlacedInput.of(side, side, side, wood(3), side + 1, wood(4)), level), "another kind, " + side);
        }
        assertFalse(UnlistedKinds.refused(recipe, grid(wood(3), wood(3)), level), "the place is not known");
    }

    @Test
    void aKnownPlaceIn1122() throws Exception {
        var in = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(plank, 1, 3);
        var out = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND);
        var none = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        set(RecipeBridge1122.class, "craftingIds", Map.of(ID, new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes(2, 2,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] {none, none, in, in}, out)));
        var recipe = two(plankItem);
        var level = level(recipe);
        for (int side = 2; side <= 3; side++) {
            assertFalse(UnlistedKinds.refused(recipe, PlacedInput.of(side, side, side, plank(3), side + 1, plank(3)), level), "the second row of " + side);
            assertTrue(UnlistedKinds.refused(recipe, PlacedInput.of(side, side, 0, plank(3), 1, plank(3)), level), "no empty row above, " + side);
        }
        assertFalse(UnlistedKinds.refused(recipe, grid(plank(3), plank(3)), level), "the place is not known");
    }

    /** A recipe no old mod made is the present game's business. */
    @Test
    void aRecipeOfTheGameKeepsItsRule() throws Exception {
        set(RecipeBridge.class, "specOf", Map.of());
        var recipe = two(woodItem);
        assertFalse(UnlistedKinds.refused(recipe, grid(wood(0), wood(3)), level(recipe)));
    }
}
