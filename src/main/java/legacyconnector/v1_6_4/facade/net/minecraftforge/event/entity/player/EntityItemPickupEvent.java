package legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player;

import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;

/** Facade of the 1.7.10 shim's {@code EntityItemPickupEvent} for Forge 4 (Minecraft 1.3): a handler that did the work itself said so with a flag of the event's own, which Forge 6 made its result {@code ALLOW}. See {@code Hierarchy.facadeOf}. Never instantiated. */
public final class EntityItemPickupEvent {
    private EntityItemPickupEvent() {}

    public static void setHandled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent self) {
        self.setResult(Event.Result.ALLOW);
    }

    public static boolean isHandled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent self) {
        return self.getResult() == Event.Result.ALLOW;
    }
}
