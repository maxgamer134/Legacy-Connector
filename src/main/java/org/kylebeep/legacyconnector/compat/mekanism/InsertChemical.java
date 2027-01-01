package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;

/** Mekanism 10.4's {@code ChemicalUtils.InsertChemical}: puts a stack into one tank and answers what is left. */
@FunctionalInterface
public interface InsertChemical {
    ChemicalStack insert(int tank, ChemicalStack stack, Action action);
}
