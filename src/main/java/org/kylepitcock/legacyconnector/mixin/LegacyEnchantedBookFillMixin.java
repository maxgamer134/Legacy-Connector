package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.19.2's {@code EnchantedBookItem.fillItemCategory(tab, items)}, put back so legacy injections into it still have a target ({@code E} row). 1.21.1 lists
 * the books itself; when a tab is built the layer hands that tab's books to this method and keeps what the injections leave ({@code Tabs1192}).
 */
@Mixin(value = EnchantedBookItem.class, priority = 100)
public abstract class LegacyEnchantedBookFillMixin {
    public void fillItemCategory(LegacyCreativeModeTab1192 tab, NonNullList<ItemStack> items) {
    }
}
