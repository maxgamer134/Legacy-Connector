package org.kylebeep.legacyconnector.v1_18_2.jei7;

import net.minecraft.world.item.ItemStack;

/** {@code IGuiItemStackGroup}. */
public interface IGuiItemStackGroup7 extends IGuiIngredientGroup7<ItemStack> {
    @Override
    void init(int slot, boolean input, int x, int y);

    @Override
    void set(int slot, ItemStack stack);
}
