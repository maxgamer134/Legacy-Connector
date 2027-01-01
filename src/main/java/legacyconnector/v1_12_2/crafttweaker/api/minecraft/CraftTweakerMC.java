package legacyconnector.v1_12_2.crafttweaker.api.minecraft;

import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_12_2.crafttweaker.CraftTweakerAPI;
import legacyconnector.v1_12_2.crafttweaker.api.item.IIngredient;
import legacyconnector.v1_12_2.crafttweaker.api.item.IItemStack;
import legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidDefinition;
import legacyconnector.v1_12_2.crafttweaker.api.liquid.ILiquidStack;
import legacyconnector.v1_12_2.crafttweaker.api.oredict.IOreDictEntry;
import legacyconnector.v1_12_2.crafttweaker.mc1120.item.MCItemStack;
import legacyconnector.v1_12_2.crafttweaker.mc1120.item.VanillaIngredient;
import legacyconnector.v1_12_2.crafttweaker.mc1120.liquid.MCLiquidStack;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IngredientNBT;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Stack conversion at the boundary between CraftTweaker add-ons and Minecraft. */
public final class CraftTweakerMC {
    private CraftTweakerMC() {}

    public static IOreDictEntry getOreDict(String name) {
        return new OreEntry(name);
    }

    private record OreEntry(String getName) implements IOreDictEntry {
        @Override public String toString() { return toCommandString(); }
    }

    public static ItemStack getItemStack(IItemStack value) {
        if (value == null) return ItemStack.EMPTY;
        Object internal = value.getInternal();
        if (internal instanceof ItemStack stack) return stack.copy();
        if (internal instanceof net.minecraft.world.item.ItemStack modern) return Stacks1122.fromModern(modern.copy());
        throw new IllegalArgumentException("Not a valid item stack: " + value);
    }

    public static ItemStack getItemStack(IIngredient value) {
        if (value == null) return ItemStack.EMPTY;
        List<IItemStack> alternatives = value.getItems();
        if (alternatives == null) alternatives = List.of(); // "any": it lists nothing
        if (alternatives.size() != 1) CraftTweakerAPI.logError("Not an ingredient with a single item: " + value);
        return alternatives.isEmpty() ? ItemStack.EMPTY : getItemStack(alternatives.getFirst());
    }

    public static IItemStack getIItemStack(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : new MCItemStack(stack);
    }

    /** Any quantity of the stack's item, see {@link IItemStack#anyAmount()}. */
    public static IItemStack getIItemStackWildcardSize(ItemStack stack) {
        return stack.isEmpty() ? null : new MCItemStack(stack, true);
    }

    public static IItemStack getIItemStackWildcardSize(Item item, int meta) {
        return item == null ? null : new MCItemStack(new ItemStack(item, 1, meta), true);
    }

    public static IItemStack getItemStack(Item item, int amount, int damage) {
        return getIItemStack(new ItemStack(item, amount, damage));
    }

    public static ItemStack[] getItemStacks(IItemStack... stacks) {
        return stacks == null ? null : getItemStacks(Arrays.asList(stacks));
    }

    public static ItemStack[] getItemStacks(List<IItemStack> stacks) {
        if (stacks == null) return null;
        ItemStack[] out = new ItemStack[stacks.size()];
        for (int i = 0; i < out.length; i++) {
            IItemStack value = stacks.get(i);
            if (value == null) out[i] = ItemStack.EMPTY;
            else if (value.getInternal() instanceof ItemStack stack && !stack.isEmpty()) out[i] = stack;
            else CraftTweakerAPI.logError("Invalid item stack: " + value);
        }
        return out;
    }

    public static IItemStack[] getIItemStacks(ItemStack... stacks) {
        return stacks == null ? null : getIItemStacks(Arrays.asList(stacks));
    }

    public static IItemStack[] getIItemStacks(List<ItemStack> stacks) {
        return stacks == null ? null : stacks.stream().map(CraftTweakerMC::getIItemStack).toArray(IItemStack[]::new);
    }

    /** The fluid of a script's liquid, as a stack of its own; null for none (or a liquid no mod registered). */
    public static FluidStack getLiquidStack(ILiquidStack value) {
        return value != null && value.getInternal() instanceof FluidStack stack ? stack.copy() : null;
    }

    public static FluidStack[] getLiquidStacks(ILiquidStack... values) {
        if (values == null) return null;
        return Arrays.stream(values).map(CraftTweakerMC::getLiquidStack).toArray(FluidStack[]::new);
    }

    public static ILiquidStack getILiquidStack(FluidStack stack) {
        return stack == null ? null : new MCLiquidStack(stack.copy());
    }

    public static Fluid getFluid(ILiquidDefinition definition) {
        return definition == null ? null : (Fluid) definition.getInternal();
    }

    /** The block an item places; air for an item that places none, null for no stack. */
    public static Block getBlock(IItemStack value) {
        return value == null ? null : Block.getBlockFromItem(getItemStack(value).getItem());
    }

    /** The recipe ingredient that fits what the script's ingredient fits; an empty slot for null. */
    public static Ingredient getIngredient(IIngredient value) {
        if (value == null) return Ingredient.EMPTY;
        if (value instanceof IOreDictEntry ore) return new OreIngredient(ore.getName());
        if (!(value instanceof IItemStack item)) return new VanillaIngredient(value);
        ItemStack stack = getItemStack(item);
        // an item no mod has: the original's empty slot would make the recipe cheaper, so this one fits nothing
        if (stack.isEmpty()) return Ingredient.merge(List.of());
        return item.hasTag() ? new IngredientNBT(stack) : Ingredient.fromStacks(stack);
    }

    /** Whether the script's item is the given stack; the count does not matter. The wildcard damage is the stack's (an ore entry's), not the script's. */
    public static boolean matches(IItemStack item, ItemStack stack) {
        return matches(item, stack, true);
    }

    public static boolean matches(IItemStack item, ItemStack stack, boolean wildcardSize) {
        // what today's game adds to a stack no script can name
        if (item != null && stack != null && org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(stack.getTagCompound()) != null) return matchesExact(item, stack);
        ItemStack own = getItemStack(item);
        return !own.isEmpty() && stack != null && !stack.isEmpty() && own.getItem() == stack.getItem()
                && (wildcardSize || own.getCount() >= stack.getCount())
                && (stack.getItemDamage() == OreDictionary.WILDCARD_VALUE || stack.getItemDamage() == own.getItemDamage()
                        || !stack.getHasSubtypes() && !stack.getItem().isDamageable());
    }

    /**
     * Same item and damage (or the script's wildcard), and both or neither with a tag. Two tags are compared value by value only when they have the same
     * keys: with different keys the original asks for nothing more.
     */
    public static boolean matchesExact(IItemStack item, ItemStack stack) {
        ItemStack own = getItemStack(item);
        NBTTagCompound tag = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(own.getTagCompound()), other = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(stack.getTagCompound());
        if ((tag == null) != (other == null)) return false;
        if (tag != null && tag.getKeySet().equals(other.getKeySet())) {
            for (String key : tag.getKeySet()) if (!tag.getTag(key).equals(other.getTag(key))) return false;
        }
        return own.getItem() == stack.getItem()
                && (own.mcc$rawDamage() == OreDictionary.WILDCARD_VALUE || own.mcc$rawDamage() == stack.mcc$rawDamage());
    }

    /** Accepts the stack exposed by CraftTweaker 21 IItemStack.getInternal(). */
    public static IItemStack fromModern(net.minecraft.world.item.ItemStack stack) {
        return MCItemStack.mcc$fromModern(stack);
    }

    /** Supplies a Minecraft stack suitable for CraftTweaker 21 IItemStack.of(stack). */
    public static net.minecraft.world.item.ItemStack toModern(IItemStack stack) {
        return stack instanceof MCItemStack value ? value.mcc$modern() : Stacks1122.toModern(getItemStack(stack));
    }
}
