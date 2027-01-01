package org.kylebeep.legacyconnector.v1_12_2.client;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's HUD elements ({@code GuiIngame.renderHotbar}, {@code renderPlayerStats}, ...) drawn by the modern HUD's own private methods, and
 * HUDs of mods ({@code Minecraft.ingameGUI} replaced by a subclass) drawn in place of the game's, as 1.12.2 did.
 */
public final class Hud1122 {
    private static final Map<String, Optional<Method>> METHODS = new ConcurrentHashMap<>();
    /** HUDs of mods that threw while drawing: the game's HUD is shown again instead of them. */
    private static final Set<GuiIngame> FAILED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** The layers of the frame while a mod's HUD is drawing: a game HUD drawn now is the one that mod asked for with {@code super.renderGameOverlay}. */
    private static Runnable gameLayers;
    private static boolean gameHudDrawn;
    private static boolean leftOut;
    private static boolean own;

    private Hud1122() {}

    /** Runs one of the HUD's private drawing methods at the current legacy GUI frame; its first {@link GuiGraphics} argument is added here. */
    public static void draw(String method, Object... args) {
        GuiGraphics gui = RenderContext.gui();
        Minecraft mc = Minecraft.getInstance();
        if (gui == null || mc.gui == null || mc.player == null || mc.level == null || mc.gameMode == null) return;
        Optional<Method> found = METHODS.computeIfAbsent(method + "/" + (args.length + 1), k -> find(method, args.length + 1));
        if (found.isEmpty()) return;
        Object[] all = new Object[args.length + 1];
        int next = 0;
        Class<?>[] types = found.get().getParameterTypes();
        for (int i = 0; i < all.length; i++) all[i] = types[i] == GuiGraphics.class ? gui : args[next++];
        try {
            found.get().invoke(mc.gui, all);
        } catch (java.lang.reflect.InvocationTargetException e) {
            RenderErrors1122.report("drawing the HUD (" + method + ")", e.getCause() == null ? e : e.getCause());
        } catch (ReflectiveOperationException | RuntimeException e) {
            RenderErrors1122.report("drawing the HUD (" + method + ")", e);
        }
    }

    /**
     * {@link #draw} for the elements 1.12.2 drew without touching the blending: the modern ones switch it off when they are done, and what a mod's
     * HUD draws after them would lose its transparency.
     */
    public static void drawKeepingBlend(String method, Object... args) {
        var before = new net.neoforged.neoforge.client.GlStateBackup();
        com.mojang.blaze3d.systems.RenderSystem.backupGlState(before);
        draw(method, args);
        if (before.blendEnabled) com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        else com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** {@link #drawKeepingBlend} for rows of icons: 1.12.2 began at the lowest, whatever stood there; the rows drawn since count for what follows. */
    public static void drawFromTheBottom(String method) {
        Gui hud = Minecraft.getInstance().gui;
        if (hud == null) return;
        int left = hud.leftHeight, right = hud.rightHeight;
        hud.leftHeight = hud.rightHeight = 39;
        try {
            drawKeepingBlend(method);
        } finally {
            hud.leftHeight = Math.max(left, hud.leftHeight);
            hud.rightHeight = Math.max(right, hud.rightHeight);
        }
    }

    static Optional<Method> find(String name, int parameters) {
        for (Method m : Gui.class.getDeclaredMethods()) {
            if (m.isSynthetic() || !m.getName().equals(name) || m.getParameterCount() != parameters) continue;
            if (!java.util.Arrays.asList(m.getParameterTypes()).contains(GuiGraphics.class)) continue;
            try {
                m.setAccessible(true);
                return Optional.of(m);
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /**
     * The whole HUD of the game ({@code GuiIngame.renderGameOverlay}). Within a mod's HUD that is what its {@code super.renderGameOverlay} drew: the
     * layers, with 1.12.2's own events around them. The modern events around the HUD are the frame's and come once, however often a HUD asks.
     */
    public static void drawAll() {
        GuiGraphics gui = RenderContext.gui();
        Minecraft mc = Minecraft.getInstance();
        if (gui == null || mc.gui == null || mc.player == null || mc.level == null) return;
        if (gameLayers == null) {
            mc.gui.render(gui, mc.getTimer());
            return;
        }
        gameHudDrawn = true;
        mc.gui.leftHeight = 39;
        mc.gui.rightHeight = 39;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (ClientEvents1122.hudStart(gui, partial)) return;
        gameLayers.run();
        ClientEvents1122.hudEnd(gui, partial);
        // each layer lies above the one before; what the mod draws next was simply painted over them
        gui.flush();
        com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    /**
     * Draws the layers of a frame. A HUD a mod put into {@code Minecraft.ingameGUI} with a {@code renderGameOverlay} of its own is drawn in place of
     * the game's part of them, as 1.12.2's {@code EntityRenderer} did; when it does not call super, the layers of modern mods still follow, with the
     * events around each of the game's layers (1.12.2 had no such mods; its own element events came from the game's HUD, and stay away with it).
     */
    public static void drawLayers(GuiGraphics graphics, float partial, Runnable layers) {
        own = false;
        GuiIngame hud = gameLayers != null ? null : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().ingameGUI;
        if (!drawn(hud, hidden())) {
            layers.run();
            return;
        }
        gameLayers = layers;
        gameHudDrawn = false;
        boolean failed = false;
        RenderContext.beginGui(graphics);
        try {
            hud.renderGameOverlay(partial);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed = true;
            FAILED.add(hud);
            RenderErrors1122.report("drawing the HUD " + hud.getClass().getName() + " (the game's HUD is shown instead from now on)", e);
        } finally {
            RenderContext.end();
            gameLayers = null;
        }
        own = gameHudDrawn || !failed;
        if (gameHudDrawn) return;
        leftOut = !failed;
        try {
            layers.run();
        } finally {
            leftOut = false;
        }
    }

    /**
     * Before each layer the game draws within a mod's HUD: the state 1.12.2's own elements began with ({@code GuiIngame.renderHotbar}: colour white;
     * {@code GuiIngameForge}: blending as usual). Outside such a HUD each event gives the state back at its end; within one the frame of the HUD does so, at the
     * very end, and what a handler left (a colour nearly see-through) would lie on the next layer.
     */
    public static void beforeLayer() {
        if (gameLayers != null) neutral();
    }

    /** White, the usual blending, depth tested and written. */
    public static void neutral() {
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.depthFunc(515); // GL_LEQUAL
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
    }

    /** Whether the game's own layer {@code name} is not drawn now, because a mod's HUD took its place. */
    public static boolean leavesOut(net.minecraft.resources.ResourceLocation name) {
        return leftOut && name.getNamespace().equals("minecraft");
    }

    /** Whether the HUD of this frame was a mod's: 1.12.2's events around the HUD came from within it, or not at all. */
    static boolean wasOwn() {
        return own;
    }

    /** Whether the HUD in use is a mod's ({@link #drawLayers} draws it). */
    static boolean inUse() {
        return drawn(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().ingameGUI, hidden());
    }

    /** F1 with no screen open: 1.12.2's {@code EntityRenderer} did not ask {@code Minecraft.ingameGUI} then, whoever's it was. */
    private static boolean hidden() {
        return !org.kylebeep.legacyconnector.core.client.HudShown.now();
    }

    static boolean drawn(GuiIngame hud, boolean hidden) {
        return !hidden && replaces(hud);
    }

    static boolean replaces(GuiIngame hud) {
        return hud != null && hud != GuiIngame.mcc$INSTANCE && OWN.get(hud.getClass()) && !FAILED.contains(hud);
    }

    /** Whether a mod's class below the layer's own HUD classes declares {@code renderGameOverlay(float)}. */
    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                // only that method is looked at: another one may name a class of a mod that is not there
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "renderGameOverlay", float.class)) return true;
            }
            return false;
        }
    };
}
