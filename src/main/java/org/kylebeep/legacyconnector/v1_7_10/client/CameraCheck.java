package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.LegacyEntitySizes;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Says in the log when the own player's view stands beside the height the game would give it for its pose, and what moved it there: a mod's
 * {@code eyeHeight}, {@code yOffset}, size or render tick. A reporter's picture of a camera that is too high does not tell which of these it was;
 * the line does. It is written after two seconds of it, once for each cause and at most {@link #LINES} times.
 */
public final class CameraCheck {
    /** A sneaking or swimming player's view is still on its way for a few ticks; this is longer and further than that. */
    private static final int TICKS = 40;
    private static final double BESIDE = 0.25;
    private static final int LINES = 4;
    private static int ticks, written;
    private static String last = "";

    private CameraCheck() {}

    static void tick() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (written >= LINES || player == null || mc.level == null || mc.isPaused() || !LegacyMods.hasFamily("1.7.10")) return;
        if (mc.getCameraEntity() != player || player.isSpectator() || player.isPassenger() || player.isSleeping() || player.isDeadOrDying()) {
            ticks = 0;
            return;
        }
        var camera = mc.gameRenderer.getMainCamera();
        double beside = height(camera, player) - player.getDimensions(player.getPose()).eyeHeight();
        if (!(Math.abs(beside) > BESIDE)) {
            ticks = 0;
            return;
        }
        if (++ticks != TICKS) return;
        String cause = causes();
        // the height of the feet and the like change all the time; what moved the view does not
        if (cause.equals(last)) return;
        last = cause;
        written++;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Camera").info("The view is {} blocks {} the player's usual eye: {}",
                String.format(java.util.Locale.ROOT, "%.2f", Math.abs(beside)), beside > 0 ? "above" : "below", cause);
    }

    /** The height above the player's feet the view is taken from (in third person: the point the camera backs away from). */
    private static double height(net.minecraft.client.Camera camera, net.minecraft.world.entity.player.Player player) {
        return camera.eyeHeight + LegacyRendererOverrides.eyeRaise(camera, player, 1.0F);
    }

    private static String causes() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        var legacy = EntityBridge.wrap(player) instanceof EntityPlayer p ? p : null;
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        return "pose " + player.getPose() + ", modern eye " + player.getEyeHeight() + ", eye a mod wrote " + LegacyEntitySizes.storedEyeHeight(player)
                + ", size a mod wrote " + LegacyEntitySizes.storedWidth(player) + " x " + LegacyEntitySizes.storedHeight(player) + ", height " + player.getBbHeight()
                + (legacy == null ? "" : ", eyeHeight " + EntityPlayer.mcc$get$eyeHeight(legacy) + " of " + legacy.getDefaultEyeHeight() + ", yOffset " + legacy.yOffset)
                + ", renderer " + (renderer == null ? "none" : renderer.getClass().getName()) + ", render tick " + LegacyRendererOverrides.frameEye(player)
                + ", scale " + player.getScale();
    }

    /** One line for a scripted test: the view above the feet, then {@link #causes}. */
    public static String describe() {
        var mc = Minecraft.getInstance();
        return "view above feet " + height(mc.gameRenderer.getMainCamera(), mc.player) + ", " + causes();
    }
}
