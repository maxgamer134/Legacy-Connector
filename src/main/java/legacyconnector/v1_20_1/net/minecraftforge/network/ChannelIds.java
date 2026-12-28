package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/**
 * The payload ids of legacy channels. A channel's payload id is its name, except where NeoForge 1.21.1 refuses the name: payloads of the {@code minecraft}
 * namespace belong to the game there, while Forge 25-47 took any name, and a mod that names its channel without a namespace
 * ({@code new Identifier("mymod-channel")}) gets {@code minecraft}. Such a channel travels as {@code legacyconnector:mc_<path>}, a pure function of
 * the name, so both sides agree; the mod keeps seeing its own name.
 * <p>
 * Channels are registered one by one through {@link #register}: one that NeoForge refuses is reported with its mod and stays without a network, where the
 * exception would fail the network setup of the whole layer.
 */
public final class ChannelIds {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
    /** The mod that made each channel (the first of a name). */
    private static final Map<Identifier, String> MODS = new ConcurrentHashMap<>();
    /** Channels no registration of which succeeded. */
    private static final Set<Identifier> REFUSED = ConcurrentHashMap.newKeySet();
    private static final Set<Identifier> REGISTERED = ConcurrentHashMap.newKeySet();

    private ChannelIds() {}

    /** The id the channel's payloads have on the network. */
    public static Identifier payloadId(Identifier name) {
        return name.getNamespace().equals("minecraft") ? Identifier.fromNamespaceAndPath("legacyconnector", "mc_" + name.getPath()) : name;
    }

    /** The channel version for NeoForge, which refuses a blank one (Forge did not look at it). */
    public static String version(String version) {
        return version == null || version.isBlank() ? "1" : version;
    }

    /** Remembers which mod makes the channel, for the report. */
    public static void created(Identifier name) {
        String mod = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.activeMod();
        if (mod != null) MODS.putIfAbsent(name, mod);
    }

    /** Runs the registration of one channel; a failure is logged and leaves the other channels alone. */
    public static void register(Identifier name, Runnable registration) {
        try {
            registration.run();
            REGISTERED.add(name);
            REFUSED.remove(name);
        } catch (RuntimeException | LinkageError e) {
            if (!REGISTERED.contains(name)) REFUSED.add(name);
            LOG.error("Network channel {} of mod {} could not be registered, its messages are not sent: {}", name, MODS.getOrDefault(name, "(unknown)"), e.toString());
        }
    }

    /** The mod that made the channel, or null when it is not known. */
    public static String mod(Identifier name) {
        return MODS.get(name);
    }

    /** Whether NeoForge refused the channel: a payload of it cannot be sent. */
    public static boolean refused(Identifier name) {
        return REFUSED.contains(name);
    }
}
