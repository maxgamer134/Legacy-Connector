package legacyconnector.v1_12_2.net.minecraft.client.multiplayer;

/**
 * The "connecting to server" screen: displaying it starts the game's own connection (and its connecting screen), returning to the parent
 * screen when the connection fails.
 */
public class GuiConnecting extends legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen {
    private final legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen previousGuiScreen;
    private final String host;
    private final ServerData server;
    private final net.minecraft.client.multiplayer.resolver.ServerAddress address;
    private boolean started;

    public GuiConnecting(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen parent, legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc,
            ServerData serverData) {
        this.previousGuiScreen = parent;
        this.server = serverData;
        this.host = serverData == null ? "" : serverData.serverIP;
        this.address = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(host == null ? "" : host);
    }

    public GuiConnecting(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen parent, legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc,
            String hostName, int port) {
        this.previousGuiScreen = parent;
        this.server = null;
        this.host = port == 25565 ? hostName : hostName + ":" + port;
        this.address = new net.minecraft.client.multiplayer.resolver.ServerAddress(hostName, port); // read already: 1.12.2 read no text here, so a coremod's hook of that is not asked
    }

    /** Where it connects to. */
    public net.minecraft.client.multiplayer.resolver.ServerAddress mcc$address() {
        return address;
    }

    @Override
    public void initGui() {
        super.initGui();
        if (started) return;
        started = true;
        org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.connect(previousGuiScreen, address, host, server);
    }
}
