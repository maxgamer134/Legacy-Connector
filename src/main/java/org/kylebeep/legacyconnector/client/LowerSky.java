package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.kylebeep.legacyconnector.compat.IrisState;

/**
 * The lower half of the sky of 1.7.10 and 1.12.2: a plane at the horizon's height, seen from above. A world whose provider answers false to
 * {@code isSkyColored()} (floating islands) had it in the colour of the sky, so there is sky below the islands too; the modern game has no such
 * plane and shows the fog colour there. Drawn from NeoForge's event after the sky, so it needs nothing of the sky renderer itself. Under a shader pack
 * the pack draws the whole sky, and this is left out.
 */
public final class LowerSky {
    private static final int CELL = 64, REACH = 384;

    private LowerSky() {}

    public static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        var camera = e.getCamera();
        if (level == null || Boolean.TRUE.equals(IrisState.shaderPackInUse())) return;
        // where the game draws no sky either
        FogType in = camera.getFluidInCamera();
        if (in == FogType.POWDER_SNOW || in == FogType.LAVA) return;
        if (camera.entity() instanceof LivingEntity l && (l.hasEffect(MobEffects.BLINDNESS) || l.hasEffect(MobEffects.DARKNESS))) return;
        var at = camera.position();
        if (level.effects().isFoggyAt(Mth.floor(at.x), Mth.floor(at.z)) || mc.gui.getBossOverlay().shouldCreateWorldFog()) return;
        float below = (float) (at.y - level.getLevelData().getHorizonHeight(level));
        if (below <= 0) return;

        var colour = level.getSkyColor(at, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionShader);
        RenderSystem.setShaderColor((float) colour.x, (float) colour.y, (float) colour.z, 1.0F);
        try {
            // in cells, because the shader takes the fog from the distance of each corner
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            for (int x = -REACH; x < REACH; x += CELL) {
                for (int z = -REACH; z < REACH; z += CELL) {
                    buffer.addVertex(x, -below, z);
                    buffer.addVertex(x, -below, z + CELL);
                    buffer.addVertex(x + CELL, -below, z + CELL);
                    buffer.addVertex(x + CELL, -below, z);
                }
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
