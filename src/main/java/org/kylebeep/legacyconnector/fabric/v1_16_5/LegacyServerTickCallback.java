package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/** Fabric API 1.16.5's {@code ServerTickCallback}, called after each server tick: now {@code ServerTickEvents.END_SERVER_TICK}. */
public interface LegacyServerTickCallback {
    Event<LegacyServerTickCallback> EVENT = Events.create();

    void tick(MinecraftServer server);

    final class Events {
        private Events() {}

        private static Event<LegacyServerTickCallback> create() {
            Event<LegacyServerTickCallback> event = EventFactory.createArrayBacked(LegacyServerTickCallback.class, listeners -> server -> {
                for (LegacyServerTickCallback listener : listeners) listener.tick(server);
            });
            ServerTickEvents.END_SERVER_TICK.register(server -> event.invoker().tick(server));
            return event;
        }
    }
}
