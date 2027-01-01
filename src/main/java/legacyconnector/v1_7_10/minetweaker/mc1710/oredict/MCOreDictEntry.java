package legacyconnector.v1_7_10.minetweaker.mc1710.oredict;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.minetweaker.IUndoableAction;
import legacyconnector.v1_7_10.minetweaker.MineTweakerAPI;
import legacyconnector.v1_7_10.minetweaker.api.item.IIngredient;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemStack;
import legacyconnector.v1_7_10.minetweaker.api.item.IngredientStack;
import legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC;
import legacyconnector.v1_7_10.minetweaker.api.oredict.IOreDictEntry;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/** A name of the legacy ore dictionary, read live. Every change is an action, so a reload takes it back. */
public class MCOreDictEntry implements IOreDictEntry {
    private final int id;

    public MCOreDictEntry(Integer id) { this.id = id; }
    public MCOreDictEntry(String name) { this(OreDictionary.getOreID(name)); }

    @Override public String getName() { return OreDictionary.getOreName(id); }
    @Override public Object getInternal() { return getName(); }
    @Override public int getAmount() { return 1; }
    @Override public IIngredient amount(int amount) { return new IngredientStack(this, amount); }

    @Override
    public List<IItemStack> getItems() {
        List<IItemStack> out = new ArrayList<>();
        for (ItemStack stack : OreDictionary.getOres(id)) out.add(MineTweakerMC.getIItemStackWildcardSize(stack));
        return out;
    }

    @Override public boolean isEmpty() { return OreDictionary.getOres(id).isEmpty(); }

    @Override
    public IItemStack getFirstItem() {
        List<ItemStack> stacks = OreDictionary.getOres(id);
        return stacks.isEmpty() ? null : MineTweakerMC.getIItemStackWildcardSize(stacks.get(0));
    }

    @Override
    public boolean contains(IItemStack item) {
        for (ItemStack stack : OreDictionary.getOres(id)) if (MineTweakerMC.getIItemStackWildcardSize(stack).matches(item)) return true;
        return false;
    }

    @Override public boolean matches(IItemStack item) { return contains(item); }
    @Override public boolean matchesExact(IItemStack item) { return contains(item); }

    @Override
    public void add(IItemStack item) {
        ItemStack stack = MineTweakerMC.getItemStack(item);
        if (stack == null) return;
        String name = getName();
        change("Adding " + stack.getDisplayName() + " to ore dictionary entry " + name, "Removing " + stack.getDisplayName() + " from ore dictionary entry " + name, () -> OreDictionary.mcc$add(name, List.of(stack)));
    }

    @Override public void addItems(IItemStack[] items) { for (IItemStack item : items) add(item); }

    @Override
    public void addAll(IOreDictEntry other) {
        if (!(other instanceof MCOreDictEntry from)) {
            MineTweakerAPI.logError("not a valid entry");
            return;
        }
        change("Copying contents of ore dictionary entry " + from.getName() + " to " + getName(), "Removing contents of ore dictionary entry " + from.getName() + " from " + getName(),
                () -> OreDictionary.mcc$add(getName(), OreDictionary.getOres(from.id)));
    }

    @Override
    public void remove(IItemStack item) {
        for (ItemStack stack : OreDictionary.getOres(id)) {
            if (!item.matches(MineTweakerMC.getIItemStackWildcardSize(stack))) continue;
            takeOut(stack);
            return;
        }
        // not in the entry yet: scripts can run before the tags of this start are bound, and a tag must not bring in later what a script removes
        ItemStack stack = MineTweakerMC.getItemStack(item);
        if (stack != null && !stack.hasTagCompound()) takeOut(stack);
    }

    private void takeOut(ItemStack stack) {
        change("Removing " + stack.getDisplayName() + " from ore dictionary entry " + getName(), "Restoring " + stack.getDisplayName() + " to ore dictionary entry " + getName(),
                () -> OreDictionary.mcc$takeOut(getName(), List.of(stack)));
    }

    @Override public void removeItems(IItemStack[] items) { for (IItemStack item : items) remove(item); }

    @Override
    public void mirror(IOreDictEntry other) {
        if (!(other instanceof MCOreDictEntry from)) {
            MineTweakerAPI.logError("not a valid oredict entry");
            return;
        }
        change("Mirroring " + from.getName() + " to " + getName(), "Undoing mirror of " + from.getName() + " to " + getName(), () -> OreDictionary.mcc$mirror(getName(), from.getName()));
    }

    /** @param how makes the change and returns what undoes it */
    private static void change(String what, String back, Supplier<Runnable> how) {
        MineTweakerAPI.apply(new IUndoableAction() {
            private Runnable undo = () -> {};

            @Override public void apply() { undo = how.get(); }
            @Override public void undo() { undo.run(); }
            @Override public boolean canUndo() { return true; }
            @Override public String describe() { return what; }
            @Override public String describeUndo() { return back; }
            @Override public Object getOverrideKey() { return null; }
        });
    }

    @Override public String toString() { return "<ore:" + getName() + ">"; }
    @Override public int hashCode() { return id; }
    @Override public boolean equals(Object other) { return other instanceof MCOreDictEntry entry && entry.id == id; }
}
