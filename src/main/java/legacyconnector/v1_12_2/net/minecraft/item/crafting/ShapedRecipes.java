package legacyconnector.v1_12_2.net.minecraft.item.crafting;

import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;

public class ShapedRecipes extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe, legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IShapedRecipe,
        org.kylebeep.legacyconnector.v1_12_2.bridge.ListedGrid1122 {
    public final int recipeWidth;
    public final int recipeHeight;
    public final NonNullList<Ingredient> recipeItems;
    protected final ItemStack recipeOutput;
    protected final String group;
    /** Up to 1.8 (private there, never set by the game; mods set it): the result takes the tag of the last ingredient that has one. */
    public boolean copyIngredientNBT;

    public ShapedRecipes(String group, int width, int height, NonNullList<Ingredient> ingredients, ItemStack result) {
        this.group = group;
        this.recipeWidth = width;
        this.recipeHeight = height;
        this.recipeItems = ingredients;
        this.recipeOutput = result;
    }

    /** The 1.9 to 1.11 constructor: a grid of stacks (null or empty for no ingredient) and the result. */
    public ShapedRecipes(int width, int height, ItemStack[] stacks, ItemStack result) {
        this("", width, height, mcc$ingredients(stacks), result);
    }

    private static NonNullList<Ingredient> mcc$ingredients(ItemStack[] stacks) {
        NonNullList<Ingredient> out = NonNullList.withSize(stacks == null ? 0 : stacks.length, Ingredient.EMPTY);
        for (int i = 0; stacks != null && i < stacks.length; i++) {
            ItemStack stack = org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient(stacks[i]);
            if (stack != null && !stack.isEmpty()) out.set(i, Ingredient.fromStacks(stack));
        }
        return out;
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
        return width >= recipeWidth && height >= recipeHeight;
    }

    /** Whether the grid holds the pattern anywhere in it (also mirrored), everything else empty. */
    @Override
    public boolean matches(InventoryCrafting inv, World worldIn) {
        for (int i = 0; i <= inv.getWidth() - recipeWidth; ++i) {
            for (int j = 0; j <= inv.getHeight() - recipeHeight; ++j) {
                if (checkMatch(inv, i, j, true)) return true;
                if (checkMatch(inv, i, j, false)) return true;
            }
        }
        return false;
    }

    /** 1.12's JSON ingredient reader (an item object or an array of them). */
    public static Ingredient deserializeIngredient(com.google.gson.JsonElement element) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(element,
                new legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext("minecraft"));
    }

    /** Whether the pattern placed at (x, y) of the grid (mirrored or not) matches. */
    protected boolean checkMatch(InventoryCrafting craftingInventory, int startX, int startY, boolean mirror) {
        return mcc$matchAt(recipeWidth, recipeHeight, recipeItems, craftingInventory, startX, startY, mirror);
    }

    /** The comparison of a pattern with the grid, the same in the game's recipe and Forge's. */
    public static boolean mcc$matchAt(int width, int height, NonNullList<Ingredient> items, InventoryCrafting craftingInventory, int startX, int startY, boolean mirror) {
        for (int i = 0; i < craftingInventory.getWidth(); ++i) {
            for (int j = 0; j < craftingInventory.getHeight(); ++j) {
                int k = i - startX;
                int l = j - startY;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = mirror ? items.get(width - k - 1 + l * width) : items.get(k + l * width);
                }
                if (!ingredient.apply(craftingInventory.getStackInRowAndColumn(i, j))) return false;
            }
        }
        return true;
    }

    @Override
    public boolean mcc$shaped() {
        return true;
    }

    @Override
    public int mcc$width() {
        return recipeWidth;
    }

    @Override
    public int mcc$height() {
        return recipeHeight;
    }

    @Override
    public NonNullList<Ingredient> mcc$items() {
        return recipeItems;
    }

    @Override
    public int getRecipeWidth() {
        return recipeWidth;
    }

    @Override
    public int getRecipeHeight() {
        return recipeHeight;
    }

    /** The pattern rows turned into a list of ingredients (row by row, keys looked up, spaces empty). */
    public static NonNullList<Ingredient> deserializeIngredients(String[] pattern, java.util.Map<String, Ingredient> keys, int patternWidth, int patternHeight) {
        NonNullList<Ingredient> list = NonNullList.withSize(patternWidth * patternHeight, Ingredient.EMPTY);
        java.util.Set<String> unused = new java.util.HashSet<>(keys.keySet());
        unused.remove(" ");
        for (int i = 0; i < pattern.length; ++i) {
            for (int j = 0; j < pattern[i].length(); ++j) {
                String s = pattern[i].substring(j, j + 1);
                Ingredient ingredient = keys.get(s);
                if (ingredient == null) throw new com.google.gson.JsonSyntaxException("Pattern references symbol '" + s + "' but it's not defined in the key");
                unused.remove(s);
                list.set(j + patternWidth * i, ingredient);
            }
        }
        if (!unused.isEmpty()) throw new com.google.gson.JsonSyntaxException("Key defines symbols that aren't used in pattern: " + unused);
        return list;
    }

    /** An item stack from recipe JSON ({@code item}, {@code data}, and {@code count} when useCount). */
    public static ItemStack deserializeItem(com.google.gson.JsonObject json, boolean useCount) {
        String name = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "item");
        legacyconnector.v1_12_2.net.minecraft.item.Item item = legacyconnector.v1_12_2.net.minecraft.item.Item.REGISTRY.getObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        if (item == null) {
            // an add-on's name for another version's mod's item (its mod's 1.12.2 name)
            ItemStack foreign = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.foreign(name,
                    legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "data", 0),
                    useCount ? legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "count", 1) : 1);
            if (foreign != null) return foreign;
            throw new com.google.gson.JsonSyntaxException("Unknown item '" + name + "'");
        }
        if (item.getHasSubtypes() && !json.has("data")) throw new com.google.gson.JsonParseException("Missing data for item '" + name + "'");
        int data = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "data", 0);
        int count = useCount ? legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "count", 1) : 1;
        return new ItemStack(item, count, data);
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        ItemStack result = getRecipeOutput().copy();
        if (copyIngredientNBT) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (!stack.isEmpty() && stack.hasTagCompound()) result.setTagCompound(stack.getTagCompound().copy());
            }
        }
        return result;
    }

    public int getWidth() {
        return recipeWidth;
    }

    public int getHeight() {
        return recipeHeight;
    }

    /** 1.11.2's {@code recipeItems} (an {@code ItemStack[]}; a 1.11.2 mod's read of the field is rewritten to this): each slot's first stack, EMPTY for none. */
    public ItemStack[] mcc$recipeItems1112() {
        ItemStack[] out = new ItemStack[recipeItems.size()];
        for (int i = 0; i < out.length; i++) {
            var ing = recipeItems.get(i);
            ItemStack[] stacks = ing == null ? new ItemStack[0] : ing.mcc$listedStacks();
            out[i] = stacks.length == 0 ? ItemStack.EMPTY : stacks[0];
        }
        return out;
    }

    /** A shaped recipe from its JSON file. */
    public static ShapedRecipes deserialize(com.google.gson.JsonObject json) {
        String group = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "group", "");
        java.util.Map<String, Ingredient> keys = deserializeKey(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "key"));
        String[] pattern = shrink(patternFromJson(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "pattern")));
        int width = pattern[0].length();
        int height = pattern.length;
        NonNullList<Ingredient> ingredients = deserializeIngredients(pattern, keys, width, height);
        return new ShapedRecipes(group, width, height, ingredients, deserializeItem(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "result"), true));
    }

    private static java.util.Map<String, Ingredient> deserializeKey(com.google.gson.JsonObject json) {
        java.util.Map<String, Ingredient> keys = new java.util.HashMap<>();
        for (var entry : json.entrySet()) {
            if (entry.getKey().length() != 1) throw new com.google.gson.JsonSyntaxException("Invalid key entry: '" + entry.getKey() + "' is an invalid symbol (must be 1 character only).");
            if (" ".equals(entry.getKey())) throw new com.google.gson.JsonSyntaxException("Invalid key entry: ' ' is a reserved symbol.");
            keys.put(entry.getKey(), deserializeIngredient(entry.getValue()));
        }
        keys.put(" ", Ingredient.EMPTY);
        return keys;
    }

    private static String[] patternFromJson(com.google.gson.JsonArray json) {
        String[] rows = new String[json.size()];
        if (rows.length > 3) throw new com.google.gson.JsonSyntaxException("Invalid pattern: too many rows, 3 is maximum");
        if (rows.length == 0) throw new com.google.gson.JsonSyntaxException("Invalid pattern: empty pattern not allowed");
        for (int i = 0; i < rows.length; ++i) {
            String row = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json.get(i), "pattern[" + i + "]");
            if (row.length() > 3) throw new com.google.gson.JsonSyntaxException("Invalid pattern: too many columns, 3 is maximum");
            if (i > 0 && rows[0].length() != row.length()) throw new com.google.gson.JsonSyntaxException("Invalid pattern: each row must be the same width");
            rows[i] = row;
        }
        return rows;
    }

    /** The pattern without its empty rows and columns around the edge. */
    static String[] shrink(String... rows) {
        int left = Integer.MAX_VALUE;
        int right = 0;
        int top = 0;
        int bottom = 0;
        for (int i = 0; i < rows.length; ++i) {
            String row = rows[i];
            int first = 0;
            while (first < row.length() && row.charAt(first) == ' ') ++first;
            int last = row.length() - 1;
            while (last >= 0 && row.charAt(last) == ' ') --last;
            left = Math.min(left, first);
            right = Math.max(right, last);
            if (last < 0) {
                if (top == i) ++top;
                ++bottom;
            } else {
                bottom = 0;
            }
        }
        if (rows.length == bottom) return new String[0];
        String[] out = new String[rows.length - bottom - top];
        for (int i = 0; i < out.length; ++i) out[i] = rows[i + top].substring(left, right + 1);
        return out;
    }
}
