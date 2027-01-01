package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

/** Fabric API 1.16.5's {@code WorldTickCallback}, called after each tick of a world, of a server's and of the client's. */
public interface LegacyWorldTickCallback {
    Event<LegacyWorldTickCallback> EVENT = Events.create();

    void tick(Level world);

    final class Events {
        private Events() {}

        private static Event<LegacyWorldTickCallback> create() {
            Event<LegacyWorldTickCallback> event = EventFactory.createArrayBacked(LegacyWorldTickCallback.class, listeners -> world -> {
                for (LegacyWorldTickCallback listener : listeners) listener.tick(world);
            });
            ServerTickEvents.END_WORLD_TICK.register(world -> event.invoker().tick(world));
            if (FMLEnvironment.dist == Dist.CLIENT) Client.register(event);
            return event;
        }
    }

    /** Apart, so that a dedicated server never loads client classes. */
    final class Client {
        private Client() {}

        private static void register(Event<LegacyWorldTickCallback> event) {
            ClientTickEvents.END_WORLD_TICK.register(world -> event.invoker().tick(world));
        }
    }
}
