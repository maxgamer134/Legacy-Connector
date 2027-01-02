package legacyconnector.v1_7_10.cpw.mods.fml.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient;

public class FMLClientHandler implements legacyconnector.v1_7_10.cpw.mods.fml.common.IFMLSidedHandler {
    private static final FMLClientHandler INSTANCE = new FMLClientHandler();

    public static FMLClientHandler instance() {
        return INSTANCE;
    }

    @Override
    public String stripSpecialChars(String message) {
        return org.kylebeep.legacyconnector.core.FontChars.strip(message);
    }

    /** Records a texture that failed to load (FML showed them in its error screen); logged instead. */
    public void trackBrokenTexture(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location, String error) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").warn("Broken texture {}: {}", location, error);
    }

    public void trackMissingTexture(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").warn("Missing texture {}", location);
    }

    /** FML's reference to the game's list of default packs, the same list as {@code Minecraft.defaultResourcePacks} (mods add to either by reflection). */
    private final java.util.List resourcePackList = org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks.DEFAULT_PACKS;
    private final java.util.Map resourcePackMap = new java.util.HashMap();

    public Minecraft getClient() {
        return Minecraft.getMinecraft();
    }

    public EntityClientPlayerMP getClientPlayerEntity() {
        return Minecraft.mcc$get$thePlayer(getClient());
    }

    public WorldClient getWorldClient() {
        return Minecraft.mcc$get$theWorld(getClient());
    }

    @Override
    public void showGuiScreen(Object screen) {
        if (screen instanceof GuiScreen s || screen == null) getClient().displayGuiScreen((GuiScreen) screen);
    }

    /**
     * Opens a client-only screen (books, manuals) for the player. FML did so for the client's own player only: a block activated in single player
     * asks a second time with the server's player.
     */
    public void displayGuiScreen(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, GuiScreen screen) {
        if (player instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) return;
        getClient().displayGuiScreen(screen);
    }

    public boolean isGUIOpen(Class<? extends GuiScreen> type) {
        GuiScreen current = Minecraft.mcc$get$currentScreen(getClient());
        return current != null && type.isInstance(current);
    }

    public boolean hasOptifine() {
        return false;
    }

    public legacyconnector.v1_7_10.net.minecraft.network.INetHandler getClientPlayHandler() {
        return legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE;
    }

    public String getCurrentLanguage() {
        return net.minecraft.client.Minecraft.getInstance().options.languageCode;
    }

    // ------------------------------------------------------------------ resource packs

    /**
     * The pack serving a mod's assets (FML made one per mod at startup; here on first request, over the mod's jar or folder). Mods
     * read other mods' textures through it (Tinkers' texture generators of Extra Utilities and Avaritia).
     */
    @SuppressWarnings("unchecked")
    public legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack getResourcePackFor(String modId) {
        Object pack = resourcePackMap.get(modId);
        if (pack == null && modId != null) {
            var container = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getIndexedModList().get(modId);
            if (container != null && container.getSource() != null && container.getSource().exists()) {
                pack = mcc$packFor(container);
                if (pack != null) {
                    resourcePackMap.put(modId, pack);
                    resourcePackList.add(pack);
                }
            }
        }
        return (legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack) pack;
    }

    /** Lists the pack of every loaded mod, as FML did: mods read {@link #resourcePackList} by reflection to search the other mods' files. */
    public static void mcc$addModPacks() {
        for (var mod : new java.util.ArrayList<>(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getIndexedModList().entrySet())) {
            String modId = mod.getKey();
            if (org.kylebeep.legacyconnector.core.ForgeContainers.isForge(mod.getValue().getSource())) continue;
            try {
                INSTANCE.getResourcePackFor(modId);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/ModPacks").warn("No resource pack for {}: {}", modId, e.toString());
            }
        }
    }

    /**
     * Adds a mod container's pack to the game's resources (Carpenter's Blocks registers a container over the textures it
     * generates). Packs of loaded legacy mods are already served (translated); others are served as they are by LegacyModPacks.
     */
    @SuppressWarnings("unchecked")
    public void addModAsResource(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer container) {
        if (container == null) return;
        Object pack = mcc$packFor(container);
        if (pack == null) return;
        resourcePackList.add(pack);
        resourcePackMap.put(container.getModId(), pack);
        if (!(container instanceof org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710)) {
            org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.mcc$addContainer(container);
        }
    }

    private static Object mcc$packFor(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer container) {
        try {
            Class<?> cls = container.getCustomResourcePackClass();
            if (cls == null) {
                if (container.getSource() == null) return null;
                cls = container.getSource().isDirectory() ? FMLFolderResourcePack.class : FMLFileResourcePack.class;
            }
            Object pack = cls.getConstructor(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.class).newInstance(container);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks.container(pack);
            return pack;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/ModPacks").warn("No resource pack for {}: {}", container.getModId(), e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------ config screens, servers and saves

    /** The mod's {@code @Mod(guiFactory)} instance, or null; the answer of a coremod's hook at the head of this method goes first. */
    public IModGuiFactory getGuiFactoryFor(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer container) {
        IModGuiFactory edited = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.GUI_FACTORY.listed() ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.guiFactory(container) : null;
        if (edited != null) return edited;
        if (!(container instanceof org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710 legacy)) return null;
        return org.kylebeep.legacyconnector.v1_7_10.client.LegacyConfigScreens.factory(legacy.record());
    }

    /** Joins a server entry, coming back to the current screen if the connection fails. */
    public void connectToServer(GuiScreen guiMultiplayer, legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData serverEntry) {
        if (serverEntry == null || serverEntry.serverIP == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var modern = new net.minecraft.client.multiplayer.ServerData(serverEntry.serverName == null ? serverEntry.serverIP : serverEntry.serverName,
                serverEntry.serverIP, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
        net.minecraft.client.gui.screens.Screen parent = mc.screen != null ? mc.screen : new net.minecraft.client.gui.screens.TitleScreen();
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(parent, mc,
                net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(serverEntry.serverIP), modern, false, null);
    }

    /** FML reset its extended server list data (mod lists of pinged servers) here; the modern game keeps its own. */
    public void setupServerList() {
    }

    /** The game's folder of worlds. */
    public java.io.File getSavesDirectory() {
        return getSavesDir();
    }

    /** FML held a player's login back until the server was ready; the modern game does so itself, and here as there nothing is started. */
    public void startIntegratedServer(String id, String name, legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings) {
    }

    /** Joins the server of the game's command line; the title screen is behind it. */
    public void connectToServerAtStartup(String host, int port) {
        connectToServer(null, new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData("Command Line", host + ":" + port));
    }

    public java.io.File getSavesDir() {
        return new java.io.File(getClient().mcDataDir, "saves");
    }

    /** The integrated server (single player and LAN), or null when connected to a remote server. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer getServer() {
        var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(server);
    }

    /** FML drew its own notification screens over the loading screen; there are none, so the game's loading screen draws. */
    public boolean handleLoadingScreen(legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution scaledResolution) {
        return false;
    }

    private net.minecraft.network.Connection mcc$connection;
    private legacyconnector.v1_7_10.net.minecraft.network.NetworkManager mcc$networkManager;

    /** The client's connection to the server (null when not connected), seen as a legacy NetworkManager. */
    public legacyconnector.v1_7_10.net.minecraft.network.NetworkManager getClientToServerNetworkManager() {
        var listener = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (listener == null) return null;
        net.minecraft.network.Connection connection = listener.getConnection();
        if (connection != mcc$connection || mcc$networkManager == null) {
            mcc$connection = connection;
            mcc$networkManager = new legacyconnector.v1_7_10.net.minecraft.network.NetworkManager() {
                @Override
                public boolean isLocalChannel() {
                    return connection.isMemoryConnection();
                }

                @Override
                public boolean isChannelOpen() {
                    return connection.isConnected();
                }

                @Override
                public java.net.SocketAddress getSocketAddress() {
                    return connection.getRemoteAddress();
                }

                @Override
                public io.netty.channel.Channel channel() {
                    return connection.channel();
                }
            };
        }
        return mcc$networkManager;
    }

    /** Whether the game is still loading its mods and resources. */
    public boolean isLoading() {
        return net.minecraft.client.Minecraft.getInstance().getOverlay() != null;
    }

    /** Starts the saved world of that folder, as the world list did. */
    public void tryLoadExistingWorld(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSelectWorld selectWorldGUI, String dirName, String saveName) {
        getClient().launchIntegratedServer(dirName, saveName, null);
    }
}
