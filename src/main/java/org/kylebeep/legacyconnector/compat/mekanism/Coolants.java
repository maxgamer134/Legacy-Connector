package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.chemical.attribute.ChemicalAttributes.CooledCoolant;
import mekanism.api.chemical.attribute.ChemicalAttributes.HeatedCoolant;
import mekanism.api.providers.IChemicalProvider;
import mekanism.common.registries.MekanismChemicals;

/** Mekanism 10.4's {@code MekanismGases.Coolants} (1.20.1), with its values; in 10.7 they are a data map. */
public final class Coolants {
    public static final CooledCoolant SODIUM_COOLANT = new CooledCoolant((IChemicalProvider) () -> MekanismChemicals.SUPERHEATED_SODIUM.value(), 5, 1);
    public static final HeatedCoolant HEATED_SODIUM_COOLANT = new HeatedCoolant((IChemicalProvider) () -> MekanismChemicals.SODIUM.value(), 5, 1);

    private Coolants() {}
}
