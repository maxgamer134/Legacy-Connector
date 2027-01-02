package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** FML's client side: the client, its player and world, screens, and texture error tracking. It is the client's sided delegate. */
public class FMLClientHandler implements legacyconnector.v1_12_2.net.minecraftforge.fml.common.IFMLSidedHandler {
    private static final FMLClientHandler INSTANCE = new FMLClientHandler();

    /** FML's records of textures that failed to load (private; mods read them by reflection to report broken textures: Blood Magic). They stay empty here. */
    @SuppressWarnings("unused")
    private final com.google.common.collect.SetMultimap<String, ResourceLocation> missingTextures = com.google.common.collect.HashMultimap.create();
    @SuppressWarnings("unused")
    private final java.util.Set<String> badTextureDomains = new java.util.HashSet<>();

    /** FML's list of the game's default resource packs, the same list as {@code Minecraft.defaultResourcePacks} (Fence Overhaul adds to it by reflection). */
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> resourcePackList;

    /** The mods' config screen factories, private in FML too ({@link #mcc$get$guiFactories}). */
    @SuppressWarnings("unused")
    private com.google.common.collect.BiMap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, IModGuiFactory> guiFactories;

    public static com.google.common.collect.BiMap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, IModGuiFactory> mcc$get$guiFactories(FMLClientHandler h) {
        return org.kylebeep.legacyconnector.v1_12_2.client.ConfigScreens1122.factories();
    }

    public static FMLClientHandler instance() {
        if (INSTANCE.resourcePackList == null) {
            try {
                INSTANCE.resourcePackList = INSTANCE.getClient().mcc$defaultResourcePacks();
            } catch (RuntimeException | LinkageError e) {
                // no client yet
            }
        }
        return INSTANCE;
    }

    public Minecraft getClient() {
        return Minecraft.getMinecraft();
    }

    /** The handler of the connection to the server, null when not in a world. */
    public legacyconnector.v1_12_2.net.minecraft.network.INetHandler getClientPlayHandler() {
        return getClient().getConnection();
    }

    public void connectToServerAtStartup(String host, int port) {
        org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.connect(null, new net.minecraft.client.multiplayer.resolver.ServerAddress(host, port), host + ":" + port, null);
    }

    public EntityPlayerSP getClientPlayerEntity() {
        return Minecraft.mcc$get$player(getClient());
    }

    /** The thread a packet of this handler is worked off on: the server's for what a client sent, else the client's. */
    public legacyconnector.v1_12_2.net.minecraft.util.IThreadListener getWorldThread(legacyconnector.v1_12_2.net.minecraft.network.INetHandler net) {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getWorldThread(net);
    }

    public WorldClient getWorldClient() {
        return Minecraft.mcc$get$world(getClient());
    }

    /** OptiFine does not exist for this game; mods use this to switch off their workarounds. */
    /** Lines the title screen adds to its branding: none (the layer has no optifine container to name). */
    public java.util.List<String> getAdditionalBrandingInformation() {
        return java.util.Collections.emptyList();
    }

    public boolean hasOptifine() {
        return false;
    }

    /** Shows the screen when the player is the client's own player (FML ignored other players). */
    public void displayGuiScreen(EntityPlayer player, GuiScreen gui) {
        if (player == null || player == getClientPlayerEntity()) getClient().displayGuiScreen(gui);
    }

    public void showGuiScreen(Object clientGuiElement) {
        if (clientGuiElement instanceof GuiScreen gui) getClient().displayGuiScreen(gui);
    }

    public GuiScreen getCurrentScreen() {
        return Minecraft.mcc$get$currentScreen(getClient());
    }

    public boolean isGUIOpen(Class<? extends GuiScreen> gui) {
        GuiScreen current = getCurrentScreen();
        return current != null && gui != null && current.getClass() == gui;
    }

    public void trackMissingTexture(ResourceLocation resourceLocation) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").debug("Legacy mod texture missing: {}", resourceLocation);
    }

    public void trackBrokenTexture(ResourceLocation resourceLocation, String error) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").debug("Legacy mod texture broken: {} ({})", resourceLocation, error);
    }

    public boolean isLoading() {
        return net.minecraft.client.Minecraft.getInstance().getOverlay() != null;
    }

    public void refreshResources() {
        org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.refreshResources();
    }

    public legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side getSide() {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT;
    }

    public legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side getEffectiveSide() {
        return net.minecraft.client.Minecraft.getInstance().isSameThread() ? legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT
                : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER;
    }

    public java.io.File getSavesDirectory() {
        return getSavesDir();
    }

    public java.io.File getSavesDir() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("saves").toFile();
    }

    public String getCurrentLanguage() {
        return net.minecraft.client.Minecraft.getInstance().options.languageCode;
    }
    /** The config screen factory of a mod (its {@code @Mod(guiFactory)}, or Forge's default screen for {@code @Config} mods). */
    public IModGuiFactory getGuiFactoryFor(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer selectedMod) {
        return selectedMod == null ? null : org.kylebeep.legacyconnector.v1_12_2.client.ConfigScreens1122.factoryFor(selectedMod.getModId());
    }

    /** Reloads the resource packs; the modern game reloads everything (Forge's selective reload has no counterpart). */
    public void refreshResources(legacyconnector.v1_12_2.net.minecraftforge.client.resource.IResourceType... inclusion) {
        refreshResources(legacyconnector.v1_12_2.net.minecraftforge.client.resource.ReloadRequirements.include(inclusion));
    }

    /** {@link #refreshResources(java.util.function.Predicate)} on the client thread; done once the returned task has run. */
    public com.google.common.util.concurrent.ListenableFuture<Object> scheduleResourcesRefresh(
            java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraftforge.client.resource.IResourceType> predicate) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> refreshResources(predicate));
    }

    /** The listeners are asked with this predicate when Forge's selective reload is on in its configuration; the reload itself is a whole one. */
    public void refreshResources(java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraftforge.client.resource.IResourceType> predicate) {
        var state = legacyconnector.v1_12_2.net.minecraftforge.client.resource.SelectiveReloadStateHandler.INSTANCE;
        state.beginReload(predicate);
        try {
            refreshResources();
        } finally {
            state.endReload();
        }
    }

    public legacyconnector.v1_12_2.net.minecraft.network.NetworkManager getClientToServerNetworkManager() {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        return connection == null ? null : legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.mcc$of(connection.getConnection());
    }

    /** The integrated server while a world runs (null in the menus and on a remote server). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getServer() {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
    }

    /** Lets the window answer; a test puts its own here. */
    static Runnable mcc$pump = () -> org.lwjgl.glfw.GLFW.glfwPollEvents();

    /** As FML: on Windows only (it marks a window that does not answer as hung). GLFW allows it on the window's own thread only. */
    @Override
    public void processWindowMessages() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && mc.isSameThread()) mcc$pump(net.minecraft.Util.getPlatform());
    }

    static void mcc$pump(net.minecraft.Util.OS system) {
        if (system == net.minecraft.Util.OS.WINDOWS) mcc$pump.run();
    }

    /** A client drops the formatting codes and the characters its font does not have. */
    @Override
    public String stripSpecialChars(String message) {
        return org.kylebeep.legacyconnector.core.FontChars.strip(message);
    }

    /** FML drew its own loading or error screen here; the modern game has its own loading overlay, so nothing is drawn. */
    public boolean handleLoadingScreen(legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution scaledResolution) {
        return false;
    }

    /**
     * Draws the dimension's own clouds; true when that was done. Forge's own fast cloud renderer came next there; the modern game draws its
     * clouds itself, so without a dimension's renderer the caller draws them as 1.12.2 did with Forge's renderer switched off.
     */
    public boolean renderClouds(int cloudTicks, float partialTicks) {
        WorldClient world = getWorldClient();
        var provider = world == null ? null : legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(world);
        var renderer = provider == null ? null : provider.getCloudRenderer();
        if (renderer == null) return false;
        renderer.render(partialTicks, world, getClient());
        return true;
    }

    /** The mod list, opened from the pause menu's "Mod Options" button. */
    public void showInGameModOptions(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngameMenu guiIngameMenu) {
        showGuiScreen(new GuiModList(guiIngameMenu));
    }

    /** Takes FML's mark off a server's description. */
    public String fixDescription(String description) {
        String mark = ":NOFML\u00a7r";
        return description.endsWith(mark) ? description.substring(0, description.length() - mark.length()) + "\u00a7r" : description;
    }

    /** Rebuilds the world's chunk meshes (after a mod changed how its blocks render). */
    public void reloadRenderers() {
        org.kylebeep.legacyconnector.client.RendererReload.request();
    }

    // ------------------------------------------------------------------ area R2b

    /**
     * Forge started a fresh table of the servers' mod lists before a server list or a direct connection (filled by the pings); the modern
     * server list keeps its own, so there is nothing to reset.
     */
    public void setupServerList() {
    }

    /** Connects to a server from a screen (the game's connecting screen; back to the screen when it fails). */
    public void connectToServer(GuiScreen guiMultiplayer, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData serverEntry) {
        if (serverEntry == null) return;
        org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.connect(guiMultiplayer, serverEntry.serverIP, serverEntry);
    }

    /** FML's packs by mod id: one per mod, also in {@link #resourcePackList} (mods insert their own packs next to theirs by index). */
    private final java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> resourcePackMap = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Lists the pack of every loaded mod, as FML did before it constructed them: mods read {@link #resourcePackList} by reflection and walk each pack's
     * files (its {@code File}, or the open {@code ZipFile} of a jar) to find what they load, since 1.12's resource manager lists nothing.
     */
    public static void mcc$addModPacks() {
        FMLClientHandler handler = instance();
        int listed = 0;
        for (var container : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList().values()) {
            String modId = container.getModId();
            try {
                if (container.getSource() == null || !container.getSource().exists()
                        || org.kylebeep.legacyconnector.core.ForgeContainers.isForge(container.getSource())) continue; // Forge itself, or a mod another version of the layer runs and serves
                if (mcc$packOfItsOwn(container)) handler.addModAsResource(container);
                var pack = handler.getResourcePackFor(modId);
                if (pack == null) continue;
                pack.getResourceDomains(); // opens a jar's ZipFile, which 1.12's first resource load had done before a mod could read the field
                listed++;
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("No resource pack for {}: {}", modId, e.toString());
            }
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").info("1.12.2: {} mod resource pack(s) listed", listed);
    }

    /**
     * Whether the container names a pack class of its own. FML made the pack of every mod from {@code getCustomResourcePackClass()}: a coremod's container
     * serves files it fetched or made so, which are not in its jar.
     */
    static boolean mcc$packOfItsOwn(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer container) {
        Class<?> type = container.getCustomResourcePackClass();
        return type != null && type != FMLFileResourcePack.class && type != FMLFolderResourcePack.class;
    }

    /** The packs of {@link #addModAsResource}: files the game does not serve by itself. */
    private static final java.util.Set<Object> ADDED = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * Adds the pack of a container a mod made for files of its own (a folder of content packs). Like FML's, it is in the list of the default
     * packs from now on, and it is the pack of the container's mod id, also when that mod had one.
     */
    public void addModAsResource(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer container) {
        Class<?> type = container.getCustomResourcePackClass();
        if (type == null) return;
        try {
            var pack = (legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack) type
                    .getConstructor(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.class).newInstance(container);
            legacyconnector.v1_12_2.net.minecraft.client.resources.data.PackMetadataSection meta = pack.getPackMetadata(getClient().metadataSerializer, "pack");
            if (meta != null && meta.getPackFormat() == 2) pack = new legacyconnector.v1_12_2.net.minecraft.client.resources.LegacyV2Adapter(pack);
            ADDED.add(pack);
            var list = resourcePackList != null ? resourcePackList : getClient().mcc$defaultResourcePacks();
            synchronized (list) {
                list.add(pack);
            }
            resourcePackMap.put(container.getModId(), pack);
        } catch (NoSuchMethodException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").error("The container {} (type {}) returned an invalid class for its resource pack.",
                    container.getName(), container.getClass().getName());
        } catch (Exception e) {
            throw new RuntimeException("An unexpected exception occurred constructing the custom resource pack for " + container.getName() + " ("
                    + container.getModId() + ")", e);
        }
    }

    /** Whether a mod added this pack through {@link #addModAsResource}. */
    public static boolean mcc$isAddedPack(Object pack) {
        return ADDED.contains(pack);
    }

    /** Whether this is the plain pack of a mod's own files, which the game serves already (translated): the layer's lookups in added packs skip it. */
    public static boolean mcc$isModPack(Object pack) {
        return pack != null && !ADDED.contains(pack) && (pack.getClass() == FMLFileResourcePack.class || pack.getClass() == FMLFolderResourcePack.class);
    }

    /** The resource pack of a mod's files (its jar or folder), or null for an unknown mod. */
    public legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack getResourcePackFor(String modId) {
        if (modId == null) return null;
        var known = resourcePackMap.get(modId);
        if (known != null) return known;
        var pack = mcc$newPack(modId);
        if (pack == null) return null;
        var first = resourcePackMap.putIfAbsent(modId, pack);
        if (first != null) return first;
        try {
            if (legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager()
                    instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager manager) manager.mcc$addModPack(pack);
        } catch (RuntimeException | LinkageError e) {
            // no client resource manager yet: the pack is still in the list
        }
        var list = resourcePackList;
        if (list != null) {
            synchronized (list) {
                if (!list.contains(pack)) list.add(pack);
            }
        }
        return pack;
    }

    private legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack mcc$newPack(String modId) {
        // a legacy mod: FML's pack over its jar or folder, which knows its mod container
        var legacy = modId == null ? null : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get(modId);
        if (legacy != null && legacy.getSource() != null && legacy.getSource().exists()) {
            return legacy.getSource().isDirectory() ? new FMLFolderResourcePack(legacy) : new FMLFileResourcePack(legacy);
        }
        var file = modId == null ? null : net.neoforged.fml.ModList.get().getModFileById(modId);
        if (file == null) return null;
        java.io.File path = file.getFile().getFilePath().toFile();
        return path.isDirectory() ? new legacyconnector.v1_12_2.net.minecraft.client.resources.FolderResourcePack(path)
                : new legacyconnector.v1_12_2.net.minecraft.client.resources.FileResourcePack(path);
    }

    /** Opens a world of the world list, as its Play button does (the game asks itself about backups and experimental settings). */
    public void tryLoadExistingWorld(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWorldSelection selectWorldGUI,
            legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSummary comparator) {
        if (comparator == null) return;
        getClient().launchIntegratedServer(comparator.getFileName(), comparator.getDisplayName(), null);
    }

    /** Whether FML is showing a loading error in place of the game: a mod that fails is left out here and reported, so the game never is. */
    public boolean hasError() {
        return false;
    }
}
