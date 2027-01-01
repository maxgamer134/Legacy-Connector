package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Mekanism 10.4's config value of an amount of energy, over 10.7's: a {@code CachedLongValue}, or a {@code CachedDoubleValue} for a conversion rate. Read each
 * time from 10.7's own value, so a changed or synchronized config is seen at once. {@link EnergyCompat#config} makes them for a mod's reads of the config fields.
 */
public final class CachedFloatingLongValue implements FloatingLongSupplier, ResolvedConfigValue<FloatingLong> {
    private final Supplier<FloatingLong> value;
    private final Supplier<FloatingLong> valueOrDefault;
    private final Consumer<FloatingLong> change;

    CachedFloatingLongValue(Supplier<FloatingLong> value, Supplier<FloatingLong> valueOrDefault, Consumer<FloatingLong> change) {
        this.value = value;
        this.valueOrDefault = valueOrDefault;
        this.change = change;
    }

    @Override
    public FloatingLong get() {
        return value.get().copyAsConst();
    }

    @Override
    public FloatingLong getOrDefault() {
        return valueOrDefault.get().copyAsConst();
    }

    @Override
    public void set(FloatingLong value) {
        change.accept(value);
    }
}
