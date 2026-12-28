package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Stands in for {@code net.minecraft.world.item.DyeableLeatherItem} (1.20.1): the colour of an item is the {@code dyed_color} component in 1.21.1. The default
 * colour of a stack without one is leather brown, as before.
 */
public interface LegacyDyeableLeatherItem {
    default boolean hasCustomColor(ItemStack stack) {
        return stack.has(DataComponents.DYED_COLOR);
    }

    default int getColor(ItemStack stack) {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        return dyed != null ? dyed.rgb() : 10511680;
    }

    default void clearColor(ItemStack stack) {
        stack.remove(DataComponents.DYED_COLOR);
    }

    default void setColor(ItemStack stack, int color) {
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color, true));
    }

    /**
     * {@code DyeableLeatherItem.dyeArmor(stack, dyes)}: mixes the colours as the crafting recipe did. 1.20.1 dyed any item that implements the interface
     * (a mod's coloured lens, backpack...), through its own {@code getColor}/{@code setColor}; 1.21.1's {@code DyedItemColor.applyDyes} answers an empty
     * stack for every item outside the {@code minecraft:dyeable} tag, so a legacy item gets 1.20.1's mix and the rest 1.21.1's.
     */
    public static ItemStack dyeArmor(ItemStack stack, java.util.List<net.minecraft.world.item.DyeItem> dyes) {
        if (!(stack.getItem() instanceof LegacyDyeableLeatherItem dyeable)) return DyedItemColor.applyDyes(stack, dyes);
        ItemStack result = stack.copyWithCount(1);
        int[] rgb = new int[3];
        int brightest = 0;
        int count = 0;
        if (dyeable.hasCustomColor(stack)) {
            int color = dyeable.getColor(result);
            int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
            brightest += Math.max(r, Math.max(g, b));
            rgb[0] += r;
            rgb[1] += g;
            rgb[2] += b;
            count++;
        }
        for (net.minecraft.world.item.DyeItem dye : dyes) {
            int color = dye.getDyeColor().getTextureDiffuseColor();
            int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
            brightest += Math.max(r, Math.max(g, b));
            rgb[0] += r;
            rgb[1] += g;
            rgb[2] += b;
            count++;
        }
        if (count == 0) return result;
        int r = rgb[0] / count, g = rgb[1] / count, b = rgb[2] / count;
        float average = (float) brightest / count;
        float max = Math.max(r, Math.max(g, b));
        if (max > 0) {
            r = (int) (r * average / max);
            g = (int) (g * average / max);
            b = (int) (b * average / max);
        }
        dyeable.setColor(result, (r << 16) + (g << 8) + b);
        return result;
    }

    /**
     * Adds the items that implement the interface to {@code minecraft:dyeable}, before the item tags are built: up to 1.20.1 the dyeing recipe took every such
     * item ({@code instanceof} in {@code ArmorDyeRecipe}, {@code HorseArmorLayer} and {@code VillagerTrades}), 1.21.1 those of the tag.
     */
    static void addToTag(java.util.Map<net.minecraft.resources.Identifier, java.util.List<net.minecraft.tags.TagLoader.EntryWithSource>> tags) {
        FoodMeat1201.addItems(tags, net.minecraft.tags.ItemTags.DYEABLE, item -> item instanceof LegacyDyeableLeatherItem);
    }
}
