package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.core.client.HudShown;

/**
 * A 1.7.10 mod's own HUD in {@code Minecraft.ingameGUI}: drawn in place of the game's layers, as 1.7.10's {@code EntityRenderer} called its
 * {@code renderGameOverlay}. The layers 1.7.10 knew nothing of follow (titles, effects, the frost, those of other mods). As Hud1122.drawLayers.
 */
public final class ReplacedHud1710 {
    private static final Set<GuiIngame> FAILED = Collections.newSetFromMap(new WeakHashMap<>());
    /** What GuiIngameForge drew itself; the camera overlays are left out by their parts ({@link #leavesOut(CameraOverlays.Part)}). */
    private static final Set<ResourceLocation> DRAWN = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.JUMP_METER,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.SELECTED_ITEM_NAME, VanillaGuiLayers.BOSS_OVERLAY, VanillaGuiLayers.SLEEP_OVERLAY,
            VanillaGuiLayers.DEMO_OVERLAY, VanillaGuiLayers.DEBUG_OVERLAY, VanillaGuiLayers.SCOREBOARD_SIDEBAR, VanillaGuiLayers.OVERLAY_MESSAGE, VanillaGuiLayers.CHAT,
            VanillaGuiLayers.TAB_LIST);
    /** Whether 1.7.10 mods are hosted: this runs in every game, and the legacy classes stay unloaded in the others. */
    private static boolean registered;
    private static float partial;
    private static Runnable gameLayers;
    private static boolean gameHudDrawn;
    private static boolean leftOut;
    private static boolean active;
    /** This frame's HUD had the game's own drawn, by Forge's class: it posts the events as ever. */
    private static boolean forgeDrew;

    private ReplacedHud1710() {}

    static void enable() {
        registered = true;
    }

    public static void drawLayers(GuiGraphics graphics, float partial, Runnable layers) {
        GuiIngame hud = !registered || gameLayers != null ? null : current();
        if (hud == null) {
            layers.run();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int mouseX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()));
        int mouseY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
        gameLayers = layers;
        ReplacedHud1710.partial = partial;
        gameHudDrawn = forgeDrew = false;
        active = true;
        boolean failed = false;
        try {
            RenderContext.beginGui(graphics);
            try {
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(516, 0.1F); // EntityRenderer set it before the call
                hud.renderGameOverlay(partial, mc.screen != null, mouseX, mouseY);
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                failed = true;
                FAILED.add(hud);
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 replaced HUD", null, e);
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud")
                        .warn("Drawing the HUD {} failed; the game's HUD is shown instead from now on", hud.getClass().getName(), e);
            } finally {
                RenderContext.end();
                gameLayers = null;
            }
            if (gameHudDrawn) return; // a plain GuiIngame's super call drew the layers itself
            if (!failed) {
                // what stacks above the hotbar's rows continues from where the mod's HUD ended
                if (hud instanceof GuiIngameForge) {
                    mc.gui.leftHeight = Math.max(mc.gui.leftHeight, GuiIngameForge.left_height);
                    mc.gui.rightHeight = Math.max(mc.gui.rightHeight, GuiIngameForge.right_height);
                }
                graphics.flush();
                com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
            }
            leftOut = !failed;
            active = !failed;
            layers.run();
        } finally {
            leftOut = false;
            gameLayers = null;
            active = false;
        }
    }

    /** {@code GuiIngame.renderGameOverlay} called from within a replaced HUD: the game's layers. Whether it was one. */
    public static boolean drawAll(GuiIngame self) {
        if (gameLayers == null) return false;
        GuiGraphics gui = RenderContext.gui();
        if (gui == null || gameHudDrawn) return true;
        gameHudDrawn = true;
        // a mod's HUD around the one it found: that one is Forge's and posts the events, vanilla's knew none
        forgeDrew = self instanceof GuiIngameForge;
        if (forgeDrew && HudEvents1710.preAll(gui, partial)) {
            forgeDrew = false; // cancelled: nothing of it is drawn and no event follows
            return true;
        }
        active = !forgeDrew;
        try {
            gameLayers.run();
        } finally {
            active = true;
        }
        // what the mod draws next was simply painted over them
        gui.flush();
        com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
        return true;
    }

    /** As Hud1122.beforeLayer: a layer drawn within a mod's HUD begins with the state 1.7.10's own HUD gave its elements. */
    public static void beforeLayer() {
        if (gameLayers != null) org.kylebeep.legacyconnector.v1_12_2.client.Hud1122.neutral();
    }

    public static boolean leavesOut(ResourceLocation name) {
        return leftOut && DRAWN.contains(name);
    }

    /** The vignette, the helmet's and the portal's overlay came from the old HUD; the spyglass and the frost are the game's. */
    static boolean leavesOut(CameraOverlays.Part part) {
        return leftOut && part != CameraOverlays.Part.SPYGLASS && part != CameraOverlays.Part.FROSTBITE;
    }

    /** A mod's HUD has this frame: the legacy events come from within it (GuiIngameForge's) or not at all (a plain GuiIngame's). */
    static boolean active() {
        return active;
    }

    /** Whether the HUD of the next drawing is a mod's (asked before the layers are reached). */
    static boolean inUse() {
        return registered && current() != null;
    }

    /** At the end of the frame: whether a mod's HUD posted its last events itself, or had none. */
    static boolean endedItself() {
        return inUse() && !forgeDrew;
    }

    private static GuiIngame current() {
        if (!HudShown.now()) return null;
        GuiIngame hud = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().ingameGUI;
        return replaces(hud) && !FAILED.contains(hud) ? hud : null;
    }

    /** Whether this HUD is a mod's: of a class of its own, whichever part it overrides. */
    static boolean replaces(GuiIngame hud) {
        return hud != null && hud.getClass() != GuiIngame.class && hud.getClass() != GuiIngameForge.class;
    }
}
