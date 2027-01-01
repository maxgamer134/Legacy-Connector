package org.kylebeep.legacyconnector.compat.mekanism;

/** Mekanism 10.4's {@code IModuleConfigItem} (1.20.1): one setting of a module. */
public interface IModuleConfigItem<TYPE> {
    String getName();

    TYPE get();

    void set(TYPE value);
}
