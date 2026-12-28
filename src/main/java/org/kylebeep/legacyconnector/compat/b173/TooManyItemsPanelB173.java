package org.kylebeep.legacyconnector.compat.b173;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.InventoryScreen;
import legacyconnector.vb1_7_3.net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.kylebeep.legacyconnector.vb1_7_3.ContentB173;
import org.kylebeep.legacyconnector.vb1_7_3.GuiDrawB173;
import org.kylebeep.legacyconnector.vb1_7_3.client.ClientGuiB173;
import org.kylebeep.legacyconnector.vb1_7_3.client.LegacyB173Screen;

/**
 * MOD-SPECIFIC: TooManyItems for Beta 1.7.3 (ModLoader mod {@code mod_TooManyItems}). Remove this class and its install call in
 * {@code ClientB173} to drop it.
 *
 * <p>TooManyItems shipped an edited copy of Beta's {@code GuiContainer} ({@code id.class}) that adds four calls into its own
 * {@code TMIController}. The loader drops copies of base classes, so the panel never appeared. A survey of the local Beta archives found
 * no other mod shipping a {@code GuiContainer} copy, so there is no generic replay to build. This class makes the same four calls from
 * the modern container screens. TMI's own code draws the panel, keeps the item list and handles the clicks:
 * <ul>
 * <li>{@code new TMIController(screen, itemRenderer)} when a container screen opens,</li>
 * <li>{@code onEnterFrame(mouseX, mouseY, xSize, ySize)} after it draws, in the GUI-corner translation the copy drew in,</li>
 * <li>{@code onClick(x, y, button)} before it handles a press; false means TMI took the click,</li>
 * <li>{@code TMICompatibility.restoreCompetingMods()} when it closes.</li>
 * </ul>
 */
public final class TooManyItemsPanelB173 {
    private static final String MOD = "mod_TooManyItems";
    private record Api(MethodHandle create, MethodHandle frame, MethodHandle click, MethodHandle disable, MethodHandle restore) {}
    private static Api api;
    private static boolean resolved;
    private static Screen screen;
    private static Object controller;
    private static HandledScreen window;
    private static int failures;

    private TooManyItemsPanelB173() {}

    public static void install() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((ScreenEvent.Init.Post e) -> open(e.getScreen()));
        bus.addListener((ScreenEvent.Render.Post e) -> {
            if (e.getScreen() == screen && controller != null) frame(e.getGuiGraphics(), e.getMouseX(), e.getMouseY());
        });
        bus.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (e.getScreen() == screen && controller != null && click((int) e.getMouseX(), (int) e.getMouseY(), e.getButton())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.Closing e) -> {
            if (e.getScreen() == screen) close();
        });
    }

    /** True while a container screen has TMI's controller (scenario checks). */
    public static boolean active() {return controller != null;}

    private static Api api() {
        if (resolved) return api;
        resolved = true;
        for (var mod : ContentB173.loadedMods()) {
            if (!mod.getClass().getSimpleName().equals(MOD)) continue;
            try {
                String prefix = mod.getClass().getName().substring(0, mod.getClass().getName().length() - MOD.length());
                ClassLoader loader = mod.getClass().getClassLoader();
                Class<?> type = Class.forName(prefix + "TMIController", true, loader);
                Class<?> compatibility = Class.forName(prefix + "TMICompatibility", true, loader);
                var lookup = MethodHandles.publicLookup();
                api = new Api(lookup.findConstructor(type, MethodType.methodType(void.class, HandledScreen.class, ItemRenderer.class)),
                        lookup.findVirtual(type, "onEnterFrame", MethodType.methodType(void.class, int.class, int.class, int.class, int.class)),
                        lookup.findVirtual(type, "onClick", MethodType.methodType(boolean.class, int.class, int.class, int.class)),
                        lookup.findStatic(compatibility, "disableCompetingMods", MethodType.methodType(void.class)),
                        lookup.findStatic(compatibility, "restoreCompetingMods", MethodType.methodType(void.class)));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("TooManyItems panel: its controller was not found", error);
            }
            break;
        }
        return api;
    }

    private static void open(Screen opened) {
        if (!(opened instanceof AbstractContainerScreen<?>) || opened instanceof CreativeModeInventoryScreen) return;
        Api calls = api();
        if (calls == null) return;
        var minecraft = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance();
        try (var reads = legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads(); var scope = context(minecraft)) {
            if (opened == screen && window != null) {
                // a resize: Beta set the new size on the same screen object, and its controller stayed
                if (!(opened instanceof LegacyB173Screen)) window.init(minecraft, opened.width, opened.height);
                return;
            }
            close();
            HandledScreen gui = opened instanceof LegacyB173Screen legacy ? legacy.mcc$gui() : null;
            if (gui == null) {
                var player = actor(minecraft);
                if (player == null) return;
                gui = new InventoryScreen(player);
                gui.init(minecraft, opened.width, opened.height);
            }
            controller = calls.create().invoke(gui, new ItemRenderer());
            calls.disable().invoke();
            screen = opened;
            window = gui;
        } catch (Throwable error) {
            fail("open", error);
        }
    }

    private static void frame(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        var container = (AbstractContainerScreen<?>) screen;
        var minecraft = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance();
        try (var reads = legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads(); var scope = context(minecraft)) {
            ClientGuiB173.begin(graphics);
            try {
                // the copy's drawScreen called it inside glPushMatrix + glTranslatef(guiLeft, guiTop) with a white colour
                GuiDrawB173.push();
                GuiDrawB173.translate(container.getGuiLeft(), container.getGuiTop(), 0);
                GuiDrawB173.color(1, 1, 1, 1);
                api.frame().invoke(controller, mouseX, mouseY, container.getXSize(), container.getYSize());
            } finally {
                GuiDrawB173.pop();
                ClientGuiB173.end();
            }
        } catch (Throwable error) {
            fail("onEnterFrame", error);
        }
    }

    /** True when TMI took the click (its controller returned false), so the screen must not handle it. */
    private static boolean click(int x, int y, int button) {
        var minecraft = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance();
        try (var reads = legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads(); var scope = context(minecraft)) {
            boolean taken = !(boolean) api.click().invoke(controller, x, y, button);
            // TMI gives and deletes items through the player's legacy inventory; write those changes to the native player
            if (taken) LegacyB173Screen.commitPlayer();
            return taken;
        } catch (Throwable error) {
            fail("onClick", error);
            return false;
        }
    }

    private static void close() {
        if (controller != null) {
            try {
                api.restore().invoke();
            } catch (Throwable error) {
                fail("restoreCompetingMods", error);
            }
        }
        screen = null;
        controller = null;
        window = null;
    }

    /**
     * The calls run in the acting player's own world: Beta single player had one world, so TMI's {@code isMultiplayer()} (the world's
     * remote flag) is false there and it gives items itself; a dedicated server's client world is remote and TMI sends {@code /give}.
     */
    private static legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.ContextScope context(
            legacyconnector.vb1_7_3.net.minecraft.client.Minecraft minecraft) {
        var player = actor(minecraft);
        return legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(player == null ? null : player.world, player);
    }

    /**
     * The player TMI acts for. In single player that is the integrated server player's legacy view (the one Beta GUIs on this client edit
     * and {@link LegacyB173Screen#commitPlayer} writes back), never the client-side view, whose world reads as remote.
     */
    private static legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity actor(
            legacyconnector.vb1_7_3.net.minecraft.client.Minecraft minecraft) {
        var game = net.minecraft.client.Minecraft.getInstance();
        var server = game.getSingleplayerServer();
        if (server != null && game.player != null) {
            var serverPlayer = server.getPlayerList().getPlayer(game.player.getUUID());
            if (serverPlayer != null) {
                var view = org.kylebeep.legacyconnector.vb1_7_3.PlayerViewB173.existing(serverPlayer);
                if (view == null && org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173.wrap(serverPlayer)
                        instanceof org.kylebeep.legacyconnector.vb1_7_3.PlayerViewB173 wrapped) view = wrapped;
                if (view != null) return view;
            }
        }
        return legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$get$player(minecraft);
    }

    private static void fail(String call, Throwable error) {
        if (failures++ < 5) org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("TooManyItems panel: {} failed", call, error);
        screen = null;
        controller = null;
        window = null;
    }
}
