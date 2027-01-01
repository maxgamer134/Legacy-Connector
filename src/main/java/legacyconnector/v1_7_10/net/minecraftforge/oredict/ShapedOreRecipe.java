package legacyconnector.v1_7_10.net.minecraftforge.oredict;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Shaped recipe whose ingredients may be ore dictionary names. Never evaluated by the modern game: registering
 * it through GameRegistry translates the pattern into a data-driven {@code minecraft:crafting_shaped} recipe.
 */
public class ShapedOreRecipe implements IRecipe {
    // Forge's fields in Forge's order: read reflectively by recipe viewers, by name (Guide-API, NEI) and by number (Thaumcraft 3's recipe scan: 3, 4 and 5).
    private static final int MAX_CRAFT_GRID_WIDTH = 3;
    private static final int MAX_CRAFT_GRID_HEIGHT = 3;
    private final ItemStack output;
    private Object[] input;
    private int width;
    private int height;
    private boolean mirrored = true;
    /** Raw legacy recipe arguments, exactly as passed to the constructor. */
    public final Object[] mcc$args;

    public ShapedOreRecipe(Block result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(Item result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(ItemStack result, Object... recipe) {
        this.output = result.copy();
        Object[] args = recipe;
        if (args.length > 0 && args[0] instanceof Boolean b) {
            mirrored = b;
            // Forge: the flag may be followed by the whole recipe as ONE array (Railcraft's steel tools, armor and carts pass it so)
            if (args.length == 2 && args[1] instanceof Object[] nested && !(nested instanceof String[])) {
                args = nested;
            } else {
                Object[] rest = new Object[args.length - 1];
                System.arraycopy(args, 1, rest, 0, rest.length);
                args = rest;
            }
        }
        this.mcc$args = args;
        parseLayout(args);
    }

    private void parseLayout(Object[] args) {
        int i = 0;
        java.util.List<String> rows = new java.util.ArrayList<>();
        if (args.length > 0 && args[0] instanceof Object[] arr) {
            for (Object o : arr) rows.add(String.valueOf(o));
            i = 1;
        } else {
            while (i < args.length && args[i] instanceof String row) {
                rows.add(row);
                i++;
            }
        }
        java.util.Map<Character, Object> key = new java.util.HashMap<>();
        for (; i + 1 < args.length; i += 2) {
            if (!(args[i] instanceof Character c)) continue;
            Object v = args[i + 1];
            if (v instanceof Block b) v = new ItemStack(b, 1, 32767);
            else if (v instanceof Item it) v = new ItemStack(it, 1, 32767);
            else v = OreDictionary.mcc$ingredient(v);
            key.put(c, v);
        }
        for (String row : rows) width = Math.max(width, row.length());
        height = rows.size();
        input = new Object[width * height];
        mcc$built = new java.util.IdentityHashMap<>();
        for (int y = 0; y < height; y++) {
            String row = rows.get(y);
            for (int x = 0; x < row.length(); x++) {
                Object v = key.get(row.charAt(x));
                Object held = v instanceof String name ? OreDictionary.mcc$view(name) : v;
                input[y * width + x] = held;
                if (held != null) mcc$built.put(held, v);
            }
        }
        mcc$initial = input.clone();
    }

    public ShapedOreRecipe setMirrored(boolean mirror) {
        mirrored = mirror;
        return this;
    }

    /**
     * The grid as Forge kept it, and the array itself: item stacks, and for an ore name the dictionary's list of its stacks. A mod writes
     * other ingredients into it.
     */
    public Object[] getInput() {
        return input;
    }

    /** Each element the constructor put into {@link #input} with the argument it stands for, and the grid as it was then. */
    private java.util.Map<Object, Object> mcc$built;
    private Object[] mcc$initial;

    /** A digest of which objects the grid holds, to notice that a mod wrote into it. */
    public int mcc$inputHash() {
        int h = 1;
        for (Object o : input) h = h * 31 + System.identityHashCode(o);
        return h;
    }

    /** Null while the grid is what the constructor was given, else the ingredient each cell holds now, as a recipe argument. */
    public Object[] mcc$writtenInput() {
        // a mod may also put a whole other array into the field
        boolean same = input.length == mcc$initial.length;
        for (int i = 0; i < input.length && same; i++) same = input[i] == mcc$initial[i];
        if (same) return null;
        Object[] out = new Object[input.length];
        for (int i = 0; i < out.length; i++) out[i] = OreDictionary.mcc$argument(input[i], mcc$built);
        return out;
    }

    /** For a view of the game's recipe: per cell what the game's takes besides the stacks shown here (null: nothing). Only matching reads it. */
    private java.util.List<java.util.List<ItemStack>> mcc$also;

    public void mcc$alsoTakes(java.util.List<java.util.List<ItemStack>> perCell) {
        mcc$also = perCell;
    }

    /** Whether the cell takes the stack as one of those; no longer when a mod wrote another ingredient into it. */
    private boolean mcc$alsoTaken(Object[] grid, int cell, ItemStack slot) {
        return mcc$also != null && cell < mcc$initial.length && grid[cell] == mcc$initial[cell] && OreDictionary.mcc$oneOf(mcc$also.get(cell), slot);
    }

    /** The grid width and height Forge kept in private fields (NEI read them by reflection to lay a shaped ore recipe out). */
    public int mcc$width() {
        return width;
    }

    public int mcc$height() {
        return height;
    }

    public static Object[] getInput(ShapedOreRecipe recipe) {
        return recipe.getInput();
    }

    public boolean mcc$mirrored() {
        return mirrored;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return output.copy();
    }

    /** Forge's: the size of the grid the recipe spans (a 1x3 recipe is 3), which mods use to walk {@link #getInput()}. */
    @Override
    public int getRecipeSize() {
        return input.length;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }

    /**
     * Forge's matching. The modern game never evaluates this object (a registered recipe becomes a data pack recipe), but legacy code that
     * matches recipes itself does (MFR's Liquicrafter, auto-crafters, recipe-derived values), and used to find no ore-dictionary recipe at all.
     */
    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        Object[] grid = input;
        for (int x = 0; x <= 3 - width; x++) {
            for (int y = 0; y <= 3 - height; y++) {
                if (checkMatch(inv, grid, x, y, false)) return true;
                if (mirrored && checkMatch(inv, grid, x, y, true)) return true;
            }
        }
        return false;
    }

    private boolean checkMatch(InventoryCrafting inv, Object[] grid, int startX, int startY, boolean mirror) {
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                int subX = x - startX;
                int subY = y - startY;
                Object target = null;
                int cell = -1;
                if (subX >= 0 && subY >= 0 && subX < width && subY < height) {
                    cell = mirror ? width - subX - 1 + subY * width : subX + subY * width;
                    target = grid[cell];
                }
                ItemStack slot = inv.getStackInRowAndColumn(x, y);
                if (target instanceof ItemStack want) {
                    if (!OreDictionary.itemMatches(want, slot, false) && !mcc$alsoTaken(grid, cell, slot)) return false;
                } else if (target instanceof java.util.List<?> options) {
                    boolean matched = false;
                    for (Object o : options) {
                        if (o instanceof ItemStack item && OreDictionary.itemMatches(item, slot, false)) {
                            matched = true;
                            break;
                        }
                    }
                    if (!matched && !mcc$alsoTaken(grid, cell, slot)) return false;
                } else if (target == null && slot != null) {
                    return false;
                }
            }
        }
        return true;
    }
}
