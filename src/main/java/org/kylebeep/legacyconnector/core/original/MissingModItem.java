package org.kylebeep.legacyconnector.core.original;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Holds the place of a stack of an original world whose mod is not installed, with the whole old stack in its data, so that it stays wherever it is
 * moved. It becomes the mod's item when the chunk or the entity that holds it is read with the mod there ({@link OriginalStacks}).
 */
public final class MissingModItem extends Item {
    public MissingModItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        String name = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr(OriginalStacks.NAME, "");
        return Component.translatableWithFallback("item.legacyconnector.original_item", "Item of a missing mod (%s)", name);
    }
}
