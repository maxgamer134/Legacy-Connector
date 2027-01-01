package org.kylebeep.legacyconnector.compat.mekanism;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Mekanism 10.4's {@code WrappedDeferredRegister}, which mods extend to register chemicals of their own (a slurry pair per ore): 10.7 made its register a
 * {@code DeferredRegister} itself and dropped the wrapper.
 */
public class WrappedDeferredRegister<T> {
    protected final DeferredRegister<T> internal;

    protected WrappedDeferredRegister(DeferredRegister<T> internal) {
        this.internal = internal;
    }

    protected WrappedDeferredRegister(String modid, ResourceKey<? extends Registry<T>> registryName) {
        this(DeferredRegister.create(registryName, modid));
    }

    public void register(IEventBus bus) {
        internal.register(bus);
    }
}
