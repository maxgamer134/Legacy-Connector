package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.client.renderer.RenderType;
import org.junit.jupiter.api.Test;

/** The alpha and fog shards a 1.16 mod sets on a render type builder reach the state it makes (the shader choice and the fog around its draws). */
class RenderTypeShards1165Test {
    @Test
    void alphaAndFogShardsReachTheState() {
        RenderType.CompositeState.CompositeStateBuilder b = RenderType.CompositeState.builder();
        RenderTypes1165.ignore(b, RenderTypes1165.midwayAlpha());
        RenderTypes1165.ignore(b, RenderTypes1165.noFog());
        RenderTypes1165.ignore(b, RenderTypes1165.flatShade());
        RenderType.CompositeState state = RenderTypes1165.composite(b, false);
        RenderTypes1165.Holder h = RenderTypes1165.holderForTest(state);
        assertNotNull(h);
        assertEquals(0.5F, h.cutoff);
        assertEquals(RenderTypes1165.noFog(), h.fog);

        RenderType.CompositeState.CompositeStateBuilder lit = RenderType.CompositeState.builder();
        RenderTypes1165.ignore(lit, RenderTypes1165.diffuseLighting());
        RenderType.CompositeState dark = RenderTypes1165.composite(lit.setLightmapState(net.minecraft.client.renderer.RenderStateShard.NO_LIGHTMAP), false);
        assertEquals(true, RenderTypes1165.holderForTest(dark).diffuse);
        assertEquals(false, RenderTypes1165.lightmapOn(dark), "the private lightmap shard is read");
        assertEquals(true, RenderTypes1165.lightmapOn(RenderTypes1165.composite(RenderType.CompositeState.builder()
                .setLightmapState(net.minecraft.client.renderer.RenderStateShard.LIGHTMAP), false)));

        RenderType.CompositeState.CompositeStateBuilder plain = RenderType.CompositeState.builder();
        RenderTypes1165.Holder p = RenderTypes1165.holderForTest(RenderTypes1165.composite(plain, false));
        assertEquals(0.0F, p.cutoff, "no alpha shard: 1.16's default was no alpha test");
        assertNull(p.fog);
    }
}
