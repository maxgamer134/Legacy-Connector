package org.kylebeep.legacyconnector.compat.mekanism;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Objects;
import mekanism.api.gear.config.ModuleEnumConfig;
import mekanism.api.text.IHasTextComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/** Mekanism 10.4's {@code ModuleEnumData} (1.20.1). */
public final class ModuleEnumData<TYPE extends Enum<TYPE> & IHasTextComponent> implements ModuleConfigData<TYPE> {
    private final List<TYPE> enumConstants;
    private final TYPE defaultValue;
    private TYPE value;

    public ModuleEnumData(TYPE def) {
        value = defaultValue = Objects.requireNonNull(def, "Default value cannot be null.");
        enumConstants = List.of(def.getDeclaringClass().getEnumConstants());
    }

    public ModuleEnumData(TYPE def, int selectableCount) {
        value = defaultValue = Objects.requireNonNull(def, "Default value cannot be null.");
        if (selectableCount <= 0) throw new IllegalArgumentException("Invalid selectableCount, there must be at least one element that is selectable.");
        Class<TYPE> enumClass = def.getDeclaringClass();
        TYPE[] constants = enumClass.getEnumConstants();
        if (constants.length < selectableCount) throw new IllegalArgumentException("Selectable count is larger than the number of elements in " + enumClass.getSimpleName());
        if (constants.length != selectableCount && def.ordinal() >= selectableCount) {
            throw new IllegalArgumentException("Invalid default, it is out of range of the selectable values.");
        }
        enumConstants = List.of(constants).subList(0, selectableCount);
    }

    public ModuleEnumData(Class<TYPE> enumClass, TYPE def) {
        this(def);
        Objects.requireNonNull(enumClass, "Enum Class cannot be null.");
    }

    public ModuleEnumData(Class<TYPE> enumClass, int selectableCount, TYPE def) {
        this(def, selectableCount);
        Objects.requireNonNull(enumClass, "Enum Class cannot be null.");
    }

    public List<TYPE> getEnums() {
        return enumConstants;
    }

    @Override
    public TYPE get() {
        return value;
    }

    @Override
    public void set(TYPE val) {
        Objects.requireNonNull(val, "Value cannot be null.");
        if (val.ordinal() >= enumConstants.size()) throw new IllegalArgumentException("Invalid value, it is out of range of the selectable values.");
        value = val;
    }

    @Override
    public void read(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        int ordinal = tag.getInt(Objects.requireNonNull(name, "Name cannot be null."));
        value = ordinal >= 0 && ordinal < enumConstants.size() ? enumConstants.get(ordinal) : defaultValue;
    }

    @Override
    public void write(String name, CompoundTag tag) {
        Objects.requireNonNull(tag, "Tag cannot be null.");
        tag.putInt(Objects.requireNonNull(name, "Name cannot be null."), value.ordinal());
    }

    /** 10.7's setting with the same choice. The value is saved by its name, as 10.7's own are. */
    ModuleConfigs.Native toNative(ResourceLocation id) {
        Class<TYPE> type = defaultValue.getDeclaringClass();
        TYPE[] all = type.getEnumConstants();
        int count = enumConstants.size();
        Codec<TYPE> codec = Codec.STRING.comapFlatMap(name -> {
            for (TYPE each : all) if (each.name().equals(name)) return DataResult.success(each);
            return DataResult.error(() -> "No " + type.getSimpleName() + " named " + name);
        }, Enum::name);
        StreamCodec<ByteBuf, TYPE> stream = ByteBufCodecs.VAR_INT.map(ordinal -> all[ordinal], Enum::ordinal);
        return count == all.length
                ? new ModuleConfigs.Native(ModuleEnumConfig.create(id, value), ModuleEnumConfig.codec(codec), ModuleEnumConfig.streamCodec(stream))
                : new ModuleConfigs.Native(ModuleEnumConfig.createBounded(id, value, count), ModuleEnumConfig.codec(codec, type, count),
                        ModuleEnumConfig.streamCodec(stream, type, count));
    }
}
