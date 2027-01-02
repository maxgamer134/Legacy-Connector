package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.shaders.BlendMode;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.Reader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.GsonHelper;

/**
 * The blend state of a 1.20.1 mod's core shader. 1.20.1's {@code ShaderInstance} read the {@code "blend"} object of its definition and applied it
 * every time the shader was bound ({@code apply}); 1.21.1 reads no blend entry. The loader copies a 1.20.1 definition's entry to {@link #KEY}
 * ({@code Shaders1201}); the shader reads it when made and applies it on bind ({@code ShaderInstanceBlend1201Mixin}). A definition without an entry
 * meant "no blending" in 1.17 to 1.20.1 ({@code parseBlendNode(null)} is {@code new BlendMode()}) and gets an empty one there. Native shaders have no
 * such key and are untouched.
 *
 * <p>1.20.1 (and 1.19.2) applied a shader's blend through {@code BlendMode.apply}, which does nothing when the mode equals the last one applied and
 * records a new last mode only when the opacity changes. Every vanilla core shader of those versions declared the same mode (add, srcalpha,
 * 1-srcalpha), so a mod shader declaring that mode too changed nothing on bind and the blend function its caller had set stayed (the GUI
 * vignette's zero/one-minus-src-colour, for one). {@link #bind} keeps that cache: a native shader's bind counts as that vanilla mode.</p>
 *
 * <p>One deliberate difference from 1.20.1: there a vanilla shader's bind after a mod shader with another mode applied the vanilla mode (or
 * switched blending on after an opaque one). Here a native shader leaves blending to its render type and only updates the cache; blending a mod
 * shader switched off on bind is switched on again for it when it was on before and nobody has set it since ({@link #asked}).</p>
 *
 * <p>1.20.1's screen effects ({@code EffectInstance}: outlines, post effects) applied their blend through the same {@code BlendMode.apply} and so shared that
 * last mode with the core shaders. 1.21.1's effects keep one of their own; {@link #effect} joins the two.</p>
 */
public final class Blend1201 {
    /** The definition key the loader copies a 1.20.1 core shader's blend object to (same as {@code Shaders1201.BLEND_KEY}). */
    public static final String KEY = "legacyconnector:blend_1201";
    private static final int ADD = 32774, ONE = 1, ZERO = 0;

    private Blend1201() {}

    /** The blend entry of every 1.20.1 and 1.19.2 vanilla core shader: add, srcalpha, 1-srcalpha. */
    public static final Mode VANILLA = new Mode(false, false, 770, 771, ONE, ZERO, ADD);

    /** {@code new BlendMode()}: no blending. What a core shader without a blend entry had. */
    static final Mode OPAQUE = new Mode(true, false, ONE, ZERO, ONE, ZERO, ADD);

    /** 1.20.1's {@code BlendMode.lastApplied}. Render thread. */
    private static Mode lastApplied = VANILLA;

    /**
     * A shader was bound ({@code ShaderInstance.apply}): {@code mode} is its 1.20.1 blend entry, or null for a native shader (the vanilla mode,
     * cache only). Applies the mode as 1.20.1's cached {@code BlendMode.apply} would have. Render thread.
     */
    public static void bind(Mode mode) {
        Mode m = mode != null ? mode : VANILLA;
        // a native shader in between counted as one that had switched blending on again in 1.20.1; here it left that to its render type
        if (offByEffect && mode != null && !m.opaque() && lastApplied != null && !lastApplied.opaque()) setBlend(true);
        if (m.equals(lastApplied)) return;
        boolean opacityChanged = lastApplied == null || m.opaque() != lastApplied.opaque();
        if (opacityChanged) lastApplied = m;
        if (mode != null) moved = true;
        if (mode == null) {
            if (switchedOff) setBlend(true);
            return;
        }
        if (opacityChanged && m.opaque()) {
            boolean wasOn = asked;
            setBlend(false);
            switchedOff = wasOn;
            return;
        }
        if (opacityChanged) setBlend(true);
        gl.equation(m.func());
        if (m.separate()) gl.funcSeparate(m.srcColor(), m.dstColor(), m.srcAlpha(), m.dstAlpha());
        else gl.func(m.srcColor(), m.dstColor());
    }

    /**
     * A 1.20.1 mod's own {@code BlendMode.apply()}: there it used the same last mode as the shaders' binds, and a mod resets that mode with it before
     * and after its own draws. 1.21.1's {@code BlendMode} keeps a last mode of its own, which the binds here do not see. Render thread.
     */
    public static void apply(BlendMode mode) {
        Mode m = of(mode);
        if (m == null) mode.apply();
        else bind(m);
    }

    /** Whether a mod shader's bind changed the blending since the last effect, and whether an effect without blending switched it off and nobody set it since. */
    private static boolean moved, offByEffect, inEffect;

    /** A screen effect applies its blend mode ({@code EffectInstanceBlend1201Mixin}). Render thread. */
    public static void effect(BlendMode mode, Runnable apply) {
        effect(of(mode), () -> {
            if ((Object) mode instanceof Values v) v.legacyconnector$forgetLast1201();
        }, apply);
    }

    /**
     * {@code apply} is the game's own ({@code BlendMode.apply}), which skips a mode equal to the last effect's: after a mod shader changed the blending, {@code forget} makes it apply
     * the mode whole. The next mod shader then finds the effect's mode as the last one, as in 1.20.1.
     */
    static void effect(Mode m, Runnable forget, Runnable apply) {
        if (moved) forget.run();
        moved = false;
        inEffect = true;
        try {
            apply.run();
        } finally {
            inEffect = false;
        }
        if (m != null && (lastApplied == null || m.opaque() != lastApplied.opaque())) lastApplied = m;
    }

    /** Whether blending was last switched on by a caller (not by a bind here), and whether a bind here switched it off since. Render thread. */
    private static boolean asked, switchedOff;
    private static boolean own;

    /** {@code RenderSystem.enableBlend} or {@code disableBlend} was called ({@code RenderSystemBlendAsked1201Mixin}). */
    public static void asked(boolean on) {
        if (own) return;
        asked = on;
        switchedOff = false;
        offByEffect = inEffect && !on;
    }

    private static void setBlend(boolean on) {
        switchedOff = offByEffect = false;
        own = true;
        try {
            gl.blend(on);
        } finally {
            own = false;
        }
    }

    /** The GL calls of a bind (replaced in tests, which have no render thread). */
    interface Gl {
        void blend(boolean on);

        void equation(int func);

        void func(int src, int dst);

        void funcSeparate(int srcColor, int dstColor, int srcAlpha, int dstAlpha);
    }

    private static final Gl GAME = new Gl() {
        @Override
        public void blend(boolean on) {
            if (on) RenderSystem.enableBlend();
            else RenderSystem.disableBlend();
        }

        @Override
        public void equation(int func) {
            RenderSystem.blendEquation(func);
        }

        @Override
        public void func(int src, int dst) {
            RenderSystem.blendFunc(src, dst);
        }

        @Override
        public void funcSeparate(int srcColor, int dstColor, int srcAlpha, int dstAlpha) {
            RenderSystem.blendFuncSeparate(srcColor, dstColor, srcAlpha, dstAlpha);
        }
    };

    static Gl gl = GAME;

    /** One modern {@link BlendMode} per mode, and back: a mod reads a shader's mode and may hand the same object back as the last one applied. */
    private static final java.util.Map<Mode, BlendMode> AS_BLEND_MODE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<BlendMode, Mode> FROM_BLEND_MODE = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * 1.20.1's {@code ShaderInstance.blend} (the field 1.21.1 dropped): the shader's 1.20.1 blend entry, or the vanilla mode every 1.20.1 core shader
     * declared for a shader without one.
     */
    public static BlendMode shaderBlend(net.minecraft.client.renderer.ShaderInstance shader) {
        Mode m = shader instanceof Holder h ? h.legacyconnector$blend1201() : null;
        return asBlendMode(m != null ? m : VANILLA);
    }

    static BlendMode asBlendMode(Mode mode) {
        return AS_BLEND_MODE.computeIfAbsent(mode, k -> {
            BlendMode b = k.toBlendMode();
            FROM_BLEND_MODE.put(b, k);
            return b;
        });
    }

    /**
     * A write of 1.20.1's {@code BlendMode.lastApplied}: a mod that marks a shader's mode as applied (so the shader's next bind keeps the blend it set
     * itself). Null leaves no known last mode, so the next bind applies its mode. Render thread.
     */
    public static void setLastApplied(BlendMode mode) {
        lastApplied = of(mode);
    }

    /** What {@code BlendMode} holds as a {@link Mode}, or null when it cannot be told. */
    private static Mode of(BlendMode mode) {
        if (mode == null) return null;
        Mode known = FROM_BLEND_MODE.get(mode);
        if (known != null) return known;
        if (mode.isOpaque()) return OPAQUE;
        return (Object) mode instanceof Values v ? v.legacyconnector$mode1201() : null;
    }

    /** The cached last mode, for tests. */
    static Mode lastApplied() {
        return lastApplied;
    }

    static void resetForTest() {
        lastApplied = VANILLA;
        asked = switchedOff = moved = offByEffect = false;
        gl = GAME;
    }

    /** Implemented by {@code BlendMode} (mixin): its values, and the last mode of the effects forgotten, so that the next one is applied whole. */
    public interface Values {
        Mode legacyconnector$mode1201();

        void legacyconnector$forgetLast1201();
    }

    /** Implemented by ShaderInstance (mixin): the 1.20.1 blend state of the shader, or null for one without. */
    public interface Holder {
        Mode legacyconnector$blend1201();
    }

    /** A blend state as 1.20.1's {@code BlendMode} held it. */
    public record Mode(boolean opaque, boolean separate, int srcColor, int dstColor, int srcAlpha, int dstAlpha, int func) {
        /** 1.20.1's {@code BlendMode.apply} without its cache. Render thread. */
        public void apply() {
            if (opaque) {
                RenderSystem.disableBlend();
                return;
            }
            RenderSystem.enableBlend();
            RenderSystem.blendEquation(func);
            if (separate) RenderSystem.blendFuncSeparate(srcColor, dstColor, srcAlpha, dstAlpha);
            else RenderSystem.blendFunc(srcColor, dstColor);
        }

        /** The same state as a modern {@link BlendMode} (what the 1.20.1 accessor {@code ShaderInstance.blend} answers). */
        public BlendMode toBlendMode() {
            if (opaque) return new BlendMode();
            return separate ? new BlendMode(srcColor, dstColor, srcAlpha, dstAlpha, func) : new BlendMode(srcColor, dstColor, func);
        }
    }

    /** The 1.20.1 blend state of the core shader {@code name} as its definition lists it under {@link #KEY}, or null. */
    public static Mode read(ResourceProvider provider, ResourceLocation name) {
        ResourceLocation definition = ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "shaders/core/" + name.getPath() + ".json");
        try (Reader reader = provider.openAsReader(definition)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return null;
            JsonElement blend = root.getAsJsonObject().get(KEY);
            return blend != null && blend.isJsonObject() ? parse(blend.getAsJsonObject()) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** 1.20.1's {@code ShaderInstance.parseBlendNode}: the defaults (add, one, zero) mean no blending. */
    static Mode parse(JsonObject json) {
        int func = ADD, srcColor = ONE, dstColor = ZERO, srcAlpha = ONE, dstAlpha = ZERO;
        boolean opaque = true, separate = false;
        if (GsonHelper.isStringValue(json, "func")) {
            func = BlendMode.stringToBlendFunc(json.get("func").getAsString());
            if (func != ADD) opaque = false;
        }
        if (GsonHelper.isStringValue(json, "srcrgb")) {
            srcColor = BlendMode.stringToBlendFactor(json.get("srcrgb").getAsString());
            if (srcColor != ONE) opaque = false;
        }
        if (GsonHelper.isStringValue(json, "dstrgb")) {
            dstColor = BlendMode.stringToBlendFactor(json.get("dstrgb").getAsString());
            if (dstColor != ZERO) opaque = false;
        }
        if (GsonHelper.isStringValue(json, "srcalpha")) {
            srcAlpha = BlendMode.stringToBlendFactor(json.get("srcalpha").getAsString());
            if (srcAlpha != ONE) opaque = false;
            separate = true;
        }
        if (GsonHelper.isStringValue(json, "dstalpha")) {
            dstAlpha = BlendMode.stringToBlendFactor(json.get("dstalpha").getAsString());
            if (dstAlpha != ZERO) opaque = false;
            separate = true;
        }
        return opaque ? OPAQUE : new Mode(false, separate, srcColor, dstColor, srcAlpha, dstAlpha, func);
    }
}
