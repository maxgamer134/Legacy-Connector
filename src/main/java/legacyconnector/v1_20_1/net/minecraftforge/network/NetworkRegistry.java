package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.resources.ResourceLocation;

/** Forge 1.20.1's channel factory. Version negotiation is not enforced: NeoForge's payload registration is marked optional. */
public class NetworkRegistry {
    public static final String ABSENT = "ABSENT 🤔";
    /** Mods of Forge 47.x read {@code NetworkRegistry.ABSENT} as a {@code ChannelData}; the loader points those reads here (mc-fields.tsv), the string stays for older builds. */
    public static final ServerStatusPing$ChannelData ABSENT_DATA = new ServerStatusPing$ChannelData(ResourceLocation.withDefaultNamespace("absent"), ABSENT, false);
    public static final String ACCEPTVANILLA = "ALLOWVANILLA 👌";

    public static SimpleChannel newSimpleChannel(ResourceLocation name, Supplier<String> networkProtocolVersion, Predicate<String> clientAcceptedVersions,
            Predicate<String> serverAcceptedVersions) {
        return new SimpleChannel(name, networkProtocolVersion, clientAcceptedVersions, serverAcceptedVersions);
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel newEventChannel(ResourceLocation name, Supplier<String> version,
            Predicate<String> clientAcceptedVersions, Predicate<String> serverAcceptedVersions) {
        return new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(name, version);
    }

    /**
     * Forge's private lookup of an existing channel by name, which mods call reflectively (GeckoLib 3: "use the channel if another copy made it, else
     * create it"; a relocated copy shaded into another mod finds the real library's channel). A channel built on the returned instance shares the name
     * with the first one: both get every packet of it ({@link SimpleChannel}).
     */
    @SuppressWarnings("unused")
    private static java.util.Optional<NetworkInstance> findTarget(ResourceLocation channel) {
        SimpleChannel c = SimpleChannel.existing(channel);
        if (c == null) return java.util.Optional.empty();
        String version = c.version();
        return java.util.Optional.of(new NetworkInstance(channel, () -> version, v -> true, v -> true));
    }

    /**
     * Forge's private factory of a channel's instance, which mods call reflectively to build their own copy of Forge's {@code SimpleChannel} class on
     * it (Pixelmon 9). The instance's raw channel is made now, so it is registered with the payload types like a channel made with {@link #newEventChannel}.
     */
    @SuppressWarnings("unused")
    private static NetworkInstance createInstance(ResourceLocation name, Supplier<String> networkProtocolVersion, Predicate<String> clientAcceptedVersions,
            Predicate<String> serverAcceptedVersions) {
        NetworkInstance instance = new NetworkInstance(name, networkProtocolVersion, clientAcceptedVersions, serverAcceptedVersions);
        instance.raw();
        return instance;
    }

    public static Predicate<String> acceptMissingOr(String version) {
        return v -> true;
    }

    public static Predicate<String> acceptMissingOr(Predicate<String> versionCheck) {
        return v -> true;
    }

    /** {@code ChannelBuilder.named(id).networkProtocolVersion(() -> V).clientAcceptedVersions(V::equals).serverAcceptedVersions(V::equals).simpleChannel()}. */
    public static class ChannelBuilder {
        private final ResourceLocation name;
        private Supplier<String> version = () -> "1";

        private ChannelBuilder(ResourceLocation name) {
            this.name = name;
        }

        public static ChannelBuilder named(ResourceLocation name) {
            return new ChannelBuilder(name);
        }

        public ChannelBuilder networkProtocolVersion(Supplier<String> version) {
            this.version = version;
            return this;
        }

        public ChannelBuilder clientAcceptedVersions(Predicate<String> accepted) {
            return this;
        }

        public ChannelBuilder serverAcceptedVersions(Predicate<String> accepted) {
            return this;
        }

        public SimpleChannel simpleChannel() {
            return new SimpleChannel(name, version, v -> true, v -> true);
        }

        /** {@code ...eventNetworkChannel()}: the raw channel (CoFH Core's packet handler), see {@link legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel}. */
        public legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel eventNetworkChannel() {
            return new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(name, version);
        }
    }
}
