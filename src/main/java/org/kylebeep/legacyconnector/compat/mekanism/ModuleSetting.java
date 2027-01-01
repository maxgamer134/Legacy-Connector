package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import mekanism.api.gear.config.ModuleConfig;
import net.minecraft.resources.ResourceLocation;

/** Mekanism 10.4's {@code ModuleConfigItem}: one setting of a module in an item. The value is in the item's data, under 10.7's id. */
final class ModuleSetting<TYPE> implements IModuleConfigItem<TYPE> {
    private final ModuleView module;
    final ResourceLocation id;
    private final String name;
    final ModuleConfigData<TYPE> data;
    /** Of a setting the config can take away; null for any other. */
    final BooleanSupplier enabled;

    ModuleSetting(ModuleView module, ResourceLocation id, String name, ModuleConfigData<TYPE> data, BooleanSupplier enabled) {
        this.module = module;
        this.id = id;
        this.name = Objects.requireNonNull(name);
        this.data = Objects.requireNonNull(data);
        this.enabled = enabled;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public TYPE get() {
        ModuleConfig<TYPE> stored = module.stored(id);
        return stored == null ? data.get() : stored.get();
    }

    @Override
    public void set(TYPE value) {
        Objects.requireNonNull(value, "Value cannot be null.");
        data.set(value); // refuses what 10.4 refused, and brings the value into its range
        module.store(id, data.get());
    }
}
