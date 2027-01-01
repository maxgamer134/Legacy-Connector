package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;

/** Mekanism 10.4's {@code ChemicalUtils.ExtractChemical}: takes up to an amount out of one tank and answers what came out. */
@FunctionalInterface
public interface ExtractChemical {
    ChemicalStack extract(int tank, long amount, Action action);
}
