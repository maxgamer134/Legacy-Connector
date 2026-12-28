package org.kylebeep.legacyconnector.fabric.v1_20_1;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

/**
 * Fabric API 1.20.1's {@code RegistryEntryRemovedCallback}, gone in 1.21.1. Entries only left a registry when a client took the server's ids
 * over; the event can be listened to and never fires.
 */
@FunctionalInterface
public interface LegacyEntryRemovedCallback<T> {
    void onEntryRemoved(int rawId, Identifier id, T object);

    @SuppressWarnings("unchecked")
    static <T> Event<LegacyEntryRemovedCallback<T>> event(Registry<T> registry) {
        return EventFactory.<LegacyEntryRemovedCallback<T>>createArrayBacked(LegacyEntryRemovedCallback.class, listeners -> (rawId, id, object) -> {
            for (LegacyEntryRemovedCallback<T> l : listeners) l.onEntryRemoved(rawId, id, object);
        });
    }
}
