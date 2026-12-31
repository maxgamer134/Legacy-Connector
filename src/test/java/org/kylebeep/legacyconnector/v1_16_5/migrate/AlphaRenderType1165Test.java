package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.16's {@code RenderType.dragonExplosionAlpha(texture, cutoff)}, value by value as its bytecode builds it (func_239264_a_). */
class AlphaRenderType1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath("test", "textures/entity/skin.png");

    @Test
    void asThe116GameBuiltIt() {
        RenderType type = RenderTypes1165.dragonExplosionAlpha(SKIN, 0.5F);
        assertSame(DefaultVertexFormat.NEW_ENTITY, type.format());
        assertSame(VertexFormat.Mode.QUADS, type.mode());
        assertEquals(256, type.bufferSize());
        assertTrue(type.toString().contains("entity_alpha"), type.toString());
        assertTrue(type.outline().isPresent(), "a glowing entity gets its outline");
        RenderType.CompositeState state = ClientCalls1165.renderTypeState(type);
        RenderTypes1165.Holder h = RenderTypes1165.holderForTest(state);
        assertNotNull(h, "drawn as the fixed-function pipeline drew it");
        assertEquals(0.5F, h.cutoff);
        assertFalse(h.diffuse, "no light by the normals");
        assertTrue(h.flat);
        assertTrue(RenderTypes1165.textured(state));
        assertFalse(RenderTypes1165.switchOn(state, "lightmapState"), "no lightmap");
        assertFalse(RenderTypes1165.switchOn(state, "overlayState"), "no hurt overlay");
        assertTrue(state.toString().contains("test:textures/entity/skin.png"), state.toString());
    }

    @Test
    void withoutACutOffEveryPixelIsDrawn() {
        assertEquals(0.0F, RenderTypes1165.holderForTest(ClientCalls1165.renderTypeState(RenderTypes1165.dragonExplosionAlpha(SKIN, 0.0F))).cutoff);
    }

    /** 1.16's {@code RenderType.outline(texture, cull)} (func_239265_a_): the outline a glowing entity gets, with the culling asked for. */
    @Test
    void theOutlineKeepsItsCulling() {
        RenderType both = RenderType.outline(SKIN);
        RenderType open = RenderTypes1165.outline(SKIN, net.minecraft.client.renderer.RenderStateShard.NO_CULL);
        RenderType culled = RenderTypes1165.outline(SKIN, net.minecraft.client.renderer.RenderStateShard.CULL);
        assertSame(both, open, "the game's own");
        assertNotSame(open, culled);
        assertSame(culled, RenderTypes1165.outline(SKIN, net.minecraft.client.renderer.RenderStateShard.CULL));
        assertTrue(open.isOutline() && culled.isOutline());
        assertTrue(ClientCalls1165.renderTypeState(culled).toString().contains("test:textures/entity/skin.png"));
    }

    @Test
    void oneTypeForEachTextureAndCutOffAndNoEndlessList() {
        RenderType half = RenderTypes1165.dragonExplosionAlpha(SKIN, 0.5F);
        assertSame(half, RenderTypes1165.dragonExplosionAlpha(SKIN, 0.5F));
        assertNotSame(half, RenderTypes1165.dragonExplosionAlpha(SKIN, 0.25F));
        assertNotEquals(half, RenderTypes1165.dragonExplosionAlpha(ResourceLocation.fromNamespaceAndPath("test", "other.png"), 0.5F));
        for (int i = 0; i < RenderTypes1165.ALPHA_TYPES_KEPT; i++) RenderTypes1165.dragonExplosionAlpha(SKIN, 1.0F + i);
        assertNotSame(half, RenderTypes1165.dragonExplosionAlpha(SKIN, 0.5F), "the oldest are forgotten");
    }
}
