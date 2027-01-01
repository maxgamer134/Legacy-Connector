package legacyconnector.v1_20_1.net.minecraftforge.network;

import io.netty.util.AttributeKey;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;

/** Forge 48 to 50's channel factory; 1.20.1's was nested in {@link NetworkRegistry}. Version tests and connection attributes are not applied. */
public class ChannelBuilder {
    private final ResourceLocation name;
    private int version;

    private ChannelBuilder(ResourceLocation name) {
        this.name = name;
    }

    public static ChannelBuilder named(String name) {
        return new ChannelBuilder(ResourceLocation.parse(name));
    }

    public static ChannelBuilder named(ResourceLocation name) {
        return new ChannelBuilder(name);
    }

    public ChannelBuilder networkProtocolVersion(int version) {
        this.version = version;
        return this;
    }

    public ChannelBuilder acceptedVersions(Channel.VersionTest test) {
        return this;
    }

    public ChannelBuilder clientAcceptedVersions(Channel.VersionTest test) {
        return this;
    }

    public ChannelBuilder serverAcceptedVersions(Channel.VersionTest test) {
        return this;
    }

    public ChannelBuilder optional() {
        return this;
    }

    public ChannelBuilder optionalServer() {
        return this;
    }

    public ChannelBuilder optionalClient() {
        return this;
    }

    public <T> ChannelBuilder attribute(AttributeKey<T> key, Supplier<T> value) {
        return this;
    }

    public <T> ChannelBuilder attribute(AttributeKey<T> key, Function<Connection, T> value) {
        return this;
    }

    public ChannelBuilder connectionHandler(Consumer<Connection> handler) {
        return this;
    }

    public SimpleChannel simpleChannel() {
        return new SimpleChannel(name, version);
    }

    public EventNetworkChannel eventNetworkChannel() {
        return new EventNetworkChannel(name, version);
    }
}
