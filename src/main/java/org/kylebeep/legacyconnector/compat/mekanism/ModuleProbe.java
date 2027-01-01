package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.gear.IModule;
import mekanism.api.gear.ModuleData;
import mekanism.api.gear.config.ModuleConfig;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Asks a 1.20.1 add-on's module for its settings before 10.7 builds the module's data: 10.7 wants them with their first values, for each number of
 * installed units, when the module is registered; 10.4 let the module make them for an item. There is no item and no data yet.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
final class ModuleProbe extends ModuleView {
    private final ModuleAdapter adapter;
    private final int installed;

    ModuleProbe(ModuleAdapter adapter, int installed) {
        super(new Unregistered(adapter), ItemStack.EMPTY);
        this.adapter = adapter;
        this.installed = installed;
    }

    /** The settings the module makes. */
    java.util.List<ModuleSetting<?>> ask() {
        adapter.create().init(this, this);
        return settings();
    }

    @Override
    public int getInstalledCount() {
        return installed;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean renderHUD() {
        return false;
    }

    @Override
    <T> ModuleConfig<T> stored(ResourceLocation id) {
        return null;
    }

    @Override
    <T> void store(ResourceLocation id, T value) {
    }

    /** Knows the add-on's adapter and nothing else. */
    private static final class Unregistered extends ModuleView {
        private final ModuleAdapter adapter;

        Unregistered(ModuleAdapter adapter) {
            super(null, ItemStack.EMPTY);
            this.adapter = adapter;
        }

        @Override
        public mekanism.api.gear.ICustomModule getCustomInstance() {
            return adapter;
        }

        private static IllegalStateException early() {
            return new IllegalStateException("The module's data is asked for while its settings are made at registration");
        }

        @Override
        public ModuleData getUntypedData() {
            throw early();
        }

        @Override
        public Holder getDataHolder() {
            throw early();
        }
    }
}
