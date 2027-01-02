package org.kylebeep.legacyconnector.v1_18_2.jei7;

import mezz.jei.api.gui.drawable.IDrawable;
import net.neoforged.neoforge.fluids.FluidStack;

/** {@code IGuiFluidStackGroup}. */
public interface IGuiFluidStackGroup7 extends IGuiIngredientGroup7<FluidStack> {
    void init(int slot, boolean input, int x, int y, int width, int height, int capacityMb, boolean showCapacity, IDrawable overlay);

    @Override
    void set(int slot, FluidStack stack);
}
