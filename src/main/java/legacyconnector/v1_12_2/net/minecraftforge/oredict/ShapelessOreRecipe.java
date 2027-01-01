package legacyconnector.v1_12_2.net.minecraftforge.oredict;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ListedGrid1122;

/** A shapeless recipe whose ingredients may be ore dictionary names. As in every Forge no {@code ShapelessRecipes}, see {@link ShapedOreRecipe}. */
public class ShapelessOreRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe, ListedGrid1122 {
    /** The 1.12 field names mods read; in Forge's order, some read them by number. */
    protected ItemStack output = ItemStack.EMPTY;
    protected NonNullList<Ingredient> input = NonNullList.create();
    protected ResourceLocation group;
    /** Whether every ingredient is a simple item match (vanilla's faster matcher could be used). */
    protected boolean isSimple = true;

    /** 1.11.2 (no recipe groups): the same recipe without a group, as 1.12's constructors make it for a null group. */
    public ShapelessOreRecipe(Block result, Object... recipe) {
        this((ResourceLocation) null, new ItemStack(result), recipe);
    }

    /** 1.11.2, see above. */
    public ShapelessOreRecipe(Item result, Object... recipe) {
        this((ResourceLocation) null, new ItemStack(result), recipe);
    }

    /** 1.11.2, see above. */
    public ShapelessOreRecipe(ItemStack result, Object... recipe) {
        this((ResourceLocation) null, result, recipe);
    }

    public ShapelessOreRecipe(ResourceLocation group, Block result, Object... recipe) {
        this(group, new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(ResourceLocation group, Item result, Object... recipe) {
        this(group, new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(ResourceLocation group, ItemStack result, Object... recipe) {
        this.group = group;
        this.output = result.copy();
        for (Object o : recipe) {
            Ingredient ing = CraftingHelper.mcc$ingredient(o);
            if (ing == null) throw new RuntimeException("Invalid shapeless ore recipe: " + java.util.Arrays.toString(recipe) + ", " + output);
            input.add(ing);
            isSimple &= ing.isSimple();
        }
    }

    public ShapelessOreRecipe(ResourceLocation group, NonNullList<Ingredient> input, ItemStack result) {
        this.group = group;
        this.output = result.copy();
        this.input = input;
        for (Ingredient i : input) isSimple &= i.isSimple();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return output.copy();
    }

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        return ShapelessRecipes.mcc$matches(inv, input);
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
        return width * height >= input.size();
    }

    @Override
    public boolean mcc$shaped() {
        return false;
    }

    @Override
    public int mcc$width() {
        return 0;
    }

    @Override
    public int mcc$height() {
        return 0;
    }

    @Override
    public NonNullList<Ingredient> mcc$items() {
        return input;
    }

    /** Forge: a shapeless ore recipe from its JSON (mods' recipe factories build on it). */
    public static ShapelessOreRecipe factory(legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext context, com.google.gson.JsonObject json) {
        com.google.gson.JsonObject copy = json.deepCopy();
        copy.addProperty("type", "forge:ore_shapeless");
        return (ShapelessOreRecipe) legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getRecipe(copy, context);
    }

    /** 1.11.2's ingredients: stacks, or an ore's stacks as a list. */
    public legacyconnector.v1_12_2.net.minecraft.util.NonNullList<Object> getInput() {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<Object> out = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        for (var ing : getIngredients()) {
            Object o = ShapedOreRecipe.mcc$legacyInput(ing);
            if (o != null) out.add(o);
        }
        return out;
    }
}
