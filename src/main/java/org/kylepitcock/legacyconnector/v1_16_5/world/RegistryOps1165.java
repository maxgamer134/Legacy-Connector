package org.kylepitcock.legacyconnector.v1_16_5.world;

import java.util.Optional;

import com.mojang.serialization.JsonOps;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;

/**
 * Forward stage A1: a mod's subclass of 1.16's {@code RegistryReadOps} (1.21.1's {@link RegistryOps}). Its super call passed the ops, a resource
 * access, the registries and a read cache; 1.21.1's constructor (protected in NeoForge) takes the ops and a registry lookup, made here from the
 * registries the mod gave ({@code forward/1.16.5/mc-calls.tsv}). Decoding then reads registry entries by id from those registries as 1.21.1's codecs
 * do; the subclass's 1.16 {@code decodeElement} override is no longer called by them.
 */
public final class RegistryOps1165 {
    private RegistryOps1165() {
    }

    /** The registry lookup of 1.21.1's constructor for the registries a 1.16 super call passed (none: no registry is known). */
    public static RegistryOps.RegistryInfoLookup lookup(RegistryAccess registries) {
        if (registries == null) return new RegistryOps.RegistryInfoLookup() {
            @Override
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
                return Optional.empty();
            }
        };
        return RegistryOps.create(JsonOps.INSTANCE, registries).lookupProvider;
    }
}
