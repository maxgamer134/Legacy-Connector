package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesInput;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiOpenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Feeds screen events to the legacy Forge bus: GuiOpenEvent for every screen but those that wait for the game (a modern one as the 1.7.10 screen it was,
 * {@link ModernViews1710#opening}), and the init/draw events of legacy screens. Screens a replacing mod returns are hosted by {@link LegacyScreen}.
 */
public final class ScreenEvents1710 {
    private ScreenEvents1710() {}

    private static boolean screenOpen;

    public static void register() {
        org.kylebeep.legacyconnector.core.client.MouseQueueEvents.register();
        NeoForge.EVENT_BUS.addListener(ScreenEvents1710::onOpening);
        org.kylebeep.legacyconnector.compat.nei.ContainerHooks.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            if (e.getCurrentScreen() == null) legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$resetMotion();
            ClientGui.leaveAssigned(e.getNewScreen());
            if (e.getNewScreen() instanceof net.minecraft.client.gui.screens.TitleScreen) PendingTextures.makeWaiting();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> ClientGui.tickManual());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            // Forge posted GuiOpenEvent(null) when the last screen closed; handlers reset on it what they remembered about the screens
            boolean open = net.minecraft.client.Minecraft.getInstance().screen != null;
            if (screenOpen && !open && wants(GuiOpenEvent.class)) MinecraftForge.EVENT_BUS.post(new GuiOpenEvent(null));
            screenOpen = open;
        });
        org.kylebeep.legacyconnector.core.client.WorldTypeEditors.add(ModernViews1710::worldTypes, ModernViews1710::createWorld);
        NeoForge.EVENT_BUS.addListener(ModernViews1710::onInit);
        NeoForge.EVENT_BUS.addListener(ModernViews1710::followButtons);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> ModernViews1710.closed(e.getScreen()));
        // last, when no handler puts another screen in its place
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ScreenEvent.Opening e) ->
                {
                    GuiScreen legacy = hosted(e.getNewScreen());
                    org.kylebeep.legacyconnector.v1_6_4.bridge.SharedStacks147.opened(legacy);
                    org.kylebeep.legacyconnector.v1_6_4.bridge.SharedStacks125.opened(legacy);
                });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> {
            GuiScreen legacy = hosted(e.getScreen());
            org.kylebeep.legacyconnector.v1_6_4.bridge.SharedStacks147.closed(legacy);
            org.kylebeep.legacyconnector.v1_6_4.bridge.SharedStacks125.closed(legacy);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseScrolled.Pre e) -> legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$scrolled(e.getScrollDeltaY()));
        // a mod's hook around the input of every screen (1.7.10 had no event there) sees the game's own screens too
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (offerMouse(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), true, 0)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (offerMouse(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), false, 0)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            int wheel = (int) Math.round(e.getScrollDeltaY() * 120.0D);
            if (wheel != 0 && offerMouse(e.getScreen(), e.getMouseX(), e.getMouseY(), -1, false, wheel)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre e) -> {
            takenKey = offerKey(e.getScreen(), e.getKeyCode(), e.getScanCode(), e.getModifiers(), true);
            if (takenKey) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyReleased.Pre e) -> {
            if (offerKey(e.getScreen(), e.getKeyCode(), e.getScanCode(), e.getModifiers(), false)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.CharacterTyped.Pre e) -> {
            if (takenKey && standIn(e.getScreen(), CoremodSitesInput.KEY) != null) e.setCanceled(true); // the character came with its key
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            GuiScreen legacy = hosted(e.getScreen());
            if (legacy == null || !wants(GuiScreenEvent.InitGuiEvent.Post.class)) return;
            GuiScreenEvent.InitGuiEvent.Post post = new GuiScreenEvent.InitGuiEvent.Post(legacy, legacy.mcc$buttons());
            MinecraftForge.EVENT_BUS.post(post);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Pre e) -> {
            if (wants(GuiScreenEvent.DrawScreenEvent.Pre.class) && draw(e, true)) e.setCanceled(true); // the screen is not drawn
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ModernViews1710::drawDressed);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post e) -> {
            try {
                if (wants(GuiScreenEvent.DrawScreenEvent.Post.class)) draw(e, false);
            } finally {
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$frameDrawn(); // a held mouse event lasts one draw
            }
        });
    }

    /** A hook took the last key pressed on a screen of the game. */
    private static boolean takenKey;

    /** The stand-in of a screen of the game, while a hook asks for this kind of input; null for hosted screens, which ask themselves. */
    private static GuiScreen standIn(net.minecraft.client.gui.screens.Screen screen, CoremodSites.Site place) {
        return screen == null || !place.active() || hosted(screen) != null || screen instanceof LegacyHostedScreen ? null : ModernViews1710.of(screen);
    }

    private static boolean offerMouse(net.minecraft.client.gui.screens.Screen screen, double x, double y, int button, boolean pressed, int wheel) {
        GuiScreen view = standIn(screen, CoremodSitesInput.MOUSE);
        return view != null && offer(view, () -> view.mcc$offerMouse((int) x - offsetOf(view), (int) y, button, pressed, wheel));
    }

    private static boolean offerKey(net.minecraft.client.gui.screens.Screen screen, int key, int scanCode, int modifiers, boolean pressed) {
        GuiScreen view = standIn(screen, CoremodSitesInput.KEY);
        int legacyKey = view == null ? 0 : LegacyKeys.toLegacy(key);
        if (legacyKey == 0) return false;
        char c = pressed ? org.kylebeep.legacyconnector.core.input.KeyCharacters.of(key, scanCode, org.lwjgl.glfw.GLFW.GLFW_PRESS, modifiers) : '\0';
        return offer(view, () -> view.mcc$offerKey(c, legacyKey, pressed));
    }

    /** A hook that fails on a screen of the game leaves it its input (a hosted screen closes instead, see ScreenGuard). */
    private static boolean offer(GuiScreen view, java.util.function.BooleanSupplier hook) {
        try {
            return hook.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(view.getClass(), "a mod's hook around the input of screens failed on a screen of the game, which has the input", e);
            return false;
        }
    }

    /** Forge's event before or after a screen is drawn; whether a handler cancelled it. */
    private static boolean draw(ScreenEvent.Render e, boolean before) {
        // a game screen is seen through its stand-in, as for InitGuiEvent (ModernViews1710), so a mod drawing on every screen (cursor effects) still does
        GuiScreen legacy = hosted(e.getScreen());
        if (legacy == null) legacy = ModernViews1710.of(e.getScreen());
        // a stand-in laid out apart from the modern screen (the inventory while potion effects show): handlers draw in the legacy frame
        int dx = legacy instanceof ModernViews1710.View v ? v.mcc$offsetX() : 0;
        var pose = e.getGuiGraphics().pose();
        pose.pushPose();
        pose.translate(dx, 0, 0);
        RenderContext.beginGui(e.getGuiGraphics());
        try {
            int x = e.getMouseX() - dx, y = e.getMouseY();
            return MinecraftForge.EVENT_BUS.post(before ? new GuiScreenEvent.DrawScreenEvent.Pre(legacy, x, y, LegacyScreen.partialTicks(e.getPartialTick()))
                    : new GuiScreenEvent.DrawScreenEvent.Post(legacy, x, y, LegacyScreen.partialTicks(e.getPartialTick())));
        } finally {
            RenderContext.end();
            pose.popPose();
        }
    }

    /** The legacy screen a hosting modern screen shows: a replaced screen or a legacy container GUI (both are GuiScreens to Forge's events). */
    private static GuiScreen hosted(net.minecraft.client.gui.screens.Screen screen) {
        if (screen instanceof LegacyScreen ls) return ls.legacy();
        if (screen instanceof LegacyContainerScreen lcs) return lcs.legacy();
        return null;
    }

    /** The legacy window a modern one hosts, else the stand-in legacy mods see for it. */
    public static legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer windowOf(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        GuiScreen legacy = hosted(screen);
        if (legacy == null) legacy = ModernViews1710.of(screen);
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer window ? window : null;
    }

    /** The legacy slot behind one a modern window shows, or null. */
    public static legacyconnector.v1_7_10.net.minecraft.inventory.Slot slotOf(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer window,
            net.minecraft.world.inventory.Slot slot) {
        if (slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls) return ls.legacy();
        var shown = window.inventorySlots;
        return shown != null && slot.index >= 0 && slot.index < shown.inventorySlots.size() ? shown.getSlot(slot.index) : null;
    }

    /** How far right of its legacy stand-in the modern window's frame lies. */
    public static int offsetOf(GuiScreen window) {
        return window instanceof ModernViews1710.View v ? v.mcc$offsetX() : 0;
    }

    static boolean wants(Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    /** Screens that wait for the game and close themselves when it is ready: with another in their place nothing would. A mod's own picture for them is not shown. */
    private static boolean waits(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen || screen instanceof net.minecraft.client.gui.screens.ConnectScreen
                || screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen || screen instanceof net.minecraft.client.gui.screens.ProgressScreen
                || screen instanceof net.minecraft.client.gui.screens.GenericMessageScreen
                || screen instanceof net.minecraft.client.gui.screens.GenericWaitingScreen || screen instanceof net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
    }

    /** Forge asked for every screen, whoever opened it; a handler can keep it closed or put another in its place. */
    static void onOpening(ScreenEvent.Opening e) {
        if (!wants(GuiOpenEvent.class) || waits(e.getNewScreen())) return;
        GuiScreen original = hosted(e.getNewScreen());
        if (original == null) original = ModernViews1710.opening(e.getNewScreen());
        GuiOpenEvent legacy = new GuiOpenEvent(original);
        if (MinecraftForge.EVENT_BUS.post(legacy)) {
            e.setCanceled(true);
        } else if (legacy.gui != original && !ScreenGuard.broken(legacy.gui)
                && (legacy.gui == null || !ModernViews1710.dresses(legacy.gui, original, e.getNewScreen()))) {
            e.setNewScreen(legacy.gui == null ? null : ClientGui.inPlaceOf(e.getNewScreen(), legacy.gui));
        }
    }
}
