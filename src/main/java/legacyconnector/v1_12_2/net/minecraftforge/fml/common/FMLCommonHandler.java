package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public class FMLCommonHandler {
    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();
    private static final ThreadLocal<Side> MCC_EFFECTIVE_SIDE = new ThreadLocal<>();
    /** Set on the server's threads and handed to the threads they start: 1.12.2 told the side by the thread group, which is inherited. */
    private static final InheritableThreadLocal<Boolean> MCC_SERVER_THREADS = new InheritableThreadLocal<>();

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    /** 1.12.2 merged the FML bus into Forge's. */
    public EventBus bus() {
        return MinecraftForge.EVENT_BUS;
    }

    public Side getSide() {
        return FMLEnvironment.dist.isClient() ? Side.CLIENT : Side.SERVER;
    }

    public Side getEffectiveSide() {
        return mcc$effectiveSide(true);
    }

    /**
     * For jars of 1.8.9 to 1.10.2 (a redirect of their calls): that FML asked the thread's name only, so a thread the server started under a name of its
     * own was the client's.
     */
    public Side mcc$effectiveSideByName() {
        return mcc$effectiveSide(false);
    }

    private Side mcc$effectiveSide(boolean startedThreadsInherit) {
        Side contextual = MCC_EFFECTIVE_SIDE.get();
        if (contextual != null) return contextual;
        Thread t = Thread.currentThread();
        String name = t.getName();
        var server = ServerLifecycleHooks.getCurrentServer();
        if (name.equals("Server thread") || name.startsWith("Netty Server IO") || name.startsWith("Netty Epoll Server IO")
                || server != null && server.isSameThread()) {
            if (MCC_SERVER_THREADS.get() == null) MCC_SERVER_THREADS.set(Boolean.TRUE);
            return Side.SERVER;
        }
        // not the game's shared pools: whichever thread first has work for them starts their threads, and both sides use them
        boolean started = MCC_SERVER_THREADS.get() != null && !(Thread.currentThread() instanceof java.util.concurrent.ForkJoinWorkerThread)
                && !name.startsWith("IO-Worker");
        if (started && startedThreadsInherit) return Side.SERVER;
        // world generation on a generation worker is the server's work (1.7.10/1.12.2 generated on the server thread)
        if (org.kylebeep.legacyconnector.core.ServerWork.serverSide()) return Side.SERVER;
        return started ? Side.CLIENT : getSide();
    }

    /** Scope a synthetic entity callback to the entity's logical side; retain nested context. */
    public static Side mcc$enterEffectiveSide(Side side) {
        Side previous = MCC_EFFECTIVE_SIDE.get();
        if (side != null) MCC_EFFECTIVE_SIDE.set(side);
        return previous;
    }

    public static void mcc$restoreEffectiveSide(Side previous) {
        if (previous == null) MCC_EFFECTIVE_SIDE.remove();
        else MCC_EFFECTIVE_SIDE.set(previous);
    }

    /** Becomes a section of the modern crash report's system details. */
    public void registerCrashCallable(ICrashCallable callable) {
        if (callable == null) return;
        String label;
        try {
            label = callable.getLabel();
        } catch (RuntimeException | LinkageError e) {
            label = callable.getClass().getName();
        }
        net.neoforged.fml.CrashReportCallables.registerCrashCallable(label == null ? callable.getClass().getName() : label, () -> {
            try {
                return callable.call();
            } catch (Throwable t) {
                return "~~ERROR~~ " + t;
            }
        });
    }

    public String getModName() {
        return "fml,forge,legacyconnector";
    }

    public legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer getDataFixer() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer.INSTANCE;
    }

    /** The container of a mod given by its id or by its mod instance. */
    public ModContainer findContainerFor(Object mod) {
        var all = Loader.mcc$mods();
        if (mod instanceof String id) return all.get(id);
        for (ModContainer c : all.values()) {
            if (c.getMod() == mod) return c;
        }
        return null;
    }

    /** The client's connection to its server; null on a dedicated server and while not connected. */
    public legacyconnector.v1_12_2.net.minecraft.network.NetworkManager getClientToServerNetworkManager() {
        return FMLEnvironment.dist.isClient() ? ClientConnection.get() : null;
    }

    /** Only loaded on the client. */
    private static final class ClientConnection {
        static legacyconnector.v1_12_2.net.minecraft.network.NetworkManager get() {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.instance().getClientToServerNetworkManager();
        }
    }

    /**
     * Null on a client that runs no server, as in 1.12 (FMLClientHandler answered the integrated server, made when a world opens): while it loads, in its
     * menus and on another machine's server, which mods tell apart by this.
     */
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getMinecraftServerInstance() {
        if (FMLEnvironment.dist != null && FMLEnvironment.dist.isClient() && net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() == null) return null;
        return legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
    }

    /**
     * The side's handler, FML's client handler on a client as in 1.12 (FML gave out the object itself). Its {@code getServer()} is
     * {@link #getMinecraftServerInstance}.
     */
    public IFMLSidedHandler getSidedDelegate() {
        return FMLEnvironment.dist.isClient() ? ClientSide.handler() : SERVER_SIDE;
    }

    /** Apart, so a dedicated server never links the client handler. */
    private static final class ClientSide {
        static IFMLSidedHandler handler() {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.instance();
        }
    }

    private static final IFMLSidedHandler SERVER_SIDE = () -> INSTANCE.getMinecraftServerInstance();

    /** For a mod that waits on the client's thread: keeps the window from being taken for a hung program. */
    public void processWindowMessages() {
        IFMLSidedHandler side = getSidedDelegate();
        if (side != null) side.processWindowMessages();
    }

    /** The thread a message handler hands its work to: the server's for a player's connection, else the client's. */
    public legacyconnector.v1_12_2.net.minecraft.util.IThreadListener getWorldThread(legacyconnector.v1_12_2.net.minecraft.network.INetHandler net) {
        if (net instanceof legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer
                || net instanceof legacyconnector.v1_12_2.net.minecraft.network.login.INetHandlerLoginServer
                || net instanceof legacyconnector.v1_12_2.net.minecraft.network.status.INetHandlerStatusServer || !FMLEnvironment.dist.isClient()) {
            return getMinecraftServerInstance();
        }
        return ClientThread.get();
    }

    /** Only loaded on the client. */
    private static final class ClientThread {
        static legacyconnector.v1_12_2.net.minecraft.util.IThreadListener get() {
            return legacyconnector.v1_12_2.net.minecraft.util.IThreadListener.mcc$of(net.minecraft.client.Minecraft.getInstance());
        }
    }

    public void fireKeyInput() {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.InputEvent.KeyInputEvent());
    }

    public void fireMouseInput() {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.InputEvent.MouseInputEvent());
    }

    /** Posts that the other end of a connection named channels ({@code side}: the end this happens on). */
    public void fireNetRegistrationEvent(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager manager, java.util.Set<String> channels, String operation,
            legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
        bus().post(side == legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT ? ClientRegistration.event(manager, channels, operation, side)
                : new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLNetworkEvent.CustomPacketRegistrationEvent<>(manager, channels, operation, side,
                        legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer.class));
    }

    /** Only loaded on the client. */
    private static final class ClientRegistration {
        static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event event(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager manager,
                java.util.Set<String> channels, String operation, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
            return new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLNetworkEvent.CustomPacketRegistrationEvent<>(manager, channels, operation, side,
                    legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.class);
        }
    }

    public void firePlayerChangedDimensionEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int fromDim, int toDim) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent(player, fromDim, toDim));
    }

    public void firePlayerCraftingEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack crafted, legacyconnector.v1_12_2.net.minecraft.inventory.IInventory craftMatrix) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.ItemCraftedEvent(player, crafted, craftMatrix));
    }

    public void firePlayerSmeltedEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack smelted) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.ItemSmeltedEvent(player, smelted));
    }

    public void firePlayerLoggedIn(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent(player));
    }

    public void firePlayerLoggedOut(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent(player));
    }

    public void firePlayerRespawnEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, boolean endConquered) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent(player, endConquered));
    }

    /** The server {@link #expectServerStopped} was called for. */
    private volatile java.lang.ref.WeakReference<net.minecraft.server.MinecraftServer> mcc$stopping = new java.lang.ref.WeakReference<>(null);

    /** Up to 1.12.1: the running server is about to stop, {@link #handleExit} then waits for it to save. */
    public void expectServerStopped() {
        mcc$stopping = new java.lang.ref.WeakReference<>(ServerLifecycleHooks.getCurrentServer());
    }

    /** Waits for the server that was said to stop, ten seconds at most; false when there is none to wait for (or this is its own thread). */
    private boolean mcc$awaitServer() {
        var server = mcc$stopping.get();
        if (server == null || server != ServerLifecycleHooks.getCurrentServer() || server.isSameThread()) return false;
        FMLLog.info("Waiting for the server to terminate/save.");
        long end = System.nanoTime() + 10_000_000_000L;
        try {
            while (server == ServerLifecycleHooks.getCurrentServer()) {
                if (System.nanoTime() > end) {
                    FMLLog.warning("The server didn't stop within 10 seconds, exiting anyway.");
                    return true;
                }
                Thread.sleep(50L);
            }
            FMLLog.info("Server terminated.");
        } catch (InterruptedException e) {
            FMLLog.warning("Interrupted wait, exiting.");
        }
        return true;
    }

    /** Forge's exit with a code (the soft exit of {@link #exitJava}). */
    public void handleExit(int retVal) {
        if (mcc$awaitServer()) System.exit(retVal);
        exitJava(retVal, false);
    }

    private static final class OnClient {
        static void quit() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            mc.execute(mc::stop);
        }
    }

    /** A mod asking the game to quit: the modern server or client is told to stop instead of the JVM being halted under it. */
    public void exitJava(int exitCode, boolean hardExit) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("A 1.12.2 mod asked the game to exit with code {}", exitCode, new Throwable("exit request"));
        if (hardExit) Runtime.getRuntime().halt(exitCode);
        var server = ServerLifecycleHooks.getCurrentServer();
        if (FMLEnvironment.dist.isClient() && server != null) OnClient.quit(); // the world is saved, then the whole game ends
        else if (server != null) server.halt(false);
        else System.exit(exitCode);
    }

    // FML's fields: mods that change the title screen's lines compute them, then read or replace both lists by reflection
    private java.util.List<String> brandings;
    private java.util.List<String> brandingsNoMC;

    /** Makes the version lines once; later calls keep them. */
    public void computeBranding() {
        if (brandings != null) return;
        Loader loader = Loader.instance();
        int mods = loader.getModList().size(), active = loader.getActiveModList().size();
        java.util.List<String> lines = java.util.List.of(loader.getMCVersionString(), loader.getMCPVersionString(), "Powered by Forge 14.23.5.2860 (Legacy Connector)",
                String.format("%d mod%s loaded, %d mod%s active", mods, mods != 1 ? "s" : "", active, active != 1 ? "s" : ""));
        brandingsNoMC = lines.subList(1, lines.size());
        brandings = lines;
    }

    /** The version lines of the title screen and crash reports, with or without Minecraft's own. */
    public java.util.List<String> getBrandings(boolean includeMC) {
        if (brandings == null) computeBranding();
        return com.google.common.collect.ImmutableList.copyOf(includeMC ? brandings : brandingsNoMC);
    }

    public org.apache.logging.log4j.Logger getFMLLogger() {
        return FMLLog.log;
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

    public void raiseException(Throwable exception, String message, boolean stopGame) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").error("Something raised an exception. The message was '{}'. 'stopGame' is {}", message, stopGame,
                exception);
        if (stopGame) throw new RuntimeException(message, exception);
    }

    // ---- area F

    public void firePlayerItemPickupEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item, legacyconnector.v1_12_2.net.minecraft.item.ItemStack clone) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent.ItemPickupEvent(player, item, clone));
    }

    /** The form up to 1.11, without the stack as it was before the pickup. */
    public void firePlayerItemPickupEvent(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item) {
        firePlayerItemPickupEvent(player, item, item.getItem());
    }

    /** The client's language code (en_us on a server). */
    public String getCurrentLanguage() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return "en_us";
        return ClientLanguage.get();
    }

    /** Opens a legacy screen on the client (FML's own screens and mods' ones). */
    public void showGuiScreen(Object clientGuiScreen) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) ClientLanguage.show(clientGuiScreen);
    }

    /** The coremods' data for the level data of a world a mod saves itself; the game's own world asks them through {@code WorldNotes}. */
    public void handleWorldDataSave(legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler handler, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo worldInfo,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tagCompound) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldNotes1122.save(handler, worldInfo, tagCompound);
    }

    public boolean isDisplayCloseRequested() {
        return false;
    }

    public void onRenderTickStart(float timer) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.RenderTickEvent(
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START, timer));
    }

    public void onRenderTickEnd(float timer) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.RenderTickEvent(
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END, timer));
    }

    /** The client's search trees are rebuilt by the modern creative screen itself. */
    public void reloadSearchTrees() {
    }

    /** Only loaded on the client. */
    private static final class ClientLanguage {
        static String get() {
            return net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
        }

        static void show(Object screen) {
            // single player: a block's onBlockActivated also runs on the server thread, where FML's side is still CLIENT; screens belong to the render thread
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (!mc.isSameThread()) {
                mc.execute(() -> show(screen));
                return;
            }
            if (screen == null) {
                net.minecraft.client.Minecraft.getInstance().setScreen(null);
            } else if (screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen legacy) {
                org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.display(legacy);
            } else if (screen instanceof net.minecraft.client.gui.screens.Screen modern) {
                net.minecraft.client.Minecraft.getInstance().setScreen(modern);
            }
        }
    }

    /** A chat or log line for this side: a client drops the formatting codes and the characters its font does not have, a server keeps the text. */
    public String stripSpecialChars(String message) {
        IFMLSidedHandler side = getSidedDelegate();
        return side == null ? message : side.stripSpecialChars(message);
    }

    /** Runs the task here and logs what it threw, as Forge did (GeckoLib 3 sets its client side up through it). */
    public static void callFuture(java.util.concurrent.FutureTask<?> task) {
        try {
            task.run();
            task.get(); // throws what the task threw
        } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
            FMLLog.log.fatal("Exception caught executing FutureTask: {}", e.toString(), e);
        }
    }

    /**
     * A language file that starts with {@code #PARSE_ESCAPES} is read here as Java properties, into the map, and there is nothing left to read (null); any
     * other comes back to be read line by line.
     */
    public java.io.InputStream loadLanguage(java.util.Map<String, String> properties, java.io.InputStream input) throws java.io.IOException {
        byte[] data = input.readAllBytes();
        boolean escapes = false;
        for (String line : new String(data, java.nio.charset.StandardCharsets.UTF_8).lines().toList()) {
            if (!line.isEmpty() && line.charAt(0) == '#' && line.substring(1).trim().equals("PARSE_ESCAPES")) {
                escapes = true;
                break;
            }
        }
        if (!escapes) return new java.io.ByteArrayInputStream(data);
        java.util.Properties read = new java.util.Properties();
        read.load(new java.io.InputStreamReader(new java.io.ByteArrayInputStream(data), java.nio.charset.StandardCharsets.UTF_8));
        for (var e : read.entrySet()) properties.put((String) e.getKey(), (String) e.getValue());
        return null;
    }

    /** Tells the mods that a player's tick is over (a mod that runs such a tick itself calls it). */
    public void onPlayerPostTick(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        bus().post(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent(
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END, player));
    }
}
