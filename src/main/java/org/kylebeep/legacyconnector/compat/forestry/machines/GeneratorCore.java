package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.forestry.api.fuels.FuelManager;
import legacyconnector.v1_7_10.forestry.api.fuels.GeneratorFuel;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank;

/** Forestry 4's bio generator: a fuel gives its EU every tick and is used up once in {@code rate} ticks. */
final class GeneratorCore {
    static final int TANK = 10000;
    static final int EU = 30000;

    private int burnt;

    /** One tick; false when there is no fuel. */
    boolean tick(FluidTank tank, EuStore store) {
        if (tank.getFluidAmount() > 0) {
            GeneratorFuel fuel = fuel(tank.getFluid());
            if (fuel != null && tank.getFluidAmount() >= fuel.fuelConsumed.amount && store.free() >= fuel.eu) {
                store.add(fuel.eu);
                if (++burnt >= fuel.rate) {
                    burnt = 0;
                    tank.drain(fuel.fuelConsumed.amount, true);
                }
            }
        }
        return tank.getFluidAmount() > 0;
    }

    static GeneratorFuel fuel(FluidStack fluid) {
        return fluid == null ? null : FuelManager.generatorFuel.get(fluid.getFluid());
    }
}
