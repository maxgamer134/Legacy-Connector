package legacyconnector.v1_20_1.net.minecraftforge.eventbus.api;

import net.neoforged.bus.api.Event;

/** Forge's way for a caller of {@code IEventBus.post(event, dispatcher)} to call each listener itself. */
public interface IEventBusInvokeDispatcher {
    void invoke(IEventListener listener, Event event);
}
