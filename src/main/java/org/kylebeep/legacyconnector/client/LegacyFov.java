package org.kylebeep.legacyconnector.client;

/**
 * The field of view legacy code reads (1.7.10's and 1.12's {@code EntityRenderer.getFOVModifier}, which mods call by reflection): the one
 * the modern game renderer builds the world's projection with ({@code GameRenderer.getFov}). Mods that draw with a projection of their own
 * (cloud layers, sky blocks: {@code gluPerspective(getFOVModifier(...), ...)}) then match the terrain. Before, the layer worked the FOV
 * out itself, without the modern renderer's smoothing over ticks, the FOV Effects setting and NeoForge's FOV event, so those drawings
 * zoomed apart from the world whenever the FOV changed (sprinting, a bow, speed).
 */
public final class LegacyFov {
    private LegacyFov() {}

    public static float degrees(float partialTicks, boolean useSetting) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var renderer = mc.gameRenderer;
        var camera = renderer == null ? null : renderer.getMainCamera();
        if (camera != null && camera.isInitialized()) {
            try {
                // a mod that draws a view of its own looks from another entity than the frame: what that one stands in counts, not the player's water
                var viewer = mc.getCameraEntity();
                if (viewer != null && viewer != camera.getEntity() && viewer.level() == mc.level) camera = LegacyViewCamera.at(viewer, partialTicks);
                return (float) renderer.getFov(camera, partialTicks, useSetting);
            } catch (RuntimeException ex) {
                // a renderer that cannot answer yet: the plain setting below
            }
        }
        return useSetting && mc.options != null ? mc.options.fov().get().floatValue() : 70.0F;
    }
}
