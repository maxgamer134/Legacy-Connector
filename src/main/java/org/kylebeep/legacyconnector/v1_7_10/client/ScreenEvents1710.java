package org.kylebeep.legacyconnector.v1_7_10.client;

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
        // a replaced screen coming back after the replacement failed is not offered to be replaced again
        if (ScreenGuard.REPLACED.restoring(e.getNewScreen()) || !wants(GuiOpenEvent.class) || waits(e.getNewScreen())) return;
        GuiScreen original = hosted(e.getNewScreen());
        if (original == null) original = ModernViews1710.opening(e.getNewScreen());
        GuiOpenEvent legacy = new GuiOpenEvent(original);
        net.minecraft.client.gui.screens.Screen meant = e.getNewScreen();
        var announcement = ScreenGuard.REPLACED.begin(() -> meant);
        boolean cancelled;
        try {
            cancelled = MinecraftForge.EVENT_BUS.post(legacy);
        } finally {
            ScreenGuard.REPLACED.end(announcement);
        }
        if (cancelled) {
            // the mod cancelled to show a screen that failed before, and nothing took its place: the game's opens
            if (!(announcement.refused() && net.minecraft.client.Minecraft.getInstance().screen == e.getCurrentScreen())) e.setCanceled(true);
        } else if (legacy.gui != original && !ScreenGuard.broken(legacy.gui)
                && (legacy.gui == null || !ModernViews1710.dresses(legacy.gui, original, e.getNewScreen()))) {
            net.minecraft.client.gui.screens.Screen shown = legacy.gui == null ? null : ClientGui.inPlaceOf(meant, legacy.gui);
            ScreenGuard.REPLACED.replaces(shown, () -> meant);
            e.setNewScreen(shown);
        }
    }
}
