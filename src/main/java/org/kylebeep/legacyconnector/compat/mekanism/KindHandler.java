package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;

/**
 * What Mekanism 10.4's four handler interfaces ({@link IGasHandler} and the others) have in common: 10.7's one handler under the names a 1.20.1 mod
 * calls and implements.
 */
public interface KindHandler extends IChemicalHandler {
    int getTanks();

    long getTankCapacity(int tank);

    @Override
    default int getChemicalTanks() {
        return getTanks();
    }

    @Override
    default long getChemicalTankCapacity(int tank) {
        return getTankCapacity(tank);
    }

    default ChemicalStack getEmptyStack() {
        return ChemicalStack.EMPTY;
    }
}
