package legacyconnector.v1_20_1.net.minecraftforge.network;

/** Forge 1.20.1's network constants ({@code NetworkConstants.IGNORESERVERONLY} marks a server-only mod). */
public final class NetworkConstants {
    private NetworkConstants() {
    }

    public static final String IGNORESERVERONLY = "OHNOES😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱😱";
    public static final String NETVERSION = "FML3";
    public static final int FMLNETVERSION = 3;
    /** Forge's network log marker. */
    public static final org.apache.logging.log4j.Marker NETWORK = org.apache.logging.log4j.MarkerManager.getMarker("FMLNETWORK");
    public static final net.minecraft.resources.Identifier FML_HANDSHAKE_RESOURCE = net.minecraft.resources.Identifier.fromNamespaceAndPath("fml", "handshake");
    /**
     * Forge's login handshake channel: mods added their own login messages to it (a server-side companion's packets). Its messages travel as the
     * layer's other login messages do ({@code LoginExchange}); like every legacy channel it is optional, so a server without it is still joined.
     */
    public static final legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel handshakeChannel = NetworkRegistry.newSimpleChannel(
            FML_HANDSHAKE_RESOURCE, () -> NETVERSION, version -> true, version -> true);
}
