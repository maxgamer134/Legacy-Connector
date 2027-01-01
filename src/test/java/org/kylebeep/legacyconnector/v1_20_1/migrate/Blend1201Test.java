package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** 1.20.1's parseBlendNode rules: the defaults mean no blending; srcalpha/dstalpha make the blend separate. */
class Blend1201Test {
    private static Blend1201.Mode parse(String json) {
        return Blend1201.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void alphaBlend() {
        Blend1201.Mode m = parse("{\"func\":\"add\",\"srcrgb\":\"srcalpha\",\"dstrgb\":\"1-srcalpha\"}");
        assertFalse(m.opaque());
        assertFalse(m.separate());
        assertEquals(770, m.srcColor()); // GL_SRC_ALPHA
        assertEquals(771, m.dstColor()); // GL_ONE_MINUS_SRC_ALPHA
        assertEquals(32774, m.func()); // GL_FUNC_ADD
    }

    @Test
    void separateAndDefaults() {
        Blend1201.Mode m = parse("{\"srcrgb\":\"one\",\"dstrgb\":\"one\",\"srcalpha\":\"zero\",\"dstalpha\":\"one\"}");
        assertFalse(m.opaque());
        assertTrue(m.separate());
        assertEquals(1, m.dstColor());
        assertTrue(parse("{}").opaque());
        assertTrue(parse("{\"func\":\"add\",\"srcrgb\":\"one\",\"dstrgb\":\"zero\"}").opaque());
    }

    /**
     * 1.20.1's vanilla core shaders all declared add/srcalpha/1-srcalpha, so binding a mod shader with that entry changed nothing (BlendMode's cache)
     * and the caller's blend function stayed. Binding it here must not touch GL state either (no render thread in a unit test: a GL call would throw).
     */
    @Test
    void theVanillaModeIsCachedAndBindingItIsANoOp() {
        Blend1201.resetForTest();
        Blend1201.Mode dark = parse("{\"func\":\"add\",\"srcrgb\":\"srcalpha\",\"dstrgb\":\"1-srcalpha\"}");
        assertEquals(Blend1201.VANILLA, dark);
        Blend1201.bind(dark);
        Blend1201.bind(null);
        Blend1201.bind(dark);
        assertEquals(Blend1201.VANILLA, Blend1201.lastApplied());
    }

    /**
     * A mod reads a shader's mode (1.20.1's ShaderInstance.blend) and writes it to BlendMode.lastApplied, so the shader's next bind keeps the blend the
     * mod set: the written mode becomes the cache, and that bind changes nothing (no GL call, which would throw here). An unknown mode clears the cache.
     */
    @Test
    void aModeMarkedAppliedByAModIsTheCache() {
        Blend1201.resetForTest();
        Blend1201.Mode alpha = parse("{\"func\":\"add\",\"srcrgb\":\"srcalpha\",\"dstrgb\":\"1-srcalpha\",\"srcalpha\":\"one\",\"dstalpha\":\"zero\"}");
        com.mojang.blaze3d.shaders.BlendMode asRead = Blend1201.asBlendMode(alpha);
        assertTrue(asRead == Blend1201.asBlendMode(alpha), "one object per mode");
        Blend1201.setLastApplied(asRead);
        assertEquals(alpha, Blend1201.lastApplied());
        Blend1201.bind(alpha);
        assertEquals(alpha, Blend1201.lastApplied());
        Blend1201.setLastApplied(new com.mojang.blaze3d.shaders.BlendMode());
        assertEquals(null, Blend1201.lastApplied());
        Blend1201.resetForTest();
    }
}
