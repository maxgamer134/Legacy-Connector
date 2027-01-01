package legacyconnector.v1_12_2.net.minecraftforge.oredict;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/** An ingredient of an ore dictionary name. */
public class OreIngredient extends Ingredient {
    private final String ore;
    /** Forge's own field, read by reflection: the ore dictionary's list itself. CraftTweaker looks for the name whose list this is. */
    private NonNullList<ItemStack> ores;
    /** The answer of {@link #getMatchingStacks} and the length of the ore's list it was made from. */
    private ItemStack[] array;
    private int size = -1;

    public OreIngredient(String ore) {
        super(0);
        this.ores = OreDictionary.mcc$view(ore); // the name exists from now on
        this.ore = ore;
        this.mcc$source = ore;
    }

    public String mcc$ore() {
        return ore;
    }

    /** Every stack of the ore, a wildcard as the item's subtypes; made again when the ore's list has another length, so ores registered later count. */
    @Override
    public ItemStack[] getMatchingStacks() {
        var ores = OreDictionary.getOres(ore);
        ItemStack[] known = array;
        if (known != null && size == ores.size()) return known;
        array = known = mcc$explode(ores).toArray(new ItemStack[0]);
        size = ores.size();
        return known;
    }

    @Override
    protected void invalidate() {
        array = null;
    }

    /**
     * The ore's stacks packed as the recipe book packs them, a wildcard as each of the item's subtypes, sorted; what the ore dictionary holds now, so ores
     * registered later count.
     */
    @Override
    public it.unimi.dsi.fastutil.ints.IntList getValidItemStacksPacked() {
        var packed = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (ItemStack s : mcc$explode(OreDictionary.getOres(ore))) packed.add(legacyconnector.v1_12_2.net.minecraft.client.util.RecipeItemHelper.pack(s));
        packed.sort(it.unimi.dsi.fastutil.ints.IntComparators.NATURAL_COMPARATOR);
        return packed;
    }

    @Override
    public boolean isSimple() {
        return true;
    }

    @Override
    public boolean apply(ItemStack input) {
        if (input == null || input.isEmpty()) return false;
        if (mcc$game != null) {
            Boolean taken = mcc$game.takes(input);
            // of the game's own items the cell knows what the recipe takes now, but not what a mod gave the ore name
            if (taken != null && (taken || !OreDictionary.mcc$addedByMod(ore, input))) return taken;
        }
        return OreDictionary.mcc$matches(ore, input);
    }
}
