package legacyconnector.v1_7_10.minetweaker.mc1710.item;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.minetweaker.MineTweakerAPI;
import legacyconnector.v1_7_10.minetweaker.api.item.IIngredient;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemDefinition;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemStack;
import legacyconnector.v1_7_10.minetweaker.api.item.WeightedItemStack;
import legacyconnector.v1_7_10.minetweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_7_10.minetweaker.api.oredict.IOreDictEntry;
import legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC;
import legacyconnector.v1_7_10.minetweaker.mc1710.liquid.MCLiquidStack;
import legacyconnector.v1_7_10.minetweaker.mc1710.oredict.MCOreDictEntry;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/**
 * A legacy item stack seen through MineTweaker 3's {@code IItemStack}. The legacy stack stays intact until a native consumer
 * asks for it (see {@code MineTweakerMC.toModern}); a damage of {@link OreDictionary#WILDCARD_VALUE} means "any damage".
 * Item-level setters (max stack size, durability, hardness) are accepted and ignored: they were ZenScript property writes
 * and have no native counterpart on a registered item.
 */
public class MCItemStack implements IItemStack {
    private final ItemStack stack;
    /** Any amount matches. */
    private final boolean wildcardSize;

    /** Keeps a copy: what the caller does to its stack afterwards does not change this one. */
    public MCItemStack(ItemStack stack) {
        this(stack, false);
    }

    public MCItemStack(ItemStack stack, boolean wildcardSize) {
        if (stack == null) throw new IllegalArgumentException("stack cannot be null");
        this.stack = stack.copy();
        this.wildcardSize = wildcardSize;
    }

    public ItemStack getStack() { return stack; }

    @Override public Object getInternal() { return stack; }
    @Override public int getAmount() { return stack.mcc$count(); }
    @Override public List<IItemStack> getItems() { return List.of(this); }

    @Override
    public IItemDefinition getDefinition() {
        Item item = stack.getItem();
        String id = Item.itemRegistry.getNameForObject(item);
        return new IItemDefinition() {
            @Override public String getId() { return id; }
            @Override public String getName() { return item.getUnlocalizedName(); }
            @Override public IItemStack makeStack(int meta) { return new MCItemStack(new ItemStack(item, 1, meta)); }
            @Override public List<IOreDictEntry> getOres() { return MCItemStack.this.getOres(); }
        };
    }

    @Override public String getName() { return stack.getUnlocalizedName(); }
    @Override public String getDisplayName() { return stack.getDisplayName(); }
    @Override public void setDisplayName(String name) { stack.setStackDisplayName(name); }
    @Override public int getMaxStackSize() { return stack.getMaxStackSize(); }
    @Override public void setMaxStackSize(int size) { /* item property: no native counterpart */ }
    @Override public float getBlockHardness() { return 0F; }
    @Override public void setBlockHardness(float hardness) { /* block property: no native counterpart */ }
    @Override public int getDamage() { return stack.getItemDamage(); }
    @Override public int getMaxDamage() { return stack.getMaxDamage(); }
    @Override public void setMaxDamage(int damage) { /* item property: no native counterpart */ }
    @Override public ILiquidStack getLiquid() {
        FluidStack liquid = FluidContainerRegistry.getFluidForFilledItem(stack);
        return liquid == null ? null : new MCLiquidStack(liquid);
    }

    @Override public IItemStack amount(int amount) { return withAmount(amount); }
    @Override public WeightedItemStack percent(float chance) { return new WeightedItemStack(this, chance / 100F); }
    @Override public WeightedItemStack weight(float chance) { return new WeightedItemStack(this, chance); }

    @Override
    public IIngredient anyDamage() {
        return withDamage(OreDictionary.WILDCARD_VALUE);
    }

    @Override
    public IItemStack withDamage(int damage) {
        if (stack.getItem().getHasSubtypes()) {
            MineTweakerAPI.logWarning("subitems don't have damaged states");
            return this;
        }
        ItemStack copy = stack.copy();
        copy.setItemDamage(damage);
        return new MCItemStack(copy);
    }

    @Override
    public IItemStack withAmount(int amount) {
        ItemStack copy = stack.copy();
        copy.mcc$setCount(amount);
        return new MCItemStack(copy);
    }

    @Override
    public IItemStack anyAmount() {
        ItemStack copy = stack.copy();
        copy.mcc$setCount(1);
        return new MCItemStack(copy, true);
    }

    @Override
    public List<IOreDictEntry> getOres() {
        List<IOreDictEntry> out = new ArrayList<>();
        for (int id : OreDictionary.getOreIDs(stack)) {
            out.add(new MCOreDictEntry(id));
        }
        return out;
    }

    /** The same item, at least as many (unless any amount will do), and the same damage where the item's damage tells things apart. */
    @Override
    public boolean matches(IItemStack item) {
        ItemStack other = MineTweakerMC.getItemStack(item);
        return other != null && other.getItem() == stack.getItem()
                && (wildcardSize || other.mcc$count() >= stack.mcc$count())
                && (stack.getItemDamage() == OreDictionary.WILDCARD_VALUE || stack.getItemDamage() == other.getItemDamage()
                        || !stack.getHasSubtypes() && !stack.getItem().isDamageable());
    }

    /** The same item and damage (the other may be the wildcard), whatever the amount. As in MineTweaker the tags' values count where both have the same keys. */
    @Override
    public boolean matchesExact(IItemStack item) {
        ItemStack other = MineTweakerMC.getItemStack(item);
        if (other == null) return false;
        NBTTagCompound mine = stack.getTagCompound(), its = other.getTagCompound();
        if ((mine == null) != (its == null)) return false;
        if (mine != null && mine.getKeySet().equals(its.getKeySet()) && !mine.equals(its)) return false;
        return stack.getItem() == other.getItem() && (other.getItemDamage() == OreDictionary.WILDCARD_VALUE || stack.getItemDamage() == other.getItemDamage());
    }

    @Override public boolean contains(IIngredient ingredient) {
        List<IItemStack> items = ingredient.getItems();
        return items != null && items.size() == 1 && matches(items.get(0));
    }

    @Override public boolean equals(Object o) {
        return o instanceof MCItemStack m && stack.getItem() == m.stack.getItem() && stack.getItemDamage() == m.stack.getItemDamage()
                && stack.mcc$count() == m.stack.mcc$count() && wildcardSize == m.wildcardSize && ItemStack.areItemStackTagsEqual(stack, m.stack);
    }

    @Override public int hashCode() { return java.util.Objects.hash(stack.getItem(), stack.getItemDamage(), stack.mcc$count(), wildcardSize); }

    @Override public String toString() {
        int damage = stack.getItemDamage();
        return "<" + Item.itemRegistry.getNameForObject(stack.getItem()) + (damage == OreDictionary.WILDCARD_VALUE ? ":*" : damage > 0 ? ":" + damage : "") + ">";
    }
}
