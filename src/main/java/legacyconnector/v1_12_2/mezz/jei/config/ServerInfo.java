package legacyconnector.v1_12_2.mezz.jei.config;

/** What JEI 4 (1.12.2) knew about the server. */
public final class ServerInfo {
    /** For unit tests, which have no server. */
    public static volatile boolean mcc$connected;

    private ServerInfo() {
    }

    /**
     * Whether the server takes JEI's packets. Mods ask before they send the transfer packet, and that packet is carried and answered by the
     * layer ({@code ProxyCommon.sendPacketToServer}): so it is the layer on the server that counts, not the modern JEI.
     */
    public static boolean isJeiOnServer() {
        if (mcc$connected) return true;
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        var connection = minecraft == null ? null : minecraft.getConnection();
        return connection != null && connection.hasChannel(org.kylebeep.legacyconnector.core.network.LegacyPayload.TYPE);
    }
}
