package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.CoremodClientSites;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Coremod hook places of 1.12.2 around the view: the keys read each tick, the perspective key, the field of view, the mouse turning the player, the tilt when
 * hurt, the view bobbing, the turn of nausea, and the frame right before the HUD. Each is asked at the same step of 1.21 (mixins {@code ViewKeysHook1122Mixin},
 * {@code ViewDrawnHook1122Mixin}, {@code ViewTurnHook1122Mixin}).
 */
public final class CoremodSitesView1122 {
    private CoremodSitesView1122() {}

    private static final Class<?> GAME = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class;
    private static final Class<?> RENDERER = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.class;
    private static final String MC = "net/minecraft/client/Minecraft.", ER = "net/minecraft/client/renderer/EntityRenderer.";

    /** Minecraft.runTick, right after the keys were read: true ends the tick there. Value: the game. */
    public static final Site KEYS_READ = CoremodSites.site("client tick (keys read, 1.12.2)", new Class<?>[] {GAME}, MC + "func_71407_l()V#after:func_184118_az()V")
            .returns(boolean.class);
    /** The perspective key: the number of the last view (2); past it the first person view comes back. Value: the game. */
    public static final Site LAST_VIEW = CoremodSites.site("last perspective (1.12.2)", new Class<?>[] {GAME}, MC + "func_184117_aA()V#const:2").returns(int.class).plain();
    /** EntityRenderer.updateFovModifierHand: what the field of view is multiplied by when nobody is looked through (1). Value: the renderer. */
    public static final Site FOV_START = CoremodSites.site("field of view factor (1.12.2)", new Class<?>[] {RENDERER}, ER + "func_78477_e()V#const:1.0")
            .returns(float.class).plain();
    /** EntityRenderer.getFOVModifier, its answer, and the 90 degrees of the debug view. Value: the field of view. */
    public static final Site FOV = CoremodSites.site("field of view (1.12.2)", new Class<?>[] {float.class}, ER + "func_78481_a(FZ)F#tail").returns(float.class).plain();
    public static final Site FOV_DEBUG = CoremodSites.site("field of view of the debug view (1.12.2)", new Class<?>[] {float.class}, ER + "func_78481_a(FZ)F#const:90.0")
            .returns(float.class).plain();

    private static final String FRAME = ER + "func_181560_a(FJ)V#";
    /** The mouse is about to turn the player, with the cinematic camera or without (1.12.2 has the call twice): true keeps the view where it is. */
    public static final Site MOUSE_OFF_SMOOTH = mouseOff(", cinematic", "=" + FRAME + "after:fmul"), MOUSE_OFF = mouseOff("", "=" + FRAME + "after:fmul@2");
    /** The same: the hook turns the player itself. Values: the player, the changes of yaw and pitch as 1.12.2's Entity.turn takes them. */
    public static final Site MOUSE_TURNS_SMOOTH = mouseTurns(", cinematic", "=" + FRAME + "replace:func_70082_c(FF)V"),
            MOUSE_TURNS = mouseTurns("", "=" + FRAME + "replace:func_70082_c(FF)V@2");

    private static Site mouseOff(String label, String key) {
        return CoremodSites.site("mouse turns the player (may it" + label + ", 1.12.2)", new Class<?>[0], key).returns(boolean.class);
    }

    private static Site mouseTurns(String label, String key) {
        return CoremodSites.site("mouse turns the player (1.12.2" + label + ")", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class,
                float.class, float.class}, key).returns(void.class);
    }

    /**
     * Right before the HUD. A hook that ends the method there is not followed: the HUD and the screen are drawn. Values: the renderer, the partial tick, the time the frame may take, and the local variables of
     * the method: whether the window is active, the scaled size (as an object and its two sides), the mouse, the frame limit and the frames kept, the time left.
     */
    public static final Site BEFORE_HUD = CoremodSites.site("before the HUD (1.12.2)", new Class<?>[] {RENDERER, float.class, long.class, boolean.class,
            legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution.class, int.class, int.class, int.class, int.class, int.class, int.class, long.class, long.class},
            FRAME + "before:field_74319_N:Z").returns(boolean.class);

    /** EntityRenderer.hurtCameraEffect left out (true), and its start for a living viewer: the hook may draw, false leaves the tilt out. Value: the partial tick. */
    public static final Site HURT_OFF = CoremodSites.site("hurt tilt (left out, 1.12.2)", new Class<?>[0], ER + "func_78482_e(F)V#head-cancel").returns(boolean.class);
    public static final Site HURT = CoremodSites.site("hurt tilt (may it, 1.12.2)", new Class<?>[] {float.class}, ER + "func_78482_e(F)V#after:ifeq").returns(boolean.class);
    /** EntityRenderer.setupCameraTransform, right after the tilt. Value: the partial tick. */
    public static final Site HURT_DONE = CoremodSites.site("hurt tilt (done, 1.12.2)", new Class<?>[] {float.class},
            ER + "func_78479_a(FI)V#after:invokespecial net/minecraft/client/renderer/EntityRenderer.func_78482_e(F)V").returns(void.class);
    /** The same two of EntityRenderer.applyBobbing, for a player as the viewer. */
    public static final Site BOB_OFF = CoremodSites.site("view bobbing (left out, 1.12.2)", new Class<?>[0], ER + "func_78475_f(F)V#head-cancel").returns(boolean.class);
    public static final Site BOB = CoremodSites.site("view bobbing (may it, 1.12.2)", new Class<?>[] {float.class}, ER + "func_78475_f(F)V#after:ifeq").returns(boolean.class);
    /** The turn of nausea and portals, when there is one: false leaves it out. Value: the partial tick. */
    public static final Site DIZZY = CoremodSites.site("nausea turn (may it, 1.12.2)", new Class<?>[] {float.class}, ER + "func_78479_a(FI)V#after:ifle").returns(boolean.class);

    public static void touch() {
        // loads the places (the start reports)
    }

    private static Object game() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    private static Object renderer() {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.mcc$instance();
    }

    public static boolean keysRead() {
        return KEYS_READ.active() && KEYS_READ.cancels(game());
    }

    /** The number of the last view. */
    public static int lastView() {
        return LAST_VIEW.active() && LAST_VIEW.replace(null, game()) instanceof Number n ? n.intValue() : 2;
    }

    public static float fovStart(float value) {
        return FOV_START.active() && FOV_START.replace(null, renderer()) instanceof Number n ? n.floatValue() : value;
    }

    public static double fov(double value, boolean debug) {
        Site site = debug ? FOV_DEBUG : FOV;
        return site.active() && site.modify(0, (float) value) instanceof Number n && n.floatValue() != (float) value ? n.doubleValue() : value;
    }

    public static boolean mouseListed() {
        return MOUSE_OFF.listed() || MOUSE_OFF_SMOOTH.listed() || MOUSE_TURNS.listed() || MOUSE_TURNS_SMOOTH.listed();
    }

    /** Whether the hooks took the turn; {@code pitch} as 1.21 has it, down is more. */
    public static boolean mouseTurns(Player player, double yaw, double pitch) {
        boolean smooth = Minecraft.getInstance().options.smoothCamera;
        Site off = smooth ? MOUSE_OFF_SMOOTH : MOUSE_OFF, turns = smooth ? MOUSE_TURNS_SMOOTH : MOUSE_TURNS;
        if (off.active() && off.cancels()) return true;
        if (!turns.active() || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer view)) return false;
        return turns.stands(view, (float) yaw, (float) -pitch);
    }

    /** {@link #BEFORE_HUD}, drawn into the frame's GUI layer. */
    public static boolean beforeHud(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        if (!BEFORE_HUD.active()) return false;
        Minecraft mc = Minecraft.getInstance();
        var game = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        int limit = game.getLimitFramerate(), frames = Math.max(Math.min(mc.getFps(), limit), 60);
        RenderContext.beginGui(gui);
        try {
            return BEFORE_HUD.cancels(renderer(), partialTick, net.minecraft.Util.getNanos(), mc.isWindowActive(),
                    new legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution(game), gui.guiWidth(), gui.guiHeight(), mouseX, mouseY, limit, frames, 0L,
                    1000000000L / frames / 4L);
        } finally {
            RenderContext.end();
        }
    }

    /** {@link #HURT_OFF}, {@link #HURT} around the tilt. */
    public static void hurt(PoseStack pose, float partialTick, Runnable own) {
        if (!(HURT_OFF.active() && HURT_OFF.cancels()) && (!HURT.active() || may(HURT, Minecraft.getInstance().getCameraEntity() instanceof LivingEntity, pose, partialTick))) own.run();
        if (HURT_DONE.active()) multiply(pose, CoremodClientSites.drawnBy(HURT_DONE, partialTick));
    }

    public static void bob(PoseStack pose, float partialTick, Runnable own) {
        if (!(BOB_OFF.active() && BOB_OFF.cancels()) && (!BOB.active() || may(BOB, Minecraft.getInstance().getCameraEntity() instanceof Player, pose, partialTick))) own.run();
    }

    public static boolean dizzy(float partialTick) {
        return !DIZZY.active() || !DIZZY.vetoes(partialTick);
    }

    /** Asks a hook that also draws into the view: false when it leaves the game's own part out. */
    private static boolean may(Site site, boolean asked, PoseStack pose, float partialTick) {
        if (!asked) return true;
        boolean[] no = new boolean[1];
        BooleanSupplier hook = () -> site.vetoes(partialTick);
        multiply(pose, CoremodClientSites.drawn(() -> no[0] = hook.getAsBoolean()));
        return !no[0];
    }

    private static void multiply(PoseStack pose, org.joml.Matrix4f drawn) {
        if (drawn != null) pose.last().pose().mul(drawn);
    }
}
