package org.kylebeep.legacyconnector.mixin.compat;

import mekanism.api.providers.IItemProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Mekanism): 10.4's registry object was an {@code IItemProvider} itself, and add-ons pass and store it as one; 10.7's only holds the thing. */
@Pseudo
@Mixin(targets = "mekanism.common.registration.impl.ItemRegistryObject", remap = false)
public abstract class MekanismItemObjectMixin implements IItemProvider {
}
