package legacyconnector.v1_7_10.cpw.mods.fml.common;

import org.kylebeep.legacyconnector.core.flags.Flags;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public class FMLCommonHandler {
    /** The title screen's branding lines (FML's lists, read by reflection), filled by {@link #computeBranding()}. */
    private java.util.List<String> brandings;
    private java.util.List<String> brandingsNoMC;

    /** Phantoms: FML 1.4 to 1.6's tick handler lists, read and replaced by reflection to change the calling order (1.7.10 has tick events instead). */
    @Deprecated
    private java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> scheduledClientTicks;
    @Deprecated
    private java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> scheduledServerTicks;

    public static java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> mcc$get$scheduledClientTicks(FMLCommonHandler self) {
        return org.kylebeep.legacyconnector.v1_6_4.bridge.Ticks164.scheduled(Side.CLIENT);
    }

    public static void mcc$set$scheduledClientTicks(FMLCommonHandler self, java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> handlers) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.Ticks164.setScheduled(Side.CLIENT, handlers);
    }

    public static java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> mcc$get$scheduledServerTicks(FMLCommonHandler self) {
        return org.kylebeep.legacyconnector.v1_6_4.bridge.Ticks164.scheduled(Side.SERVER);
    }

    public static void mcc$set$scheduledServerTicks(FMLCommonHandler self, java.util.List<legacyconnector.v1_6_4.cpw.mods.fml.common.IScheduledTickHandler> handlers) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.Ticks164.setScheduled(Side.SERVER, handlers);
    }

    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();
    /** The "FML bus" (ticks, player login/logout, crafting) - separate from MinecraftForge.EVENT_BUS in 1.7.10. */
    private final EventBus bus = new EventBus("1.7.10-fml");

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    public EventBus bus() {
        return bus;
    }

    public void fireKeyInput() {
        bus.post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent());
    }

    public void fireMouseInput() {
        bus.post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.MouseInputEvent());
    }

    public Side getSide() {
        // No game side yet in the offline coremod probe: the side the coremod phase was started for
        if (FMLEnvironment.dist == null) return "SERVER".equals(Flags.SIDE.get()) ? Side.SERVER : Side.CLIENT;
        return FMLEnvironment.dist.isClient() ? Side.CLIENT : Side.SERVER;
    }

    /** Logical side of the calling thread: the integrated server thread counts as SERVER. */
    private static volatile boolean mcc$toldWorker;

    public Side getEffectiveSide() {
        Thread t = Thread.currentThread();
        String name = t.getName();
        if (name.equals("Server thread") || name.startsWith("Netty Server IO") || name.startsWith("Netty Epoll Server IO")
                || name.startsWith("Worker-Main") && !FMLEnvironment.dist.isClient()) {
            return Side.SERVER;
        }
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) return Side.SERVER;
        // world generation on a generation worker is the server's work (1.7.10/1.12.2 generated on the server thread)
        if (org.kylebeep.legacyconnector.core.ServerWork.serverSide()) {
            if (!mcc$toldWorker) {
                mcc$toldWorker = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Side").info("Effective side SERVER for world generation on {} (was {})", name, getSide());
            }
            return Side.SERVER;
        }
        return getSide();
    }

    /** The client's connection to its server; null on a dedicated server and while not connected. */
    public legacyconnector.v1_7_10.net.minecraft.network.NetworkManager getClientToServerNetworkManager() {
        return FMLEnvironment.dist.isClient() ? ClientConnection.get() : null;
    }

    /** Only loaded on the client. */
    private static final class ClientConnection {
        static legacyconnector.v1_7_10.net.minecraft.network.NetworkManager get() {
            return legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler.instance().getClientToServerNetworkManager();
        }
    }

    public MinecraftServer getMinecraftServerInstance() {
        var server = ServerLifecycleHooks.getCurrentServer();
        // while mods load 1.6.4/1.7.10 mods already had a server object (the stand-in), and read it in postInit
        return server == null ? MinecraftServer.getServer() : MinecraftServer.mcc$wrap(server);
    }

    /**
     * The side's handler, FML's client or server handler as in 1.7.10 (mods cast it): its {@code getServer()} is the server of the running world
     * (MCHeli registers its commands through it).
     */
    public IFMLSidedHandler getSidedDelegate() {
        return FMLEnvironment.dist.isClient() ? ClientSide.handler() : legacyconnector.v1_7_10.cpw.mods.fml.server.FMLServerHandler.instance();
    }

    /** Apart, so a dedicated server never links the client handler. */
    private static final class ClientSide {
        static IFMLSidedHandler handler() {
            return legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler.instance();
        }
    }

    /** A legacy mod giving up must not end the game: it fails (and is disabled) instead. */
    public void exitJava(int exitCode, boolean hardExit) {
        throw org.kylebeep.legacyconnector.compat.jdk.JdkCompat.exitRequested(exitCode);
    }

    public void raiseException(Throwable exception, String message, boolean stopGame) {
        FMLLog.log(org.apache.logging.log4j.Level.ERROR, exception, "Legacy mod raised: %s", message);
        if (stopGame) throw new RuntimeException(message, exception);
    }

    /** Adds a mod's source to the client's resources (mods that make containers at runtime: INpure's scripted mods). */
    /** Adds the mod loader to a crash report, as FML does for its details section. */
    public void enhanceCrashReport(legacyconnector.v1_7_10.net.minecraft.crash.CrashReport report,
            legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory category) {
        if (category == null) return;
        category.addCrashSection("Mod loader", "Legacy Connector (Forge 10.13.4.1614 emulation)");
    }

    public void addModToResourcePack(ModContainer container) {
        if (FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.mcc$addContainer(container);
    }

    /** FML 2.x {@code getMinecraftRootDirectory()}: the game directory the mods keep their config and data in (the layer's run directory). */
    public java.io.File getMinecraftRootDirectory() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile();
    }

    /** The directory that holds the running world's folder (mods append {@code getFolderName()}): saves/ on a client, the game directory on a server. */
    public java.io.File getSavesDirectory() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            var parent = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getParent();
            if (parent != null) return parent.toFile();
        }
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("saves").toFile();
    }

    /** Ends the program once the running world has stopped, or after ten seconds. */
    public void handleExit(int code) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            // the game's shutdown hook waits for this thread, so exiting from it would never end: the world stops first
            Thread exit = new Thread(() -> handleExit(code), "Legacy exit");
            server.halt(false);
            exit.start();
            return;
        }
        if (server != null) {
            server.halt(false);
            try {
                Thread running = server.getRunningThread();
                if (running != null) running.join(10_000);
            } catch (InterruptedException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Interrupted wait, exiting.");
            }
        }
        System.exit(code);
    }

    public void registerCrashCallable(Object callable) {
        if (callable instanceof ICrashCallable own) registerCrashCallable(own);
    }

    /** The lines FML printed on the title screen: Minecraft, Forge and FML versions and the mod counts. */
    public java.util.List<String> getBrandings(boolean includeMC) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (includeMC) lines.add("Minecraft 1.7.10");
        lines.add("MCP v9.05");
        lines.add("FML v7.10.99.99");
        lines.add("Minecraft Forge " + legacyconnector.v1_7_10.net.minecraftforge.common.ForgeVersion.getVersion());
        int n = Loader.instance().getModList().size();
        lines.add(n + " mod" + (n == 1 ? "" : "s") + " loaded, " + n + " mod" + (n == 1 ? "" : "s") + " active");
        return lines;
    }

    // Mods fire these themselves when they craft, smelt, pick up or teleport outside the vanilla paths.
    public void firePlayerRespawnEvent(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        bus().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent(player));
    }

    public void firePlayerCraftingEvent(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack crafted, legacyconnector.v1_7_10.net.minecraft.inventory.IInventory matrix) {
        bus().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.ItemCraftedEvent(player, crafted, matrix));
    }

    public void firePlayerSmeltedEvent(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.item.ItemStack smelted) {
        bus().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.ItemSmeltedEvent(player, smelted));
    }

    public void firePlayerItemPickupEvent(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem item) {
        bus().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.ItemPickupEvent(player, item));
    }

    public void firePlayerChangedDimensionEvent(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int from, int to) {
        bus().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent(player, from, to));
    }

    /** The language the player chose, in 1.7.10's spelling ({@code de_DE}); a server has none and answers {@code en_US}. */
    public String getCurrentLanguage() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return "en_US";
        return new legacyconnector.v1_7_10.net.minecraft.client.resources.LanguageManager().getCurrentLanguage().getLanguageCode();
    }

    /** FML builds the title screen's branding lines in here: {@link #getBrandings} computes them on demand, so there is nothing to cache. */
    public void computeBranding() {
        brandings = java.util.List.copyOf(getBrandings(true));
        brandingsNoMC = java.util.List.copyOf(getBrandings(false));
    }

    /** A chat or log line for this side: a client drops the formatting codes and the characters its font does not have, a server keeps the text. */
    public String stripSpecialChars(String message) {
        IFMLSidedHandler side = getSidedDelegate();
        return side == null ? message : side.stripSpecialChars(message);
    }

    /** The client tick edges FML fired itself: ticks reach mods through the modern tick events. */
    public void onPreClientTick() {
    }

    public void onPostClientTick() {
    }

    /** FML polled the dedicated server's console window here; the layer has no such window. */
    public void processWindowMessages() {
    }

    /** FML 1.7.10 lets mods' world data handlers add to the level data being saved; the modern level data is saved by the host. */
    public void handleWorldDataSave(legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler handler,
            legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo worldInfo, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tagCompound) {
    }

    public String getModName() {
        return "fml,forge,legacyconnector";
    }

    public ModContainer findContainerFor(Object mod) {
        var all = Loader.mcc$mods().values();
        for (ModContainer c : all) {
            if (c.getMod() == mod) return c;
        }
        // Mods also pass their id, or an instance created before the @Instance field was injected.
        for (ModContainer c : all) {
            if (mod instanceof String id && id.equalsIgnoreCase(c.getModId())) return c;
            if (mod != null && c.getMod() != null && c.getMod().getClass() == mod.getClass()) return c;
        }
        return org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
    }

    public org.apache.logging.log4j.Logger getFMLLogger() {
        return org.apache.logging.log4j.LogManager.getLogger("FML");
    }

    /** Becomes a line of the modern crash report's system details. */
    public void registerCrashCallable(ICrashCallable callable) {
        if (callable == null) return;
        String label;
        try {
            label = callable.getLabel();
        } catch (RuntimeException | LinkageError e) {
            label = null;
        }
        net.neoforged.fml.CrashReportCallables.registerCrashCallable(label == null ? callable.getClass().getName() : label, () -> {
            try {
                return String.valueOf(callable.call());
            } catch (Throwable t) {
                return "~~ERROR~~ " + t.getClass().getSimpleName() + ": " + t.getMessage();
            }
        });
    }

    public void showGuiScreen(Object screen) {
        if (screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen gui) {
            net.minecraft.client.Minecraft.getInstance().execute(() -> legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(gui));
        }
    }
}
