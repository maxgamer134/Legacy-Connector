package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.BooleanSupplier;
import mekanism.api.text.ILangEntry;

/** Mekanism 10.4's {@code ModuleConfigItemCreator} (1.20.1): a module makes its settings with it. */
public interface ModuleConfigItemCreator {
    <TYPE> IModuleConfigItem<TYPE> createConfigItem(String name, ILangEntry description, ModuleConfigData<TYPE> data);

    IModuleConfigItem<Boolean> createDisableableConfigItem(String name, ILangEntry description, boolean def, BooleanSupplier isConfigEnabled);
}
