package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;

/** Fabric API 1.16.5's {@code ServerStopCallback}, called as a server stops: now {@code ServerLifecycleEvents.SERVER_STOPPING}. */
public interface LegacyServerStopCallback {
    Event<LegacyServerStopCallback> EVENT = Events.create();

    void onStopServer(MinecraftServer server);

    final class Events {
        private Events() {}

        private static Event<LegacyServerStopCallback> create() {
            Event<LegacyServerStopCallback> event = EventFactory.createArrayBacked(LegacyServerStopCallback.class, listeners -> server -> {
                for (LegacyServerStopCallback listener : listeners) listener.onStopServer(server);
            });
            ServerLifecycleEvents.SERVER_STOPPING.register(server -> event.invoker().onStopServer(server));
            return event;
        }
    }
}
