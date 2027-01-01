package org.kylebeep.legacyconnector.compat.mekanism;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import mekanism.api.gear.config.ModuleBooleanConfig;
import mekanism.api.gear.config.ModuleColorConfig;
import mekanism.api.gear.config.ModuleConfig;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/** 10.7's settings for the kinds of setting a 1.20.1 module could make. */
@SuppressWarnings("rawtypes")
final class ModuleConfigs {
    private ModuleConfigs() {}

    /** A setting with its first value, and how 10.7 saves and sends it. */
    record Native(ModuleConfig config, Codec codec, StreamCodec streamCodec) {}

    static Native of(ModuleSetting<?> setting) {
        ResourceLocation id = setting.id;
        ModuleConfigData<?> data = setting.data;
        if (setting.enabled != null) {
            return new Native(new Disableable(id, (Boolean) data.get(), setting.enabled), Disableable.codec(setting.enabled), Disableable.streamCodec(setting.enabled));
        }
        if (data instanceof ModuleBooleanData b) return new Native(ModuleBooleanConfig.create(id, b.get()), ModuleBooleanConfig.CODEC, ModuleBooleanConfig.STREAM_CODEC);
        if (data instanceof ModuleEnumData<?> e) return e.toNative(id);
        if (data instanceof ModuleColorData c) {
            return c.handlesAlpha() ? new Native(ModuleColorConfig.argb(id, c.get()), ModuleColorConfig.ARGB_CODEC, ModuleColorConfig.ARGB_STREAM_CODEC)
                    : new Native(ModuleColorConfig.rgb(id, c.get()), ModuleColorConfig.RGB_CODEC, ModuleColorConfig.RGB_STREAM_CODEC);
        }
        throw new UnsupportedOperationException("The module setting " + id + " is of a kind of its own (" + data.getClass().getName() + "), which 1.21.1's Mekanism cannot store");
    }

    /** {@code createDisableableConfigItem}: off and not to be changed while the config says so; the player's choice stays stored. */
    static final class Disableable extends ModuleBooleanConfig {
        private final BooleanSupplier enabled;

        Disableable(ResourceLocation name, boolean value, BooleanSupplier enabled) {
            super(name, value);
            this.enabled = enabled;
        }

        static Codec<Disableable> codec(BooleanSupplier enabled) {
            return RecordCodecBuilder.create(instance -> instance.group(
                    ResourceLocation.CODEC.fieldOf("name").forGetter(Disableable::name),
                    Codec.BOOL.fieldOf("value").forGetter(Disableable::chosen)
            ).apply(instance, (name, value) -> new Disableable(name, value, enabled)));
        }

        static StreamCodec<ByteBuf, Disableable> streamCodec(BooleanSupplier enabled) {
            return StreamCodec.composite(ResourceLocation.STREAM_CODEC, Disableable::name, ByteBufCodecs.BOOL, Disableable::chosen,
                    (name, value) -> new Disableable(name, value, enabled));
        }

        private Boolean chosen() {
            return super.get();
        }

        @Override
        public StreamCodec<ByteBuf, ModuleConfig<Boolean>> namedStreamCodec(ResourceLocation name) {
            return ByteBufCodecs.BOOL.map(value -> new Disableable(name, value, enabled), config -> ((Disableable) config).chosen());
        }

        @Override
        public Boolean get() {
            return chosen() && !isConfigDisabled();
        }

        @Override
        public ModuleBooleanConfig with(Boolean value) {
            Objects.requireNonNull(value, "Value cannot be null.");
            return chosen().equals(value) ? this : new Disableable(name(), value, enabled);
        }

        @Override
        public boolean isConfigDisabled() {
            return !enabled.getAsBoolean();
        }
    }
}
