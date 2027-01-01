package legacyconnector.v1_20_1.net.minecraftforge.eventbus.api;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;

/** Forge's handler of a listener that threw; it names the listeners as Forge's ({@code EventBuses1201} gives NeoForge's bus one). */
public interface IEventExceptionHandler {
    void handleException(IEventBus bus, Event event, IEventListener[] listeners, int index, Throwable throwable);
}
