package org.kylebeep.legacyconnector.mixin.compat;

import mekanism.api.gear.ModuleData;
import mekanism.api.providers.IModuleDataProvider;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Mekanism): 10.4's registry object was an {@code IModuleDataProvider} itself, and add-ons pass and store it as one; 10.7's only holds the thing. */
@Pseudo
@Mixin(targets = "mekanism.common.registration.impl.ModuleRegistryObject", remap = false)
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class MekanismModuleObjectMixin implements IModuleDataProvider {
    @Override
    public ModuleData getModuleData() {
        return (ModuleData) ((DeferredHolder<?, ?>) (Object) this).value();
    }
}
