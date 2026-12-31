package legacyconnector.v1_12_2.net.minecraft.item.crafting;

import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;

public class ShapelessRecipes extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe, org.kylebeep.legacyconnector.v1_12_2.bridge.ListedGrid1122 {
    private final ItemStack recipeOutput;
    public final NonNullList<Ingredient> recipeItems;
    private final String group;
    /** Forge: no ingredient matches by more than the item (subclasses of mods read it by reflection: Placebo's fast recipes, #393). */
    private final boolean isSimple;

    /** 1.11.2: the ingredients were a list of stacks (each one exact item, with its metadata) and there was no group. */
    public ShapelessRecipes(ItemStack output, java.util.List<ItemStack> ingredients) {
        this("", output, mcc$ingredients(ingredients));
    }

    /** 1.11.2 and older {@code recipeItems} ({@code List<ItemStack>}; a legacy mod's read of the field is rewritten to this): each slot's first stack, EMPTY for none. */
    public java.util.List<ItemStack> mcc$recipeItems1112() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (Ingredient ing : recipeItems) {
            ItemStack[] stacks = ing == null ? new ItemStack[0] : ing.mcc$listedStacks();
            out.add(stacks.length == 0 ? ItemStack.EMPTY : stacks[0]);
        }
        return out;
    }

    private static NonNullList<Ingredient> mcc$ingredients(java.util.List<ItemStack> stacks) {
        NonNullList<Ingredient> out = NonNullList.create();
        if (stacks != null) for (ItemStack s : stacks) out.add(Ingredient.fromStacks(org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient(s)));
        return out;
    }

    public ShapelessRecipes(String group, ItemStack output, NonNullList<Ingredient> ingredients) {
        this.group = group;
        this.recipeOutput = output;
        this.recipeItems = ingredients;
        boolean simple = true;
        if (ingredients != null) for (Ingredient i : ingredients) simple &= i == null || i.isSimple();
        this.isSimple = simple;
    }

    @Override
    public String getGroup() {
        return group;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return recipeOutput;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return recipeItems;
    }

    @Override
    public boolean canFit(int width, int height) {
        return width * height >= recipeItems.size();
    }

    /** Whether the grid's stacks match the ingredients one to one, in any order. */
    @Override
    public boolean matches(InventoryCrafting inv, World worldIn) {
        return mcc$matches(inv, recipeItems);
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
        return recipeItems;
    }

    /** The comparison of a list with the grid, the same in the game's recipe and Forge's. */
    public static boolean mcc$matches(InventoryCrafting inv, NonNullList<Ingredient> recipeItems) {
        java.util.List<ItemStack> inputs = new java.util.ArrayList<>();
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack s = inv.getStackInSlot(i);
            if (!s.isEmpty()) inputs.add(s);
        }
        return inputs.size() == recipeItems.size() && legacyconnector.v1_12_2.net.minecraftforge.common.util.RecipeMatcher.findMatches(inputs, recipeItems) != null;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return recipeOutput.copy();
    }

    /** A shapeless recipe from its JSON file. */
    public static ShapelessRecipes deserialize(com.google.gson.JsonObject json) {
        String group = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "group", "");
        NonNullList<Ingredient> ingredients = NonNullList.create();
        for (var element : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "ingredients")) {
            Ingredient ingredient = ShapedRecipes.deserializeIngredient(element);
            if (ingredient != Ingredient.EMPTY) ingredients.add(ingredient);
        }
        if (ingredients.isEmpty()) throw new com.google.gson.JsonParseException("No ingredients for shapeless recipe");
        if (ingredients.size() > 9) throw new com.google.gson.JsonParseException("Too many ingredients for shapeless recipe");
        return new ShapelessRecipes(group, ShapedRecipes.deserializeItem(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "result"), true), ingredients);
    }
}
