package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.slf4j.LoggerFactory;

/** Client-side GUI plumbing for 1.12.2 mods: legacy screens in modern ones, container GUIs on legacy menus. */
public final class ClientGui1122 {
    private ClientGui1122() {}

    /**
     * Plain screens (no container) a client GUI handler returned for a GUI the server opened with a container: FML showed whatever the
     * client handler returned and kept the server's window id on the player's open container, so the menu stays and the mod's own screen is
     * shown over it (a class-selection screen opened from a block); before, an empty container screen was drawn instead.
     */
    private static final java.util.Map<Object, GuiScreen> PLAIN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static void onRegisterScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        if (GuiBridge1122.menuType() != null) event.register(GuiBridge1122.menuType(), ClientGui1122::screenFor);
    }

    private static LegacyContainerScreen1122 screenFor(LegacyMenu1122 menu, Inventory inv, net.minecraft.network.chat.Component title) {
        if (menu.clientGui() instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiEnchantment table) table.mcc$title(title.getString());
        var screen = new LegacyContainerScreen1122(menu, inv, title);
        GuiScreen plain = PLAIN.remove(menu);
        if (plain == null) ScreenEvents1122.openedByServer(screen);
        if (plain != null) {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.screen == screen) display(plain);
            });
        }
        return screen;
    }

    public static boolean isLocalPlayer(net.minecraft.world.entity.Entity entity) {
        return entity != null && entity == Minecraft.getInstance().player;
    }

    private static EntityPlayer player(net.minecraft.world.entity.player.Player p) {
        return EntityBridge1122.wrap(p) instanceof EntityPlayer ep ? ep : null;
    }

    /** The game's enchanting table opened with 1.12.2's container (see {@code EnchantingTable1122}). */
    public static LegacyMenu1122 enchantingTable(MenuType<LegacyMenu1122> type, int windowId, Inventory inv) {
        try {
            var gui = new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiEnchantment(EntityPlayer.mcc$get$inventory(player(inv.player)),
                    WorldBridge1122.wrap(inv.player.level()), null);
            return new LegacyMenu1122(type, windowId, inv, gui.inventorySlots, gui);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").error("The 1.12.2 enchanting table screen failed to construct", e);
            return new LegacyMenu1122(type, windowId, inv, new Empty(), null);
        }
    }

    /** The inventory of a mod's own horse (see {@code HorseWindow1122}), over an empty chest of the server's size. */
    public static LegacyMenu1122 horse(MenuType<LegacyMenu1122> type, int windowId, Inventory inv, int entity, int slots, String title) {
        try {
            var modern = inv.player.level().getEntity(entity);
            if (modern != null && EntityBridge1122.wrap(modern) instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse) {
                var gui = new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiScreenHorseInventory(EntityPlayer.mcc$get$inventory(player(inv.player)),
                        new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest(title, slots), horse);
                return new LegacyMenu1122(type, windowId, inv, gui.inventorySlots, gui);
            }
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").error("The 1.12.2 horse screen failed to construct", e);
        }
        return new LegacyMenu1122(type, windowId, inv, new Empty(), null);
    }

    /** The window of an inventory with a container of the mod's own (see {@code OwnWindow1122}): the screen its GUI id names, over an empty inventory of its size. */
    public static LegacyMenu1122 own(MenuType<LegacyMenu1122> type, int windowId, Inventory inv, int slots, String gui, net.minecraft.network.chat.Component title) {
        try {
            GuiContainer screen = screen(gui, EntityPlayer.mcc$get$inventory(player(inv.player)), new Local(title, slots));
            return new LegacyMenu1122(type, windowId, inv, screen.inventorySlots, screen);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").error("The 1.12.2 screen {} failed to construct", gui, e);
            return new LegacyMenu1122(type, windowId, inv, new Empty(), null);
        }
    }

    /** {@code EntityPlayerSP.displayGUIChest}. */
    private static GuiContainer screen(String gui, legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer player,
            legacyconnector.v1_12_2.net.minecraft.inventory.IInventory over) {
        return switch (gui) {
            case "minecraft:hopper" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiHopper(player, over);
            case "minecraft:furnace" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiFurnace(player, over);
            case "minecraft:brewing_stand" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiBrewingStand(player, over);
            case "minecraft:beacon" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiBeacon(player, over);
            case "minecraft:dispenser", "minecraft:dropper" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiDispenser(player, over);
            case "minecraft:shulker_box" -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiShulkerBox(player, over);
            default -> new legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiChest(player, over);
        };
    }

    /** The client's side of such an inventory (1.12's {@code ContainerLocalMenu}): it keeps the values the server sends for the progress bars. */
    static final class Local extends legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic {
        private final java.util.Map<Integer, Integer> values = new java.util.HashMap<>();

        Local(net.minecraft.network.chat.Component title, int slots) {
            super(title.getString(), true, slots);
        }

        @Override
        public int getField(int id) {
            return values.getOrDefault(id, 0);
        }

        @Override
        public void setField(int id, int value) {
            values.put(id, value);
        }

        @Override
        public int getFieldCount() {
            return values.size();
        }
    }

    public static LegacyMenu1122 createMenu(MenuType<LegacyMenu1122> type, IGuiHandler handler, int windowId, Inventory inv, int id, int x, int y, int z) {
        Object gui = null;
        if (handler != null) {
            try {
                gui = handler.getClientGuiElement(id, player(inv.player), WorldBridge1122.wrap(inv.player.level()), x, y, z);
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Gui").error("Legacy client GUI {} failed to construct", id, e);
            }
        }
        if (gui instanceof GuiContainer gc && gc.inventorySlots != null) return new LegacyMenu1122(type, windowId, inv, gc.inventorySlots, gc);
        var menu = new LegacyMenu1122(type, windowId, inv, new Empty(), null);
        if (gui instanceof GuiScreen plain) PLAIN.put(menu, plain);
        else LoggerFactory.getLogger("LegacyConnector/Gui").warn("Legacy server opened GUI {} but the client element is {}", id, gui);
        return menu;
    }

    /** Shows a legacy screen (or closes the open one for null); 1.12's own screens become their modern equivalents. */
    public static void display(GuiScreen screen) {
        Minecraft mc = Minecraft.getInstance();
        // an item's right click runs on the integrated server too, and a mod that opens its screen there without asking the world for its side
        // (Joy of Painting's canvas) set it up on the server thread while the client drew it
        if (!mc.isSameThread()) {
            mc.execute(() -> display(screen));
            return;
        }
        if (screen == null) {
            mc.setScreen(null);
            return;
        }
        if (screen instanceof ScreenEvents1122.Modern view && view.mcc$modern() != null) {
            mc.setScreen(view.mcc$modern()); // back to a modern screen (its opening is announced by the modern event)
            return;
        }
        GuiScreen[] replace = new GuiScreen[1];
        var replaced = org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.REPLACED;
        // shown by a GuiOpenEvent handler for the screen that is opening
        var enclosing = replaced.announced();
        if (enclosing != null && org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.broken(screen)) {
            replaced.refuse();
            return;
        }
        var before = mc.screen;
        java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> meant = () -> host(screen);
        var announcement = replaced.begin(meant);
        boolean cancelled;
        try {
            cancelled = ScreenEvents1122.openLegacy(screen, replace);
        } finally {
            replaced.end(announcement);
        }
        if (cancelled) {
            if (!(announcement.refused() && mc.screen == before)) return;
            replace[0] = screen;
        }
        if (replace[0] != screen && org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.broken(replace[0])) replace[0] = screen;
        // a mod that swaps the title screen from its tick would put a broken screen back every time
        if (mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.broken(replace[0])) return;
        var shown = host(replace[0]);
        if (enclosing != null) replaced.replaces(shown, enclosing);
        else if (replace[0] != screen) replaced.replaces(shown, meant);
        mc.setScreen(shown);
        tickManual();
    }

    /**
     * The modern screen showing a legacy one: the game's own equivalent for 1.12's screens, a container screen for a container GUI the
     * client shows itself (its clicks go to the player's open menu, see {@link ClientMenu1122}), else a host of the legacy screen.
     */
    public static net.minecraft.client.gui.screens.Screen host(GuiScreen screen) {
        if (screen == null) return null;
        if (screen instanceof ScreenEvents1122.Modern view && view.mcc$modern() != null) return view.mcc$modern();
        Minecraft mc = Minecraft.getInstance();
        // a mod's replacement of the world list builds on 1.12's own list and buttons, which only the modern screen has (World Book, #393)
        if (screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWorldSelection) {
            return ScreenEvents1122.twin(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(parentOf(mc, screen)), screen);
        }
        net.minecraft.client.gui.screens.Screen standIn = adoptedStandIn(mc, screen);
        if (standIn != null) return standIn;
        net.minecraft.client.gui.screens.Screen vanilla = vanillaEquivalent(mc, screen);
        if (vanilla != null) return ScreenEvents1122.twin(vanilla, screen);
        if (screen instanceof GuiContainer gc && gc.inventorySlots != null) {
            net.minecraft.client.gui.screens.Screen container = ClientMenu1122.screen(gc);
            if (container != null) return container;
        }
        return new LegacyScreen1122(screen);
    }

    /**
     * A mod's subclass of a 1.12 screen whose drawing the shim leaves to the modern screen (the creative inventory only stands in for the
     * modern one): mods replace the screen with such a subclass to add a button or two (DropOff's dump button), and hosted as a legacy
     * screen it drew the items over nothing, no background, tabs or slots. Unless the subclass draws its own background, the modern screen
     * is shown and the subclass's own buttons are added to it ({@link ScreenEvents1122#adopt}).
     */
    private static net.minecraft.client.gui.screens.Screen adoptedStandIn(Minecraft mc, GuiScreen screen) {
        Class<?> c = screen.getClass();
        if (mc.player == null || !(screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainerCreative)
                || c.getName().startsWith("legacyconnector.") || c.getName().startsWith("org.kylebeep.")) {
            return null;
        }
        for (Class<?> k = c; k != null && !k.getName().startsWith("legacyconnector."); k = k.getSuperclass()) {
            try {
                k.getDeclaredMethod("drawGuiContainerBackgroundLayer", float.class, int.class, int.class);
                return null; // draws its own background: hosted as it is
            } catch (NoSuchMethodException e) {
                // keeps the stand-in's (empty) background
            }
        }
        var modern = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player,
                mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get());
        ScreenEvents1122.adopt(modern, screen);
        return modern;
    }

    /**
     * The modern screen "back" returns to. A screen built with a parent goes back to that one, as in 1.12 (null closes it): taking the
     * open screen instead made a mod's chooser in front of the sound options and the options screen each other's way back. Screens the
     * game builds without a parent return to the open screen.
     */
    private static net.minecraft.client.gui.screens.Screen parentOf(Minecraft mc, GuiScreen screen) {
        if (!(screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.MccParented parented)) return mc.screen;
        GuiScreen given = parented.mcc$parent();
        if (given == null) return null;
        if (mc.screen != null && ScreenEvents1122.legacyOf(mc.screen) == given) return mc.screen;
        // a container needs its menu to be shown again, which is gone once another screen opened
        if (given instanceof GuiContainer) return mc.screen;
        return host(given);
    }

    /**
     * 1.12's own screens are not implemented as legacy GUIs: a mod that opens one (a main menu button, the options) gets the modern screen
     * doing the same job, going back to the parent it was built with (see {@link #parentOf}).
     */
    private static net.minecraft.client.gui.screens.Screen vanillaEquivalent(Minecraft mc, GuiScreen screen) {
        String name = screen.getClass().getName();
        if (!name.startsWith("legacyconnector.") && !name.contains("net.minecraft.client.gui.")) return null;
        net.minecraft.client.gui.screens.Screen parent = parentOf(mc, screen);
        return switch (screen.getClass().getSimpleName()) {
            case "GuiMainMenu" -> new net.minecraft.client.gui.screens.TitleScreen();
            case "GuiWorldSelection" -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(parent);
            case "GuiMultiplayer" -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(parent);
            case "GuiShareToLan" -> new net.minecraft.client.gui.screens.ShareToLanScreen(parent);
            case "GuiScreenAddServer" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenAddServer add ? add.mcc$modern(parent) : null;
            case "GuiScreenResourcePacks" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenResourcePacks packs ? packs.mcc$modern(parent) : null;
            case "GuiOptions" -> new net.minecraft.client.gui.screens.options.OptionsScreen(parent, mc.options);
            case "GuiLanguage" -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(parent, mc.options, mc.getLanguageManager());
            case "GuiScreenOptionsSounds" -> new net.minecraft.client.gui.screens.options.SoundOptionsScreen(parent, mc.options);
            case "GuiVideoSettings" -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc, mc.options);
            case "GuiControls" -> new net.minecraft.client.gui.screens.options.controls.ControlsScreen(parent, mc.options);
            case "GuiCustomizeSkin" -> new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(parent, mc.options);
            case "ScreenChatOptions" -> new net.minecraft.client.gui.screens.options.ChatOptionsScreen(parent, mc.options);
            // the snooper (usage data) became telemetry
            case "GuiSnooper" -> new net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen(parent, mc.options);
            case "GuiSleepMP" -> mc.player == null || !mc.player.isSleeping() ? null : new net.minecraft.client.gui.screens.InBedChatScreen();
            case "GuiDownloadTerrain" -> new net.minecraft.client.gui.screens.ReceivingLevelScreen(
                    () -> mc.player == null || mc.level == null || mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x, mc.player.chunkPosition().z),
                    net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason.OTHER);
            case "GuiIngameMenu" -> new net.minecraft.client.gui.screens.PauseScreen(true);
            case "GuiStats" -> mc.player == null ? null : new net.minecraft.client.gui.screens.achievement.StatsScreen(parent, mc.player.getStats());
            case "GuiModList" -> new net.neoforged.neoforge.client.gui.ModListScreen(parent);
            case "GuiInventory" -> mc.player == null ? null : new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
            case "GuiContainerCreative" -> mc.player == null ? null : new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player,
                    mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get());
            case "GuiCreateWorld" -> {
                net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, parent);
                yield mc.screen;
            }
            case "GuiGameOver" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiGameOver over
                    ? new net.minecraft.client.gui.screens.DeathScreen(over.mcc$cause() == null ? null : over.mcc$cause().mcc$modern(),
                            mc.level != null && mc.level.getLevelData().isHardcore())
                    : null;
            case "GuiEditSign" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiEditSign edit && edit.mcc$sign() != null
                    && edit.mcc$sign().mcc$modern() != null
                    ? new net.minecraft.client.gui.screens.inventory.SignEditScreen(edit.mcc$sign().mcc$modern(), true, mc.isTextFilteringEnabled())
                    : null;
            case "GuiScreenAdvancements", "GuiAchievements" -> mc.player == null ? null
                    : new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(mc.player.connection.getAdvancements());
            case "GuiWinGame" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWinGame win ? win.mcc$modern() : null;
            // with a mod's mixin in it the book is drawn and used by 1.12.2's own screen, which the mixin changes
            case "GuiScreenBook" -> screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenBook book
                    && !org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122.isMixed(book.getClass()) ? book.mcc$modern() : null;
            case "GuiChat" -> new net.minecraft.client.gui.screens.ChatScreen(
                    screen instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiChat chat ? chat.mcc$defaultText() : "");
            default -> null;
        };
    }

    /** A mod assigned the field of the open screen. */
    public static void assigned(GuiScreen screen) {
        var open = Minecraft.getInstance().screen;
        var viewed = screen instanceof ScreenEvents1122.Modern view ? view.mcc$modern() : null;
        if (screen == null ? org.kylebeep.legacyconnector.core.client.AssignedScreen.closes(open)
                : org.kylebeep.legacyconnector.core.client.AssignedScreen.shows(open, viewed)) display(screen);
    }

    /** The legacy screen showing, or a placeholder for any other open screen (legacy code mostly asks whether one is open). */
    public static GuiScreen currentLegacyScreen() {
        if (ScreenEvents1122.openingFrom != null) return ScreenEvents1122.openingFrom;
        var s = Minecraft.getInstance().screen;
        if (s instanceof LegacyScreen1122 ls) return ls.legacy();
        if (s instanceof LegacyContainerScreen1122 cs && cs.legacy() != null) return cs.legacy();
        return ScreenEvents1122.legacyOf(s);
    }

    /**
     * FML's client-side openGui: the client GUI is shown at once, container GUIs too (their clicks go to the player's open menu, as in
     * 1.12; a server-opened container replaces the screen when the server's opening arrives).
     */
    public static void showClientOnly(IGuiHandler handler, EntityPlayer player, int id, World world, int x, int y, int z) {
        Object gui = handler.getClientGuiElement(id, player, world, x, y, z);
        if (gui instanceof GuiScreen screen) display(screen);
    }

    /**
     * The server opened a container by hand (a mod's own packet made this client build the screen, see {@code GuiBridge1122.openManual})
     * under this window id: the screen's menu becomes the player's open menu with that id, so the server's slot data, progress bars,
     * clicks and closing find it.
     */
    public static void manualOpen(int windowId) {
        MANUAL.opened(windowId, MANUAL_HOST);
    }

    /** A manually opened container waiting for the screen the mod's own packet builds (IC2 builds it a client tick later). */
    private static final org.kylebeep.legacyconnector.core.client.ManualOpenWait MANUAL = new org.kylebeep.legacyconnector.core.client.ManualOpenWait();

    private static final org.kylebeep.legacyconnector.core.client.ManualOpenWait.Host MANUAL_HOST = new org.kylebeep.legacyconnector.core.client.ManualOpenWait.Host() {
        @Override
        public boolean adopt(int windowId) {
            Minecraft mc = Minecraft.getInstance();
            return mc.player != null && mc.screen instanceof LegacyContainerScreen1122 cs && cs.getMenu() instanceof ClientMenu1122 menu && menu.mcc$adopt(windowId)
                    || mc.player != null && assigned != null && mc.player.containerMenu == assigned && assigned.mcc$setWindowId(windowId);
        }

        @Override
        public void resync(int windowId) {
            var buf = org.kylebeep.legacyconnector.core.network.LegacyBuffers.buffer().writeInt(windowId);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new org.kylebeep.legacyconnector.core.network.LegacyPayload("1.12.2-gui", "resync", 0, data));
        }

        @Override
        public void close(int windowId) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() != null) mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClosePacket(windowId));
        }
    };

    /** Each client tick and after a legacy screen opens: see {@link org.kylebeep.legacyconnector.core.client.ManualOpenWait}. */
    public static void tickManual() {
        var player = Minecraft.getInstance().player;
        if (assigned != null && (player == null || player.containerMenu != assigned)) assigned = null; // closed, or another menu opened
        MANUAL.tick(MANUAL_HOST);
    }

    /**
     * The container a mod made the client player's open one by hand ({@code player.openContainer = container}, a plain field in 1.12): a screen of the
     * mod's own that is no GuiContainer has nothing else that names it. Null when none is.
     */
    private static LegacyMenu1122 assigned;

    /**
     * {@code player.openContainer = container} on the client ({@code container} null: back to the player's own). It becomes the player's open menu, so
     * the mod reads it back with its window id, which its messages to the server carry; the server's id for it (see {@link #manualOpen}) is taken when
     * it comes or when it came first.
     */
    public static void assignContainer(net.minecraft.world.entity.player.Player player, Container container) {
        Minecraft mc = Minecraft.getInstance();
        if (player == null || player != mc.player || GuiBridge1122.menuType() == null) return;
        if (container == null) {
            if (assigned != null && player.containerMenu == assigned) player.containerMenu = player.inventoryMenu;
            assigned = null;
            return;
        }
        if (player.containerMenu instanceof LegacyMenu1122 open && open.legacy() == container) return;
        if (mc.screen instanceof LegacyContainerScreen1122 cs && cs.getMenu().legacy() == container) return; // its menu takes the server's id
        // id 0 is the inventory's: a container only the client knows must not take the inventory's slot updates
        int id = container.windowId;
        LegacyMenu1122 menu = new LegacyMenu1122(GuiBridge1122.menuType(), id == 0 ? CLIENT_ONLY : id, player.getInventory(), container, null);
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
        if (Minecraft.getInstance().player.containerMenu instanceof LegacyMenu1122 left) org.kylebeep.legacyconnector.core.client.LeftWindow.leave(left);
    }

    public static void openFromServer(IGuiHandler handler, int id, int x, int y, int z) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        Object gui = handler.getClientGuiElement(id, player(p), WorldBridge1122.wrap(p.level()), x, y, z);
        if (gui instanceof GuiScreen screen) display(screen);
    }

    /** A stack's tooltip lines with formatting codes, as 1.12's {@code getTooltip} gave them (advanced lines when F3+H is on). */
    public static List<String> tooltipLines(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new ArrayList<>();
        return tooltipLines(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack));
    }

    static List<String> tooltipLines(net.minecraft.world.item.ItemStack modern) {
        List<String> out = new ArrayList<>();
        var mc = Minecraft.getInstance();
        var flag = mc.options.advancedItemTooltips ? net.minecraft.world.item.TooltipFlag.Default.ADVANCED : net.minecraft.world.item.TooltipFlag.Default.NORMAL;
        var context = mc.level == null ? net.minecraft.world.item.Item.TooltipContext.EMPTY : net.minecraft.world.item.Item.TooltipContext.of(mc.level);
        // an item of a 1.12 mod wrote its own colours as marker characters (PrivateUseColors): they go back into the string as it wrote them
        boolean own = modern.getItem() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item
                || modern.getItem() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
        for (var line : modern.getTooltipLines(context, mc.player, flag)) out.add(legacyText(line, own));
        return out;
    }

    /** A component as a string with {@code §} formatting codes. */
    public static String legacyText(net.minecraft.network.chat.Component component) {
        return legacyText(component, false);
    }

    /** {@link #legacyText(net.minecraft.network.chat.Component)}; with {@code markers} a colour that has no code is written as three marker characters. */
    private static String legacyText(net.minecraft.network.chat.Component component, boolean markers) {
        StringBuilder sb = new StringBuilder();
        component.visit((style, text) -> {
            if (text.isEmpty()) return java.util.Optional.empty();
            sb.append('§').append('r');
            if (style.getColor() != null) {
                int rgb = style.getColor().getValue();
                boolean named = false;
                for (var f : net.minecraft.ChatFormatting.values()) {
                    if (f.isColor() && f.getColor() != null && f.getColor() == rgb) {
                        sb.append('§').append(f.getChar());
                        named = true;
                        break;
                    }
                }
                if (markers && !named) sb.append(org.kylebeep.legacyconnector.core.PrivateUseColors.encode(rgb));
            }
            if (style.isObfuscated()) sb.append("§k");
            if (style.isBold()) sb.append("§l");
            if (style.isStrikethrough()) sb.append("§m");
            if (style.isUnderlined()) sb.append("§n");
            if (style.isItalic()) sb.append("§o");
            sb.append(text);
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        String s = sb.toString();
        return s.startsWith("§r") ? s.substring(2) : s;
    }

    private static final class Empty extends Container {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }
    }
}
