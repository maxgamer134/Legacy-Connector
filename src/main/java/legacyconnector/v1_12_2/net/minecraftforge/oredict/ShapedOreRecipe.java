package legacyconnector.v1_12_2.net.minecraftforge.oredict;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IShapedRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ListedGrid1122;

/**
 * A shaped recipe whose ingredients may be ore dictionary names. As in every Forge no {@code ShapedRecipes}: mods that go through the game's shaped recipes
 * (nine equal inputs are a storage block) must not find these among them.
 */
public class ShapedOreRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IShapedRecipe, ListedGrid1122 {
    @Deprecated
    public static final int MAX_CRAFT_GRID_WIDTH = 3;
    @Deprecated
    public static final int MAX_CRAFT_GRID_HEIGHT = 3;
    /** The 1.12 field names mods read; in Forge's order, some read them by number. */
    protected ItemStack output = ItemStack.EMPTY;
    protected NonNullList<Ingredient> input = NonNullList.create();
    protected int width;
    protected int height;
    protected boolean mirrored = true;
    protected ResourceLocation group;

    /** 1.11.2 (no recipe groups): the same recipe without a group, as 1.12's constructors make it for a null group. */
    public ShapedOreRecipe(Block result, Object... recipe) {
        this((ResourceLocation) null, new ItemStack(result), recipe);
    }

    /** 1.11.2, see above. */
    public ShapedOreRecipe(Item result, Object... recipe) {
        this((ResourceLocation) null, new ItemStack(result), recipe);
    }

    /** 1.11.2, see above. */
    public ShapedOreRecipe(ItemStack result, Object... recipe) {
        this((ResourceLocation) null, result, recipe);
    }

    public ShapedOreRecipe(ResourceLocation group, Block result, Object... recipe) {
        this(group, new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(ResourceLocation group, Item result, Object... recipe) {
        this(group, new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(ResourceLocation group, ItemStack result, Object... recipe) {
        this(group, result, CraftingHelper.parseShaped(recipe));
    }

    public ShapedOreRecipe(ResourceLocation group, ItemStack result, CraftingHelper.ShapedPrimer primer) {
        this.output = result.copy();
        this.width = primer.width;
        this.height = primer.height;
        this.input = primer.input;
        this.mirrored = primer.mirrored;
        this.group = group;
    }

    @Override
    public boolean mcc$shaped() {
        return true;
    }

    @Override
    public int mcc$width() {
        return width;
    }

    @Override
    public int mcc$height() {
        return height;
    }

    @Override
    public NonNullList<Ingredient> mcc$items() {
        return input;
    }

    @Override
    public ItemStack getCraftingResult(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv) {
        return output.copy();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return input;
    }

    @Override
    public String getGroup() {
        return group == null ? "" : group.toString();
    }

    @Override
    public boolean canFit(int width, int height) {
        return width >= this.width && height >= this.height;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public boolean matches(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        for (int x = 0; x <= inv.getWidth() - width; x++) {
            for (int y = 0; y <= inv.getHeight() - height; ++y) {
                if (checkMatch(inv, x, y, false)) return true;
                if (mirrored && checkMatch(inv, x, y, true)) return true;
            }
        }
        return false;
    }

    protected boolean checkMatch(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv, int startX, int startY, boolean mirror) {
        return ShapedRecipes.mcc$matchAt(width, height, input, inv, startX, startY, mirror);
    }

    /** Whether the mirrored pattern makes it too. */
    public boolean mcc$mirrored() {
        return mirrored;
    }

    public ShapedOreRecipe setMirrored(boolean mirror) {
        this.mirrored = mirror;
        return this;
    }

    /** Forge IShapedRecipe: the pattern's width and height. */
    @Override
    public int getRecipeWidth() {
        return getWidth();
    }

    @Override
    public int getRecipeHeight() {
        return getHeight();
    }

    /** Forge: a shaped ore recipe from its JSON (mods' recipe factories build on it). */
    public static ShapedOreRecipe factory(legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext context, com.google.gson.JsonObject json) {
        com.google.gson.JsonObject copy = json.deepCopy();
        copy.addProperty("type", "forge:ore_shaped");
        return (ShapedOreRecipe) legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getRecipe(copy, context);
    }

    /** 1.11.2's grid: per slot the stack, the ore's stacks (a list) or null for an empty slot. */
    public Object[] getInput() {
        return mcc$objects(getIngredients());
    }

    /** The field {@code input} as it was up to 1.11.2, the same grid (a copy). Not through {@link #getInput}, which a recipe may answer with the field. */
    public static Object[] mcc$legacyGrid(ShapedOreRecipe recipe) {
        return mcc$objects(recipe.input);
    }

    private static Object[] mcc$objects(NonNullList<Ingredient> ings) {
        Object[] out = new Object[ings.size()];
        for (int i = 0; i < out.length; i++) out[i] = mcc$legacyInput(ings.get(i));
        return out;
    }

    /** One 1.12 ingredient as 1.11.2 held it. */
    static Object mcc$legacyInput(legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient ing) {
        if (ing == null) return null;
        if (ing instanceof OreIngredient ore) return OreDictionary.getOres(ore.mcc$ore());
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] stacks = ing.mcc$listedStacks();
        if (stacks.length == 0) return null;
        if (stacks.length == 1) return stacks[0];
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list =
                legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        java.util.Collections.addAll(list, stacks);
        return list;
    }
}
