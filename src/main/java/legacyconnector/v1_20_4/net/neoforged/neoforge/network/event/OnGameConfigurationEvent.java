package legacyconnector.v1_20_4.net.neoforged.neoforge.network.event;

import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;

/** NeoForge 20.4's name of {@link RegisterConfigurationTasksEvent}; posted to the mod buses while that event runs. */
public class OnGameConfigurationEvent extends Event implements IModBusEvent {
    private final RegisterConfigurationTasksEvent event;

    public OnGameConfigurationEvent(RegisterConfigurationTasksEvent event) {
        this.event = event;
    }

    public ServerConfigurationPacketListener getListener() {
        return event.getListener();
    }

    public void register(ICustomConfigurationTask task) {
        event.register(task);
    }
}
