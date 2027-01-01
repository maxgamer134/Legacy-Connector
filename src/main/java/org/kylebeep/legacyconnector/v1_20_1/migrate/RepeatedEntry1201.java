package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

/**
 * A name or a value registered a second time. {@code MappedRegistry.registerMapping} of 1.20.1 went on then (it only told a developer's environment) and the
 * later entry counted; 1.21.1 throws. A mod that fills a registry of its own from a packet meets this with every entry the registry is made with.
 *
 * <p>The game's own registries keep 1.21.1's rule: other parts of the game have taken the first entry into tables of their own by then.
 */
final class RepeatedEntry1201 {
    private RepeatedEntry1201() {}

    /** Registers it the old way; null when 1.21.1's way is the right one. */
    static <T> Holder.Reference<T> register(WritableRegistry<T> registry, ResourceKey<T> key, T value, RegistrationInfo info) {
        if (!(registry instanceof MappedRegistry<T> mapped) || mapped.frozen || mapped.unregisteredIntrusiveHolders != null) return null;
        // by the location: a key somebody only asked for has a holder already, without an entry
        Holder.Reference<T> named = mapped.containsKey(key.location()) ? mapped.byKey.get(key) : null;
        Holder.Reference<T> sameValue = mapped.byValue.get(value);
        if (named == null && sameValue == null || BuiltInRegistries.REGISTRY.get(registry.key().location()) == registry) return null;
        if (named == null) { // a second name for the value: both names lead to it, and the value answers the later one
            mapped.byValue.remove(value);
            return mapped.register(key, value, info);
        }
        T before = named.value;
        boolean answers = mapped.byValue.get(before) == named; // not when the value got another name later
        int id = answers ? mapped.toId.getInt(before) : number(mapped, named);
        if (before != value && answers) {
            mapped.byValue.remove(before);
            mapped.toId.removeInt(before);
        }
        named.value = value;
        mapped.byValue.put(value, named);
        mapped.toId.put(value, id);
        mapped.registrationInfos.put(key, info);
        return named;
    }

    private static <T> int number(MappedRegistry<T> registry, Holder.Reference<T> holder) {
        int id = 0;
        while (registry.getHolder(id).orElse(null) != holder) id++;
        return id;
    }
}
