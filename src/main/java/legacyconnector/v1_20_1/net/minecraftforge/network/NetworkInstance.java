package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;

/**
 * Forge's per-channel record behind a {@code SimpleChannel}. Mods reach it through {@code NetworkRegistry.findTarget} (GeckoLib 3 reuses an existing
 * channel that way and creates its own when there is none), {@code NetworkRegistry.createInstance} (a mod with its own copy of Forge's
 * {@code SimpleChannel} class, Pixelmon 9, builds it on a new instance) and {@code new SimpleChannel(instance)}. Listeners added to an instance get the
 * channel's raw packets, as Forge's did: they go to an {@link legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel} of the name.
 */
public class NetworkInstance {
    private final Identifier channelName;
    private final Supplier<String> networkProtocolVersion;
    private final Predicate<String> clientAcceptedVersions;
    private final Predicate<String> serverAcceptedVersions;

    public NetworkInstance(Identifier channelName, Supplier<String> networkProtocolVersion, Predicate<String> clientAcceptedVersions,
            Predicate<String> serverAcceptedVersions) {
        this.channelName = channelName;
        this.networkProtocolVersion = networkProtocolVersion;
        this.clientAcceptedVersions = clientAcceptedVersions;
        this.serverAcceptedVersions = serverAcceptedVersions;
    }

    /** The raw channel of the name ({@link #raw()}), made by {@code createInstance} or on the first listener. */
    private volatile legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel raw;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");

    /**
     * The raw channel carrying this instance's packets, made on first use. A name that the layer's own {@code SimpleChannel} already carries keeps
     * that channel (two transports on one name would clash): null then, and listeners on the instance get nothing, logged once.
     */
    synchronized legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel raw() {
        if (raw == null && legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel.existing(channelName) == null) {
            raw = new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(channelName, networkProtocolVersion);
        }
        if (raw == null && !warned) {
            warned = true;
            LOG.warn("A listener was added to the network instance of {}, which a SimpleChannel already carries; it gets no packets", channelName);
        }
        return raw;
    }

    private boolean warned;

    /** Forge's {@code addListener}: the listener's event type (client or server payload event, login payload event) selects the packets it gets. */
    public <T> void addListener(java.util.function.Consumer<T> eventListener) {
        var channel = raw();
        if (channel != null) channel.addListener(eventListener);
    }

    /** Forge's {@code addGatherListener}: a listener of the login payload gathering. */
    public <T> void addGatherListener(java.util.function.Consumer<T> eventListener) {
        var channel = raw();
        if (channel != null) channel.addGatherListener(eventListener);
    }

    /** Forge's {@code registerObject}: the object's {@code @SubscribeEvent} methods listen to the channel's events. */
    public void registerObject(Object target) {
        var channel = raw();
        if (channel != null) channel.registerObject(target);
    }

    /** Whether the other side has this channel. */
    public boolean isRemotePresent(net.minecraft.network.Connection manager) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(manager, null, ChannelIds.payloadId(channelName));
    }

    public Identifier getChannelName() {
        return channelName;
    }

    public Supplier<String> networkProtocolVersion() {
        return networkProtocolVersion;
    }

    public Predicate<String> clientAcceptedVersions() {
        return clientAcceptedVersions;
    }

    public Predicate<String> serverAcceptedVersions() {
        return serverAcceptedVersions;
    }
}
