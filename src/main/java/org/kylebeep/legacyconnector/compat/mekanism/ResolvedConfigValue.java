package org.kylebeep.legacyconnector.compat.mekanism;

/** The members {@link CachedFloatingLongValue} had from a generic class in Mekanism 10.4: mods call them by their erased descriptors. */
interface ResolvedConfigValue<T> {
    T getOrDefault();

    void set(T value);
}
