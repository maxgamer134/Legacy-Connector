package legacyconnector.v1_20_1.net.minecraftforge.event.network;

import java.util.Set;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/**
 * Forge 48 to 50: the other side told which channels it listens on. Posted once for a connection, when the player has joined
 * ({@code ConnectionExchange}, which sent the channels before); channels do not change later here, so nothing is ever unregistered.
 */
public class ChannelRegistrationChangeEvent extends Event {
    public enum Type { REGISTER, UNREGISTER }

    private final Connection source;
    private final Type type;
    private final Set<ResourceLocation> channels;

    public ChannelRegistrationChangeEvent(Connection source, Type type, Set<ResourceLocation> channels) {
        this.source = source;
        this.type = type;
        this.channels = channels;
    }

    public Connection getSource() {
        return source;
    }

    public Type getType() {
        return type;
    }

    public Set<ResourceLocation> getChannels() {
        return channels;
    }
}
