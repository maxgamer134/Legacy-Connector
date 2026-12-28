package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.glsl.FixedFunctionPrograms;
import org.kylebeep.legacyconnector.v1_16_5.client.FogMode1165;
import org.kylebeep.legacyconnector.v1_16_5.client.GlState1165;
import org.kylebeep.legacyconnector.v1_16_5.client.NoTexture1165;

/**
 * The removed shards a 1.16 mod sets on a render type builder (alpha, fog, diffuse lighting, shade model) and the shards 1.21.1 still has (texture,
 * lightmap, overlay) reach the state's fixed-function program as 1.16 drew them.
 */
class RenderTypeShards1165Test {
    @Test
    void removedShardsReachTheState() {
        RenderType.CompositeState.CompositeStateBuilder b = RenderType.CompositeState.builder();
        RenderTypes1165.ignore(b, RenderTypes1165.midwayAlpha());
        RenderTypes1165.ignore(b, RenderTypes1165.noFog());
        RenderTypes1165.ignore(b, RenderTypes1165.smoothShade());
        RenderType.CompositeState state = RenderTypes1165.composite(b, false);
        RenderTypes1165.Holder h = RenderTypes1165.holderForTest(state);
        assertNotNull(h);
        assertEquals(0.5F, h.cutoff);
        assertEquals(RenderTypes1165.noFog(), h.fog);
        assertFalse(h.flat, "smooth shading set");

        RenderType.CompositeState.CompositeStateBuilder lit = RenderType.CompositeState.builder();
        RenderTypes1165.ignore(lit, RenderTypes1165.diffuseLighting());
        RenderTypes1165.ignore(lit, RenderTypes1165.flatShade());
        RenderType.CompositeState dark = RenderTypes1165.composite(lit.setLightmapState(RenderStateShard.NO_LIGHTMAP), false);
        assertTrue(RenderTypes1165.holderForTest(dark).diffuse);
        assertTrue(RenderTypes1165.holderForTest(dark).flat);
        assertFalse(RenderTypes1165.switchOn(dark, "lightmapState"), "the private lightmap shard is read");
        assertTrue(RenderTypes1165.switchOn(RenderTypes1165.composite(RenderType.CompositeState.builder().setLightmapState(RenderStateShard.LIGHTMAP), false),
                "lightmapState"));
        assertTrue(RenderTypes1165.switchOn(RenderTypes1165.composite(RenderType.CompositeState.builder().setOverlayState(RenderStateShard.OVERLAY), false),
                "overlayState"));
        assertFalse(RenderTypes1165.switchOn(RenderTypes1165.composite(RenderType.CompositeState.builder(), false), "overlayState"));
    }

    @Test
    void unsetShardsAre116sDefaults() {
        RenderTypes1165.Holder p = RenderTypes1165.holderForTest(RenderTypes1165.composite(RenderType.CompositeState.builder(), false));
        assertEquals(0.0F, p.cutoff, "1.16's default NO_ALPHA: no alpha test");
        assertNull(p.fog, "1.16's default FOG");
        assertFalse(p.diffuse, "1.16's default NO_DIFFUSE_LIGHTING");
        assertTrue(p.flat, "1.16's default FLAT_SHADE: a state that set no shade model drew flat");
    }

    @Test
    void noTextureDisablesTexturing() {
        assertFalse(RenderTypes1165.textured(RenderTypes1165.composite(RenderType.CompositeState.builder(), false)), "the builder's NO_TEXTURE");
        assertFalse(RenderTypes1165.textured(RenderTypes1165.composite(RenderType.CompositeState.builder().setTextureState(NoTexture1165.noTexture()), false)));
        assertTrue(RenderTypes1165.textured(RenderTypes1165.composite(RenderType.CompositeState.builder()
                .setTextureState(new RenderStateShard.TextureStateShard(Identifier.withDefaultNamespace("textures/misc/white.png"), false, false)), false)));
    }

    @Test
    void fogFollowsTheShardAndTheGlEquation() {
        int linear = FogMode1165.LINEAR.value;
        assertEquals(FixedFunctionPrograms.FOG_NONE, RenderTypes1165.fogMode(RenderTypes1165.noFog(), 0.0F, GlState1165.GL_EXP));
        assertEquals(FixedFunctionPrograms.FOG_NONE, RenderTypes1165.fogMode(null, Float.MAX_VALUE, linear), "fog switched off (disableFog)");
        assertEquals(FixedFunctionPrograms.FOG_FRAME, RenderTypes1165.fogMode(null, 10.0F, linear), "the frame's fog");
        assertEquals(FixedFunctionPrograms.FOG_FRAME, RenderTypes1165.fogMode(RenderTypes1165.blackFog(), 10.0F, linear), "black fog: the frame's in black");
        assertEquals(FixedFunctionPrograms.FOG_EXP, RenderTypes1165.fogMode(RenderTypes1165.fog(), 0.0F, GlState1165.GL_EXP));
        assertEquals(FixedFunctionPrograms.FOG_EXP2, RenderTypes1165.fogMode(null, 0.0F, GlState1165.GL_EXP2));
    }
}
