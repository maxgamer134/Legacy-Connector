package org.kylebeep.legacyconnector.mixin.compat;

import mekanism.api.chemical.Chemical;
import mekanism.api.providers.IChemicalProvider;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Mekanism): 10.4's registry object was an {@code IChemicalProvider} itself, and add-ons pass and store it as one; 10.7's only holds the thing. */
@Pseudo
@Mixin(targets = "mekanism.common.registration.impl.DeferredChemical", remap = false)
public abstract class MekanismChemicalObjectMixin implements IChemicalProvider {
    @Override
    public Chemical getChemical() {
        return (Chemical) ((DeferredHolder<?, ?>) (Object) this).value();
    }
}
