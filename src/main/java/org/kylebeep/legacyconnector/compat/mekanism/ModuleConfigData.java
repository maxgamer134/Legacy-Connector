package org.kylebeep.legacyconnector.compat.mekanism;

import net.minecraft.nbt.CompoundTag;

/** Mekanism 10.4's {@code ModuleConfigData} (1.20.1): the kind of a module's setting and its value. */
public interface ModuleConfigData<TYPE> {
    TYPE get();

    void set(TYPE value);

    void read(String name, CompoundTag tag);

    void write(String name, CompoundTag tag);
}
