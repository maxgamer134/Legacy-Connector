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
        assertEquals(Blend1201.OPAQUE, Blend1201.lastApplied());
        Blend1201.setLastApplied(null);
        assertEquals(null, Blend1201.lastApplied());
        Blend1201.resetForTest();
    }

    /** What the binds send to GL. Blending itself also goes through {@code asked}, as the RenderSystem mixin does in the game. */
    private static java.util.List<String> record() {
        Blend1201.resetForTest();
        java.util.List<String> sent = new java.util.ArrayList<>();
        Blend1201.gl = new Blend1201.Gl() {
            @Override public void blend(boolean on) { Blend1201.asked(on); sent.add(on ? "on" : "off"); }
            @Override public void equation(int func) {}
            @Override public void func(int src, int dst) { sent.add(src + "," + dst); }
            @Override public void funcSeparate(int a, int b, int c, int d) { sent.add(a + "," + b + "," + c + "," + d); }
        };
        return sent;
    }

    /**
     * A full-screen pass without a blend entry, then one that adds to the picture: 1.20.1 switched blending off for the first and on for the second.
     * Left out, the second replaces the whole picture by what it wanted to add.
     */
    @Test
    void anAddingPassAfterPassesWithoutABlendEntryBlends() {
        java.util.List<String> sent = record();
        try {
            Blend1201.Mode add = parse("{\"srcrgb\":\"one\",\"dstrgb\":\"one\",\"srcalpha\":\"zero\",\"dstalpha\":\"one\"}");
            Blend1201.asked(false); // a render type's end
            Blend1201.bind(parse("{}"));
            Blend1201.bind(parse("{}"));
            Blend1201.bind(add);
            assertEquals(java.util.List.of("off", "on", "1,1,0,1"), sent);
        } finally {
            Blend1201.resetForTest();
        }
    }

    /** A mod's own {@code BlendMode.apply()} and the shaders' binds share the last mode, as in 1.20.1. */
    @Test
    void aModsOwnApplyCountsForTheNextBind() {
        java.util.List<String> sent = record();
        try {
            Blend1201.Mode add = parse("{\"srcrgb\":\"one\",\"dstrgb\":\"one\"}");
            Blend1201.bind(add);
            assertEquals(java.util.List.of("1,1"), sent); // the vanilla mode was not opaque either
            Blend1201.apply(new com.mojang.blaze3d.shaders.BlendMode());
            Blend1201.bind(add);
            assertEquals(java.util.List.of("1,1", "off", "on", "1,1"), sent);
        } finally {
            Blend1201.resetForTest();
        }
    }

    /** A native shader after a mod shader without blending finds blending as its caller left it, and as a render type set it in between. */
    @Test
    void aNativeShaderGetsItsCallersBlendingBack() {
        java.util.List<String> sent = record();
        try {
            Blend1201.asked(true);
            Blend1201.bind(parse("{}"));
            Blend1201.bind(null);
            assertEquals(java.util.List.of("off", "on"), sent);
            sent.clear();
            Blend1201.asked(true);
            Blend1201.bind(parse("{}"));
            Blend1201.asked(false); // a solid render type
            Blend1201.bind(null);
            assertEquals(java.util.List.of("off"), sent);
            sent.clear();
            Blend1201.asked(false);
            Blend1201.bind(parse("{}"));
            Blend1201.bind(null);
            assertEquals(java.util.List.of("off"), sent);
        } finally {
            Blend1201.resetForTest();
        }
    }

    /** An effect as the game applies it: {@code skipped} when its mode equals the last effect's and nobody made the game forget that one. */
    private static String effect(Blend1201.Mode m, boolean skipped) {
        boolean[] forgotten = {false};
        StringBuilder did = new StringBuilder();
        Blend1201.effect(m, () -> forgotten[0] = true, () -> {
            if (skipped && !forgotten[0]) return;
            did.append(m.opaque() ? "off" : "on");
            Blend1201.asked(!m.opaque());
        });
        return did.toString();
    }

    private static final String ADDING = "{\"srcrgb\":\"one\",\"dstrgb\":\"one\"}";

    /** 1.20.1 had one last mode for effects and core shaders: an adding shader after an effect without blending switches it on again. */
    @Test
    void anAddingShaderAfterAnEffectWithoutBlending() {
        java.util.List<String> sent = record();
        try {
            Blend1201.asked(true);
            assertEquals("off", effect(parse("{}"), false));
            Blend1201.bind(parse(ADDING));
            assertTrue(sent.contains("on"), sent.toString());
            sent.clear();
            assertEquals("off", effect(parse("{}"), true), "the same effect again: the shader in between switched blending on");
            Blend1201.bind(null); // a native shader, whose render type sets no blending
            assertEquals(java.util.List.of(), sent, "left to its render type");
            Blend1201.bind(parse(ADDING));
            assertTrue(sent.contains("on"), sent.toString());
        } finally {
            Blend1201.resetForTest();
        }
    }

    /** The other way round: an effect that blends counts as the last mode, so the solid shader bound before it switches blending off again. */
    @Test
    void aSolidShaderAfterAnEffectThatBlends() {
        java.util.List<String> sent = record();
        try {
            Blend1201.bind(parse("{}"));
            assertEquals(java.util.List.of("off"), sent);
            sent.clear();
            assertEquals("on", effect(parse(ADDING), false));
            Blend1201.bind(parse("{}"));
            assertEquals(java.util.List.of("off"), sent);
        } finally {
            Blend1201.resetForTest();
        }
    }

    /** Without a mod's shader in between, the game's own effects skip and apply as they always do, and blending somebody set since stays. */
    @Test
    void effectsAmongThemselvesAreTheGamesOwn() {
        java.util.List<String> sent = record();
        try {
            assertEquals("off", effect(parse("{}"), false));
            assertEquals("", effect(parse("{}"), true));
            Blend1201.bind(null);
            assertEquals("", effect(parse("{}"), true));
            assertEquals(java.util.List.of(), sent);
            effect(parse("{}"), false);
            Blend1201.bind(null);
            Blend1201.asked(false); // a solid render type
            Blend1201.bind(Blend1201.VANILLA);
            assertEquals(java.util.List.of(), sent, "the caller's own choice stays");
        } finally {
            Blend1201.resetForTest();
        }
    }
}
