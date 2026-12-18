package org.kylepitcock.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * What a modern item adapter forwards to: its legacy item and what that item's class overrides, read once. Immutable and replaced in one write
 * ({@link LegacyItemAdapter#rebind}, {@link LegacyBlockItemAdapter#rebind}) when a mod puts another item object in the legacy item's place (a registry
 * swap, an {@code Item.itemsList} store): the modern item, its id and every stack stay, and from then on run the replacement.
 */
public record LegacyItemBinding(Item legacy, boolean customName, boolean customRarity, boolean customBookEnchant, boolean customRecordUse) {
    public static LegacyItemBinding of(Item legacy) {
        return new LegacyItemBinding(legacy,
                LegacyBlockAdapter.overrides(legacy, "getItemStackDisplayName", ItemStack.class),
                LegacyBlockAdapter.overrides(legacy, "getRarity", ItemStack.class),
                LegacyBlockAdapter.overrides(legacy, "isBookEnchantable", ItemStack.class, ItemStack.class),
                legacy instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemRecord
                        && LegacyBlockAdapter.overrides(legacy, "onItemUse", ItemStack.class,
                                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class,
                                legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class, int.class,
                                float.class, float.class, float.class));
    }
}
