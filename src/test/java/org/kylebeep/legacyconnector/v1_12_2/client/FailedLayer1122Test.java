package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A 1.12.2 layer that throws: the layers after it are drawn on the mob, not beside it, and can begin their own draws. */
class FailedLayer1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    @AfterEach
    void nothingIsLeft() {
        Tessellator.mcc$reset();
        Tessellator.getInstance().getBuffer().setTranslation(0, 0, 0);
        RenderContext.resetState();
    }

    private final PoseStack pose = new PoseStack();
    private final List<String> seen = new ArrayList<>();

    private final class Layer implements LayerRenderer<EntityLivingBase> {
        private final boolean fails;

        Layer(boolean fails) {
            this.fails = fails;
        }

        @Override
        public void doRenderLayer(EntityLivingBase entity, float swing, float amount, float partial, float age, float yaw, float pitch, float scale) {
            var buffer = Tessellator.getInstance().getBuffer();
            seen.add(buffer.xOffset + " " + buffer.yOffset + " " + buffer.zOffset + " " + buffer.isDrawing + pose.last().pose() + RenderContext.tracked(0x0B72));
            if (!fails) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(1, 2, 3);
            GlStateManager.depthMask(false);
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
            buffer.setTranslation(-120, 64, 300);
            throw new IllegalStateException("the layer");
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }

    private final class Renderer extends RenderLivingBase<EntityLivingBase> {
        Renderer() {
            super(null, null, 0);
            for (boolean fails : new boolean[] {false, true, false}) layerRenderers.add(new Layer(fails));
        }

        @Override
        public boolean setBrightness(EntityLivingBase entity, float partialTicks, boolean combineTextures) {
            return false;
        }

        @Override
        public ResourceLocation getEntityTexture(EntityLivingBase entity) {
            return null;
        }

        void layers() {
            renderLayers(null, 0, 0, 0, 0, 0, 0, 0.0625F);
        }
    }

    @Test
    void theLayersAfterAFailedOneAreDrawnOnTheMob() {
        RenderContext.beginWorld(pose, type -> null, 0, OverlayTexture.NO_OVERLAY);
        try {
            new Renderer().layers();
        } finally {
            RenderContext.end();
        }
        assertEquals(3, seen.size());
        assertEquals(seen.get(0), seen.get(1));
        assertEquals(seen.get(1), seen.get(2));
    }
}
