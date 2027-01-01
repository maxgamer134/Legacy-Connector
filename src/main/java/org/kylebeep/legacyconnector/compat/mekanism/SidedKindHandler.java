package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.chemical.ISidedChemicalHandler;
import net.minecraft.core.Direction;

/**
 * Mekanism 10.4's sided handler interfaces ({@code IGasHandler.ISidedGasHandler} and the three others). A mod tests a handler for one before it passes a
 * side; the views the layer gives out belong to one side already and are none.
 */
public interface SidedKindHandler extends ISidedChemicalHandler, IGasHandler, IInfusionHandler, IPigmentHandler, ISlurryHandler {
    int getTanks(Direction side);

    long getTankCapacity(int tank, Direction side);

    @Override
    default int getCountChemicalTanks(Direction side) {
        return getTanks(side);
    }

    @Override
    default long getChemicalTankCapacity(int tank, Direction side) {
        return getTankCapacity(tank, side);
    }

    @Override
    default int getTanks() {
        return getTanks(getSideFor());
    }

    @Override
    default long getTankCapacity(int tank) {
        return getTankCapacity(tank, getSideFor());
    }

    @Override
    default int getChemicalTanks() {
        return getTanks();
    }

    @Override
    default long getChemicalTankCapacity(int tank) {
        return getTankCapacity(tank);
    }
}
