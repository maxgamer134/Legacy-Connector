package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Forestry 4's rain tank. It works once in 20 ticks: 10 mB of water when it rains, and a container is filled in 12 of these steps. */
final class RainCore {
    static final int TANK = 30000, GAIN = 10, EVERY = 20, FILLING = 12;
    static final int IN = 0, OUT = 1;

    int filling;
    /** One of the containers that are being filled. */
    private ItemStack empty;

    /** One step; says whether anything changed. */
    boolean step(FluidTank tank, IInventory inventory, boolean rain) {
        int before = tank.getFluidAmount(), was = filling;
        if (rain) tank.fill(new FluidStack(FluidRegistry.WATER, GAIN), true);
        ItemStack there = inventory.getStackInSlot(IN);
        if (empty != null && (there == null || !Containers.same(empty, there))) {
            filling = 0;
            empty = null;
        }
        if (empty == null && there != null) empty = there.copy();
        if (empty != null) {
            if (filling == 0) {
                if (Containers.fill(tank, inventory, IN, OUT, FluidRegistry.WATER, false)) filling = FILLING;
            } else if (--filling <= 0 && Containers.fill(tank, inventory, IN, OUT, FluidRegistry.WATER, true)) {
                filling = 0;
            }
        }
        return tank.getFluidAmount() != before || filling != was;
    }
}
