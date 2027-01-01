package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import net.minecraft.nbt.CompoundTag;

/** Mekanism 10.4's {@code ModuleIntegerData} (1.20.1). */
public class ModuleIntegerData implements ModuleConfigData<Integer> {
    private int value;

    protected ModuleIntegerData(int def) {
        value = def;
    }

    protected int sanitizeValue(int value) {
        return value;
    }

    @Override
    public Integer get() {
        return value;
    }

    @Override
    public void set(Integer val) {
        value = sanitizeValue(Objects.requireNonNull(val, "Value cannot be null."));
    }

    @Override
    public void read(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        value = sanitizeValue(tag.getInt(Objects.requireNonNull(name, "Name cannot be null.")));
    }

    @Override
    public void write(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        tag.putInt(Objects.requireNonNull(name, "Name cannot be null."), value);
    }
}
