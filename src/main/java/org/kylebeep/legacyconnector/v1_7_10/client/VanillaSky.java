package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * {@code RenderGlobal.renderSky} of 1.7.10 and 1.12.2, for a mod's sky renderer that adds to the game's sky, or a block that shows the sky through a
 * stencil: the modern level renderer's sky at the legacy matrix of the current draw. The fog and the colour the caller had come back after it.
 */
public final class VanillaSky {
    private VanillaSky() {}

    public static void draw(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderSystem.isOnRenderThread() || mc.level == null || mc.levelRenderer == null) return;
        // outside the frame it is the sky of a view of the mod's own, seen from the render view entity as it stands now
        Camera camera = !org.kylebeep.legacyconnector.client.SecondWorldView.gameDraws() && mc.getCameraEntity() != null
                ? org.kylebeep.legacyconnector.client.LegacyViewCamera.at(mc.getCameraEntity(), partialTick) : mc.gameRenderer.getMainCamera();
        var at = camera.getPosition();
        boolean foggy = mc.level.effects().isFoggyAt(Mth.floor(at.x), Mth.floor(at.y)) || mc.gui.getBossOverlay().shouldCreateWorldFog();
        float distance = mc.gameRenderer.getRenderDistance();
        around(view -> {
            RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader); // renderSky draws the sky's disc with the one that is set
            mc.levelRenderer.renderSky(view, RenderSystem.getProjectionMatrix(), partialTick, camera, foggy,
                    () -> FogRenderer.setupFog(camera, FogRenderer.FogMode.FOG_SKY, distance, foggy, partialTick));
        });
    }

    private static Method endSky;

    public static void drawEnd() {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderSystem.isOnRenderThread() || mc.level == null || mc.levelRenderer == null) return;
        around(view -> {
            PoseStack pose = new PoseStack();
            pose.mulPose(view);
            try {
                endSky().invoke(mc.levelRenderer, pose);
            } catch (ReflectiveOperationException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").debug("The End's sky was not drawn", e);
            }
        });
    }

    static Method endSky() throws ReflectiveOperationException {
        if (endSky == null) {
            Method m = LevelRenderer.class.getDeclaredMethod("renderEndSky", PoseStack.class);
            m.setAccessible(true);
            endSky = m;
        }
        return endSky;
    }

    /** The game draws parts of its sky with the matrix it is given alone and parts with its modelview matrix on top: all of the view goes into the first. */
    private static void around(java.util.function.Consumer<Matrix4f> sky) {
        // what the caller drew before comes first, and the real state it had is known (the sky changes these)
        RenderContext.mcc$beforeGlChange(0x0B72); // GL_DEPTH_WRITEMASK
        RenderContext.mcc$beforeGlChange(3042); // GL_BLEND
        RenderContext.mcc$beforeGlChange(0x0BE1); // GL_BLEND_SRC
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());
        PoseStack pose = RenderContext.pose();
        if (pose != null) view.mul(pose.last().pose());
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor().clone(), color = RenderSystem.getShaderColor().clone();
        var shape = RenderSystem.getShaderFogShape();
        var shader = RenderSystem.getShader();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        try {
            sky.accept(view);
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            RenderSystem.setShaderFogShape(shape);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        }
    }
}
