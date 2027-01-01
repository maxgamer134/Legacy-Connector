package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A lit particle that is one see-through quad writes no depth: soft smoke cut squares out of the smoke behind it. Solid ones and models do write it. */
class SeeThroughParticle1710Test {
    private static final ResourceLocation SOFT = ResourceLocation.fromNamespaceAndPath("test", "textures/soft.png");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        RenderContext.resetState();
    }

    /** Whether each type drawn into carried glDepthMask(false). */
    private static List<Boolean> withoutDepth(int kind, ResourceLocation texture, boolean blend, float alpha, int quads) {
        List<Boolean> seen = new ArrayList<>();
        RenderContext.beginWorld(new PoseStack(), type -> {
            seen.add(type.toString().contains("legacy_depth_515_c15"));
            return new BufferBuilder(new ByteBufferBuilder(4096), type.mode(), type.format());
        }, 0xF000F0, OverlayTexture.NO_OVERLAY, kind);
        try {
            RenderContext.setBlend(blend);
            if (texture == null) RenderContext.setTexture2d(false);
            else RenderContext.bindTexture(texture);
            Tessellator t = Tessellator.mcc$get$instance();
            t.startDrawingQuads();
            t.setBrightness(0xF000F0);
            t.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha);
            for (int i = 0; i < quads; i++) {
                t.addVertexWithUV(0, 0, i, 0, 0);
                t.addVertexWithUV(1, 0, i, 1, 0);
                t.addVertexWithUV(1, 1, i, 1, 1);
                t.addVertexWithUV(0, 1, i, 0, 1);
            }
            t.draw();
            assertTrue(RenderContext.writesDepth(), "the next particle has the mask it had");
        } finally {
            RenderContext.end();
        }
        assertTrue(!seen.isEmpty(), "something is drawn");
        return seen.stream().distinct().toList();
    }

    @Test
    void oneSeeThroughQuadWritesNone() {
        assertEquals(List.of(true), withoutDepth(RenderContext.KIND_PARTICLES, SOFT, true, 1.0F, 1));
        assertEquals(List.of(true), withoutDepth(RenderContext.KIND_PARTICLES, null, true, 0.4F, 1));
        assertEquals(List.of(true), withoutDepth(RenderContext.KIND_PARTICLES, null, true, 254 / 255.0F, 1));
    }

    @Test
    void solidOnesAndModelsWriteIt() {
        assertEquals(List.of(false), withoutDepth(RenderContext.KIND_PARTICLES, null, true, 1.0F, 1));
        assertEquals(List.of(false), withoutDepth(RenderContext.KIND_PARTICLES, TextureAtlas.LOCATION_BLOCKS, true, 1.0F, 1));
        assertEquals(List.of(false), withoutDepth(RenderContext.KIND_PARTICLES, SOFT, false, 1.0F, 1));
        assertEquals(List.of(false), withoutDepth(RenderContext.KIND_PARTICLES, SOFT, true, 0.4F, 2));
    }

    @Test
    void whatIsNoParticleKeepsItsDepth() {
        assertEquals(List.of(false), withoutDepth(RenderContext.KIND_WORLD, SOFT, true, 0.4F, 1));
    }
}
