package org.kylebeep.legacyconnector.v1_7_10.client;

import io.netty.buffer.ByteBuf;
import java.lang.reflect.Method;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.IGuiHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;
import org.slf4j.LoggerFactory;

/** Client-side GUI plumbing for 1.7.10 mods. */
public final class ClientGui {
    private ClientGui() {}

    /**
     * Plain screens (no container) a client GUI handler returned for a GUI the server opened with a container: FML showed whatever the
     * client handler returned and kept the server's window id on the player's open container, so the menu stays and the mod's own screen is
     * shown over it (a class-selection screen opened from a block); before, an empty container screen was drawn instead.
     */
    private static final java.util.Map<Object, GuiScreen> PLAIN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(GuiBridge.menuType(), ClientGui::screenFor);
    }

    private static net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<LegacyMenu> screenFor(LegacyMenu menu, Inventory inv, net.minecraft.network.chat.Component title) {
        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<LegacyMenu> screen = menu.clientGui() instanceof GuiScreen && !(menu.clientGui() instanceof GuiContainer)
                ? new LegacyHostedScreen(menu, inv, title) : new LegacyContainerScreen(menu, inv, title);
        GuiScreen plain = PLAIN.remove(menu);
        if (plain != null) {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.screen == screen) display(plain);
            });
        }
        return screen;
    }

    public static LegacyMenu createMenu(MenuType<LegacyMenu> type, IGuiHandler handler, int windowId, Inventory inv, int id, int x, int y, int z) {
        Object gui = null;
        if (handler != null) {
            EntityPlayer player = (EntityPlayer) EntityBridge.wrap(inv.player);
            try {
                gui = handler.getClientGuiElement(id, player, World.mcc$wrap(inv.player.level()), x, y, z);
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Gui").error("Legacy client GUI {} failed to construct", id, e);
            }
        }
        if (gui instanceof GuiContainer gc && gc.inventorySlots != null) return new LegacyMenu(type, windowId, inv, gc.inventorySlots, gc);
        if (gui instanceof GuiScreen gs && !(gui instanceof GuiContainer)) {
            // a GuiScreen that keeps its own container and draws and clicks its slots itself (Tinkers' Construct's NewContainerGui)
            var own = LegacyHostedScreen.containerOf(gs);
            if (own != null) return new LegacyMenu(type, windowId, inv, own, gs);
        }
        var menu = new LegacyMenu(type, windowId, inv, new Empty(), null);
        if (gui instanceof GuiScreen plain) PLAIN.put(menu, plain);
        else LoggerFactory.getLogger("LegacyConnector/Gui").warn("Legacy server opened GUI {} but the client element is {}", id, gui);
        return menu;
    }

    /** The local player as a plain Player (a client class kept out of server-loaded bridges), or null. */
    public static net.minecraft.world.entity.player.Player localPlayer() {
        return Minecraft.getInstance().player;
    }

    public static void display(GuiScreen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldGuis.takes(screen)) return;
        if (!mc.isSameThread()) {
            // legacy code on the integrated server's thread (an item callback of a 1.2.5 mod): screens belong to the client's
            mc.execute(() -> display(screen));
            return;
        }
        if (screen == null) {
            mc.setScreen(null);
            return;
        }
        net.minecraft.client.gui.screens.Screen modern = ModernViews1710.modernOf(screen);
        if (modern != null) {
            mc.setScreen(modern);
            return;
        }
        net.minecraft.client.gui.screens.Screen vanilla = vanillaEquivalent(mc, screen);
        if (vanilla == null && screen instanceof GuiContainer gc && gc.inventorySlots != null && mc.player != null) {
            // a container GUI the client opens by itself (OpenBlocks' guide book on a dummy container): the container screen
            // draws its background layer, components and labels; a plain screen only ran drawScreen, which for a
            // GuiContainer draws just the buttons. The container keeps its own window id, as in 1.7.10.
            var inv = mc.player.getInventory();
            var menu = new LegacyMenu(GuiBridge.menuType(), gc.inventorySlots.windowId, inv, gc.inventorySlots, gc);
            boolean open = assigned != null && mc.player.containerMenu == assigned && assigned.legacy() == gc.inventorySlots;
            menu.mcc$setDetached(!open);
            if (open) {
                // the mod made it the open container before it showed the screen
                assigned = menu;
                mc.player.containerMenu = menu;
            }
            var shown = new LegacyContainerScreen(menu, inv, net.minecraft.network.chat.Component.empty());
            ScreenGuard.REPLACED.replaces(shown, ScreenGuard.REPLACED.announced());
            mc.setScreen(shown);
            tickManual();
            return;
        }
        if (vanilla != null && vanilla == mc.screen) return; // the screen was opened while it was built (the connect screen)
        // a mod that swaps the title screen from its tick would put a broken screen back every time
        if (vanilla == null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && ScreenGuard.broken(screen)) return;
        // shown by a GuiOpenEvent handler for the screen that is opening
        var meant = ScreenGuard.REPLACED.announced();
        if (vanilla == null && meant != null && ScreenGuard.broken(screen)) {
            ScreenGuard.REPLACED.refuse();
            return;
        }
        net.minecraft.client.gui.screens.Screen shown = vanilla != null ? ModernViews1710.made(vanilla, screen) : new LegacyScreen(screen);
        if (vanilla == null) ScreenGuard.REPLACED.replaces(shown, meant);
        mc.setScreen(shown);
    }

    /**
     * 1.7.10's own screens (world list, options, ...) are not implemented as legacy GUIs: a mod that opens one (Custom Main Menu's buttons) gets
     * the modern screen that does the same job, going back to the parent it was built with (see {@link #parentOf}).
     */
    private static net.minecraft.client.gui.screens.Screen vanillaEquivalent(Minecraft mc, GuiScreen screen) {
        Class<?> cls = screen.getClass();
        if (!cls.getName().contains("net.minecraft.client.gui.") && !cls.getName().contains("cpw.mods.fml.client.")
                && !cls.getName().contains("net.minecraft.client.multiplayer.")) return null;
        net.minecraft.client.gui.screens.Screen parent = parentOf(mc, screen);
        return switch (cls.getSimpleName()) {
            case "GuiMainMenu" -> new net.minecraft.client.gui.screens.TitleScreen();
            case "GuiSelectWorld" -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(parent);
            case "GuiCreateWorld" -> {
                net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, parent);
                yield mc.screen;
            }
            case "GuiMultiplayer" -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(parent);
            case "GuiScreenResourcePacks" -> new net.minecraft.client.gui.screens.packs.PackSelectionScreen(mc.getResourcePackRepository(), packs -> {
                mc.options.updateResourcePacks(packs);
                mc.setScreen(parent);
            }, mc.getResourcePackDirectory(), net.minecraft.network.chat.Component.translatable("resourcePack.title"));
            case "GuiOptions", "GuiSnooper" -> new net.minecraft.client.gui.screens.options.OptionsScreen(parent, mc.options);
            case "GuiLanguage" -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(parent, mc.options, mc.getLanguageManager());
            case "GuiScreenOptionsSounds" -> new net.minecraft.client.gui.screens.options.SoundOptionsScreen(parent, mc.options);
            case "GuiVideoSettings" -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc, mc.options);
            case "GuiControls" -> new net.minecraft.client.gui.screens.options.controls.ControlsScreen(parent, mc.options);
            case "GuiIngameMenu" -> new net.minecraft.client.gui.screens.PauseScreen(true);
            case "GuiModList" -> new net.neoforged.neoforge.client.gui.ModListScreen(parent);
            case "ScreenChatOptions" -> new net.minecraft.client.gui.screens.options.ChatOptionsScreen(parent, mc.options);
            case "GuiInventory" -> mc.player == null ? null : new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
            case "GuiStats" -> mc.player == null ? null : new net.minecraft.client.gui.screens.achievement.StatsScreen(parent, mc.player.getStats());
            case "GuiChat" -> screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiChat chat
                    ? new net.minecraft.client.gui.screens.ChatScreen(chat.mcc$defaultText()) : null;
            case "GuiScreenAddServer" -> screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreenAddServer add
                    ? add.mcc$modern(parent) : null;
            // 1.6.4's list of Realms, before 1.7 moved it behind RealmsBridge
            case "GuiScreenOnlineServers" -> new com.mojang.realmsclient.RealmsMainScreen(parent);
            case "GuiGameOver" -> new net.minecraft.client.gui.screens.DeathScreen(null, mc.level != null && mc.level.getLevelData().isHardcore());
            case "GuiShareToLan" -> new net.minecraft.client.gui.screens.ShareToLanScreen(parent);
            case "GuiSleepMP" -> mc.player == null || !mc.player.isSleeping() ? null : new net.minecraft.client.gui.screens.InBedChatScreen();
            case "GuiDownloadTerrain" -> new net.minecraft.client.gui.screens.ReceivingLevelScreen(
                    () -> mc.player == null || mc.level == null || mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x, mc.player.chunkPosition().z),
                    net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason.OTHER);
            case "GuiScreenBook" -> screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreenBook book ? book.mcc$modern() : null;
            case "GuiConnecting" -> screen instanceof legacyconnector.v1_7_10.net.minecraft.client.multiplayer.GuiConnecting connecting
                    ? connecting.mcc$connect(parent) : null;
            case "GuiStreamOptions" -> new LegacyScreen(new legacyconnector.v1_7_10.net.minecraft.client.gui.stream.GuiStreamUnavailable(screen));
            default -> null;
        };
    }

    /**
     * The modern screen "back" returns to. A screen built with a parent goes back to that one, as in 1.7.10 (null closes it): taking the
     * open screen instead made a mod's chooser in front of the sound options and the options screen each other's way back. Screens the
     * game builds without a parent return to the open screen.
     */
    private static net.minecraft.client.gui.screens.Screen parentOf(Minecraft mc, GuiScreen screen) {
        if (!(screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.MccParented parented)) return mc.screen;
        GuiScreen given = parented.mcc$parent();
        if (given == null) return null;
        net.minecraft.client.gui.screens.Screen modern = ModernViews1710.modernOf(given);
        if (modern != null) return modern;
        if (mc.screen instanceof LegacyScreen open && open.legacy() == given) return mc.screen;
        // a container needs its menu to be shown again, which is gone once another screen opened
        if (given instanceof GuiContainer) return mc.screen;
        net.minecraft.client.gui.screens.Screen vanilla = vanillaEquivalent(mc, given);
        return vanilla != null ? vanilla : new LegacyScreen(given);
    }

    /** The modern screen for one a mod's GuiOpenEvent handler put in the place of {@code meant}, which is about to open. */
    static net.minecraft.client.gui.screens.Screen inPlaceOf(net.minecraft.client.gui.screens.Screen meant, GuiScreen screen) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.gui.screens.Screen modern = ModernViews1710.modernOf(screen);
        if (modern == null) modern = vanillaEquivalent(mc, screen);
        if (modern != null) return modern;
        if (!(screen instanceof GuiContainer gc) || gc.inventorySlots == null || mc.player == null) return new LegacyScreen(screen);
        // 1.7.10: GuiContainer.initGui makes its container the player's open one, and that gets the window id of the screen it stands in for
        int id = meant instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s
                && !(meant instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) ? s.getMenu().containerId : gc.inventorySlots.windowId;
        var inv = mc.player.getInventory();
        LegacyMenu menu = new LegacyMenu(GuiBridge.menuType(), id, inv, gc.inventorySlots, gc);
        assigned = null;
        if (!org.kylebeep.legacyconnector.v1_7_10.gui.ModernMenuView1710.shows(gc.inventorySlots, mc.player.containerMenu)) mc.player.containerMenu = menu;
        return new LegacyContainerScreen(menu, inv, net.minecraft.network.chat.Component.empty());
    }

    /** The container of a container screen the client opened by itself and no server menu has claimed, or null. */
    public static Container detachedContainer(net.minecraft.world.entity.player.Player player) {
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player || !(mc.screen instanceof LegacyContainerScreen cs)) return null;
        return cs.getMenu().mcc$detached() ? cs.getMenu().legacy() : null;
    }

    /**
     * The server opened a container by hand (a mod's own packet made this client build the screen, see
     * {@code GuiBridge.openManual}) under this window id: the screen's menu becomes the player's open menu with that id, so the
     * server's slot data, progress bars, clicks and closing find it.
     */
    public static void manualOpen(int windowId) {
        MANUAL.opened(windowId, MANUAL_HOST);
    }

    /**
     * A manually opened container waiting for the client's half: the server announces it when the mod assigns it, which can be before the mod sends the
     * packet that makes the client build its screen or container.
     */
    private static final org.kylebeep.legacyconnector.core.client.ManualOpenWait MANUAL = new org.kylebeep.legacyconnector.core.client.ManualOpenWait();

    private static final org.kylebeep.legacyconnector.core.client.ManualOpenWait.Host MANUAL_HOST = new org.kylebeep.legacyconnector.core.client.ManualOpenWait.Host() {
        @Override
        public boolean adopt(int windowId) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return false;
            if (mc.screen instanceof LegacyContainerScreen cs && cs.getMenu().mcc$detached() && cs.getMenu().mcc$setWindowId(windowId)) {
                cs.getMenu().mcc$setDetached(false);
                mc.player.containerMenu = cs.getMenu();
                replayBars(cs.getMenu(), windowId);
                return true;
            }
            if (assigned == null || mc.player.containerMenu != assigned || !assigned.mcc$setWindowId(windowId)) return false;
            replayBars(assigned, windowId);
            return true;
        }

        @Override
        public void resync(int windowId) {
            ByteBuf buf = org.kylebeep.legacyconnector.core.network.LegacyBuffers.buffer().writeInt(windowId);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new org.kylebeep.legacyconnector.core.network.LegacyPayload("1.7.10-gui", "resync", 0, data));
        }

        @Override
        public void close(int windowId) {
            // nothing took the menu (the mod's packet failed): tell the server so that its menu does not swallow the inventory clicks
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() != null) mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClosePacket(windowId));
        }
    };

    /** Each client tick, and when a container screen or an assigned container appears. */
    public static void tickManual() {
        var player = Minecraft.getInstance().player;
        if (assigned != null && (player == null || player.containerMenu != assigned)) assigned = null; // closed, or another menu opened
        MANUAL.tick(MANUAL_HOST);
    }

    /**
     * The container a mod made the client player's open one by hand ({@code player.openContainer = container}, a plain field in 1.7.10): a screen of the
     * mod's own that is no GuiContainer has nothing else that names it. Null when none is.
     */
    private static LegacyMenu assigned;

    /**
     * {@code player.openContainer = container} on the client ({@code container} null: back to the player's own). It becomes the player's open menu, so
     * the mod reads it back with its window id, which its messages to the server carry; the server's id for it (see {@link #manualOpen}) is taken when
     * it comes or when it came first.
     */
    public static void assignContainer(net.minecraft.world.entity.player.Player player, Container container) {
        Minecraft mc = Minecraft.getInstance();
        if (player == null || player != mc.player || GuiBridge.menuType() == null) return;
        if (container == null) {
            if (assigned != null && player.containerMenu == assigned) player.containerMenu = player.inventoryMenu;
            assigned = null;
            return;
        }
        if (player.containerMenu instanceof LegacyMenu open && open.legacy() == container) return;
        if (mc.screen instanceof LegacyContainerScreen cs && cs.getMenu().legacy() == container) return; // its menu takes the server's id
        // id 0 is the inventory's: a container only the client knows must not take the inventory's slot updates
        int id = container.windowId;
        LegacyMenu menu = new LegacyMenu(GuiBridge.menuType(), id == 0 ? CLIENT_ONLY : id, player.getInventory(), container, null);
        container.windowId = id;
        assigned = menu;
        player.containerMenu = menu;
        tickManual();
    }

    private static final int CLIENT_ONLY = -3;

    /**
     * Another container screen opens ({@code next}): the player's inventory clicks go to its own menu again, and the server closes the mod's container that
     * was open (by hand and its screen closed without {@code closeScreen}, or its screen gives way to the inventory: {@code LeftWindow}).
     */
    static void leaveAssigned(net.minecraft.client.gui.screens.Screen next) {
        if (!org.kylebeep.legacyconnector.core.client.LeftWindow.showsInventory(next)) return;
        assigned = null;
        if (Minecraft.getInstance().player.containerMenu instanceof LegacyMenu left) org.kylebeep.legacyconnector.core.client.LeftWindow.leave(left);
    }

    /** The game's screen now. */
    static Object open() {
        return Minecraft.getInstance().screen;
    }

    /** A click on the player's open window, sent to the server as the game's own screens send them. */
    public static void clickOpenMenu(int windowId, int slotId, int button, net.minecraft.world.inventory.ClickType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null && mc.player != null) mc.gameMode.handleInventoryMouseClick(windowId, slotId, button, type, mc.player);
    }

    /** The title of the window that shows {@code menu}, or null. */
    public static String titleOf(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s && s.getMenu() == menu
                ? s.getTitle().getString() : null;
    }

    /** The server's statistics are in: 1.7.10 told the open screen, whichever waits for them. */
    public static void statisticsCame(Object screen) {
        if (screen instanceof LegacyScreen open) tell(open.legacy());
    }

    static void tell(GuiScreen screen) {
        if (screen instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.IProgressMeter waiting) waiting.doneLoading();
    }

    public static GuiScreen currentLegacyScreen() {
        var s = Minecraft.getInstance().screen;
        if (s instanceof LegacyScreen ls) return ls.legacy();
        if (s instanceof LegacyContainerScreen cs) return cs.legacy();
        // Any other open screen (chat, pause, a modern mod's): legacy code only asks whether one is open, e.g. to stop
        // reacting to hotkeys while the player types.
        return s == null ? null : ModernViews1710.of(s);
    }

    private static final GuiScreen FOREIGN_SCREEN = new GuiScreen();

    /** A mod assigned the field of the open screen. */
    public static void assigned(GuiScreen screen) {
        var open = Minecraft.getInstance().screen;
        if (screen == null ? org.kylebeep.legacyconnector.core.client.AssignedScreen.closes(open)
                : org.kylebeep.legacyconnector.core.client.AssignedScreen.shows(open, ModernViews1710.modernOf(screen))) display(screen);
    }

    /** The last GUI the client opened by itself (handler, id, x, y, z) and when: see {@link #openFromServer}. */
    private static Object[] lastClientOnly;
    private static long lastClientOnlyAt;

    public static void showClientOnly(IGuiHandler handler, EntityPlayer player, int id, World world, int x, int y, int z) {
        Object gui = handler.getClientGuiElement(id, player, world, x, y, z);
        if (gui instanceof GuiScreen screen && !(gui instanceof GuiContainer)) {
            lastClientOnly = new Object[] {handler, id, x, y, z};
            lastClientOnlyAt = System.currentTimeMillis();
            display(screen);
        }
    }

    public static void openFromServer(IGuiHandler handler, int id, int x, int y, int z) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        // FML's server did nothing for a GUI without a server element; the client had opened it from its own right click already.
        // Opening it again made a second screen (Witchery's books: the first one closed and sent its page state, the second
        // replaced it) and, for a handler that reads state the first one changed, a different book.
        // y may differ by up to 2: a mod that passes the player's own (int) posY (a 1.4.7 recipe item) reads feet + eye height
        // (1.62) on the client and the feet on the server, as in 1.7.10, so the two sides name different blocks for the same GUI.
        Object[] last = lastClientOnly;
        if (last != null && System.currentTimeMillis() - lastClientOnlyAt < 2000 && last[0] == handler && last[1].equals(id) && last[2].equals(x)
                && Math.abs((Integer) last[3] - y) <= 2 && last[4].equals(z) && Minecraft.getInstance().screen != null) {
            lastClientOnly = null;
            return;
        }
        Object gui = handler.getClientGuiElement(id, (EntityPlayer) EntityBridge.wrap(p), World.mcc$wrap(p.level()), x, y, z);
        if (gui instanceof GuiScreen screen) display(screen);
    }

    /**
     * Progress bar values that arrived before their container was the player's open menu (IC2 sends its first values when it adds the
     * player as a listener, and sends a value again only when it changes: a dropped first value left a full BatBox showing 0).
     */
    private static final java.util.Set<Class<?>> FAILED_BARS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A legacy container's updateProgressBar that throws (a Thaumcraft furnace container whose client tile was not found) loses that
     * value only: thrown out of the payload handler it made NeoForge drop the connection ("Network Protocol Error"). Logged once per class.
     */
    private static void applyBar(LegacyMenu menu, int id, int value) {
        try {
            menu.legacy().updateProgressBar(id, value);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED_BARS.add(menu.legacy().getClass()))
                LoggerFactory.getLogger("LegacyConnector/Gui").warn("Progress bar {} of {} failed; value dropped", id, menu.legacy().getClass().getName(), e);
        }
    }

    private static final java.util.ArrayDeque<int[]> PENDING_BARS = new java.util.ArrayDeque<>();

    public static void progressBar(int windowId, int id, int value) {
        var p = Minecraft.getInstance().player;
        if (p != null && p.containerMenu instanceof LegacyMenu menu && menu.containerId == windowId) {
            applyBar(menu, id, value);
            return;
        }
        synchronized (PENDING_BARS) {
            if (PENDING_BARS.size() >= 256) PENDING_BARS.removeFirst();
            PENDING_BARS.addLast(new int[] {windowId, id, value});
        }
    }

    /** The menu with {@code windowId} is now the open one: values that came before it, in their order. */
    private static void replayBars(LegacyMenu menu, int windowId) {
        int[][] all;
        synchronized (PENDING_BARS) {
            all = PENDING_BARS.toArray(new int[0][]);
            PENDING_BARS.clear();
        }
        for (int[] bar : all) if (bar[0] == windowId) applyBar(menu, bar[1], bar[2]);
    }

    /** True if a class below the shim overrides the named method. */
    public static boolean overrides(Object obj, String name, Class<?>... params) {
        for (Class<?> c = obj.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                return m != null;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return false;
    }

    /**
     * True if a container screen reads the keys itself: a mod's own, or one of the game's own that does (1.7.10's GuiRepair with its name field, which a mod
     * opens as it is for its own anvil). Every other one leaves the keys to the modern screen.
     */
    static boolean readsKeys(Class<?> screen) {
        for (Class<?> c = screen; c != null && c != legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "keyTyped", char.class, int.class)
                    || org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "handleKeyboardInput")) return true;
        }
        return false;
    }

    private static final class Empty extends Container {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    }
}
