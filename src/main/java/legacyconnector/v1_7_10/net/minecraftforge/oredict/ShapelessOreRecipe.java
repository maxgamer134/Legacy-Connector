package legacyconnector.v1_7_10.net.minecraftforge.oredict;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Shapeless counterpart of {@link ShapedOreRecipe}; translated to {@code minecraft:crafting_shapeless}. */
public class ShapelessOreRecipe implements IRecipe {
    private final ItemStack output;
    public final Object[] mcc$args;

    // Forge's private field, read reflectively by recipe viewers.
    private final java.util.ArrayList<Object> input = new java.util.ArrayList<>();
    /** Each element the constructor put into {@link #input} with the argument it stands for, and the list as it was then. */
    private final java.util.Map<Object, Object> mcc$built = new java.util.IdentityHashMap<>();
    private final Object[] mcc$initial;

    public ShapelessOreRecipe(Block result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(Item result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(ItemStack result, Object... recipe) {
        this.output = result.copy();
        this.mcc$args = recipe;
        for (Object o : recipe) {
            Object held;
            if (o instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b) held = new ItemStack(b, 1, 32767);
            else if (o instanceof Item it) held = new ItemStack(it, 1, 32767);
            else held = OreDictionary.mcc$ingredient(o);
            Object value = held;
            if (held instanceof String name) held = OreDictionary.mcc$view(name);
            input.add(held);
            if (held != null) mcc$built.put(held, value);
        }
        this.mcc$initial = input.toArray();
    }

    /** Forge's list itself: a mod changes what the recipe takes by changing it. An ore name is in it as the dictionary's list of its stacks. */
    public java.util.ArrayList<Object> getInput() {
        return input;
    }

    /** A digest of which objects the recipe holds, to notice that a mod changed them. */
    public int mcc$inputHash() {
        int h = input.size();
        for (Object o : input) h = h * 31 + System.identityHashCode(o);
        return h;
    }

    /** Null while the list is what the constructor was given, else the ingredients it holds now, as recipe arguments. */
    public java.util.List<Object> mcc$writtenInput() {
        boolean same = input.size() == mcc$initial.length;
        for (int i = 0; i < mcc$initial.length && same; i++) same = input.get(i) == mcc$initial[i];
        if (same) return null;
        java.util.List<Object> out = new java.util.ArrayList<>(input.size());
        for (Object o : input) out.add(OreDictionary.mcc$argument(o, mcc$built));
        return out;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return input.size();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }

    /** For a view of the game's recipe: per ingredient what the game's takes besides the stacks shown here (null: nothing). Only matching reads it. */
    private java.util.Map<Object, java.util.List<ItemStack>> mcc$also;

    public void mcc$alsoTakes(java.util.List<java.util.List<ItemStack>> perIngredient) {
        mcc$also = new java.util.IdentityHashMap<>();
        for (int i = 0; i < perIngredient.size() && i < mcc$initial.length; i++) {
            if (perIngredient.get(i) != null) mcc$also.put(mcc$initial[i], perIngredient.get(i));
        }
    }

    /** Forge's matching (see {@link ShapedOreRecipe#matches}): every non-empty slot must use up one distinct ingredient, none may be left over. */
    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        java.util.ArrayList<Object> required = new java.util.ArrayList<>(input);
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack slot = inv.getStackInSlot(i);
            if (slot == null) continue;
            boolean inRecipe = false;
            for (java.util.Iterator<Object> it = required.iterator(); it.hasNext();) {
                Object next = it.next();
                boolean match = false;
                if (next instanceof ItemStack want) match = OreDictionary.itemMatches(want, slot, false);
                else if (next instanceof java.util.List<?> options) {
                    for (Object o : options) {
                        if (o instanceof ItemStack item && OreDictionary.itemMatches(item, slot, false)) {
                            match = true;
                            break;
                        }
                    }
                }
                if (!match && mcc$also != null) match = OreDictionary.mcc$oneOf(mcc$also.get(next), slot);
                if (match) {
                    inRecipe = true;
                    it.remove();
                    break;
                }
            }
            if (!inRecipe) return false;
        }
        return required.isEmpty();
    }
}
