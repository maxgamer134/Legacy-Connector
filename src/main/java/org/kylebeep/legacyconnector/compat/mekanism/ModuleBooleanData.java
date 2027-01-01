package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import net.minecraft.nbt.CompoundTag;

/** Mekanism 10.4's {@code ModuleBooleanData} (1.20.1). */
public final class ModuleBooleanData implements ModuleConfigData<Boolean> {
    private boolean value;

    public ModuleBooleanData() {
        this(true);
    }

    public ModuleBooleanData(boolean def) {
        value = def;
    }

    @Override
    public Boolean get() {
        return value;
    }

    @Override
    public void set(Boolean val) {
        value = Objects.requireNonNull(val, "Value cannot be null.");
    }

    @Override
    public void read(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        value = tag.getBoolean(Objects.requireNonNull(name, "Name cannot be null."));
    }

    @Override
    public void write(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        tag.putBoolean(Objects.requireNonNull(name, "Name cannot be null."), value);
    }
}
