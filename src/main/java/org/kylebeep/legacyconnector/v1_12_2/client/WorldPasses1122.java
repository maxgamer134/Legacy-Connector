package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.Frustum;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The world passes of {@code RenderGlobal} for mods whose mixins draw in them ({@code renderBlockLayer}, {@code renderEntities}): the mixin is on
 * the shim class, and the game's own renderer never calls that. For such mods (only then) the shim's methods, which draw nothing themselves, run
 * once a frame each at the place 1.12.2 called them, with the origin and the GL state of that pass (Moving Elevators' cabin was invisible under way).
 */
final class WorldPasses1122 {
    private static final int MAX_FAILURES = 10;
    private static int failures;

    private WorldPasses1122() {}

    /** The 1.12.2 block layer the modern stage ends, or null. */
    static BlockRenderLayer layerOf(Stage stage) {
        if (stage == Stage.AFTER_SOLID_BLOCKS) return BlockRenderLayer.SOLID;
        if (stage == Stage.AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS) return BlockRenderLayer.CUTOUT_MIPPED;
        if (stage == Stage.AFTER_CUTOUT_BLOCKS) return BlockRenderLayer.CUTOUT;
        if (stage == Stage.AFTER_TRANSLUCENT_BLOCKS) return BlockRenderLayer.TRANSLUCENT;
        return null;
    }

    static void onStage(RenderLevelStageEvent e) {
        if (failures >= MAX_FAILURES || !MixedViews1122.isMixed(RenderGlobal.class)) return;
        BlockRenderLayer layer = layerOf(e.getStage());
        boolean entities = e.getStage() == Stage.AFTER_BLOCK_ENTITIES;
        if (layer == null && !entities) return;
        var view = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getRenderViewEntity();
        if (view == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        // the modern renderer has drawn these passes, whoever's level render this stage belongs to
        org.kylebeep.legacyconnector.client.SecondWorldView.inGameWorld(() -> ClientEvents1122.inWorldFrame(e, partial, origin -> {
            try {
                if (layer != null) drawLayer(layer, view, partial);
                if (entities) drawEntities(0, view, origin, partial);
                // 1.12.2 went through the entities a second time after the translucent layer
                if (layer == BlockRenderLayer.TRANSLUCENT) drawEntities(1, view, origin, partial);
                failures = 0;
            } catch (RuntimeException | LinkageError ex) {
                failures++;
                RenderErrors1122.report("in a mod's part of RenderGlobal (" + (layer == null ? "entities" : layer) + ")", ex);
            }
        }));
    }

    private static void drawLayer(BlockRenderLayer layer, Entity view, float partial) {
        boolean translucent = layer == BlockRenderLayer.TRANSLUCENT;
        RenderHelper.disableStandardItemLighting();
        TextureManager.mcc$instance().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.shadeModel(7425); // GL_SMOOTH
        if (layer == BlockRenderLayer.SOLID) GlStateManager.disableAlpha();
        if (translucent) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.depthMask(false);
        }
        try {
            RenderGlobal.mcc$instance().renderBlockLayer(layer, partial, 0, view);
        } finally {
            Tessellator.mcc$reset(); // what a handler that threw left half built
            GlStateManager.shadeModel(7424); // GL_FLAT
            if (layer == BlockRenderLayer.SOLID) GlStateManager.enableAlpha();
            if (translucent) {
                GlStateManager.depthMask(true);
                GlStateManager.disableBlend();
            }
        }
    }

    private static void drawEntities(int pass, Entity view, net.minecraft.world.phys.Vec3 origin, float partial) {
        RenderHelper.enableStandardItemLighting();
        ForgeHooksClient.setRenderPass(pass);
        try {
            var camera = new Frustum();
            camera.setPosition(origin.x, origin.y, origin.z);
            RenderGlobal.mcc$instance().renderEntities(view, camera, partial);
        } finally {
            ForgeHooksClient.setRenderPass(-1);
            Tessellator.mcc$reset();
            RenderHelper.disableStandardItemLighting();
        }
    }
}
