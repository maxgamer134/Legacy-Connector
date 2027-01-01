package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.kylebeep.legacyconnector.compat.IrisFixedState;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.kylebeep.legacyconnector.core.glsl.FixedFunctionPrograms;

/**
 * The parts of GL 1.x fixed-function state the modern render types cannot express: the alpha test with any comparison and reference
 * (or none: the vanilla shaders always drop texels below 0.1 alpha, so a texture drawn with GL_ALPHA_TEST off and blending off lost its
 * transparent texels instead of drawing them opaque), and GL fog in the world (the vanilla shaders fog by the frame's fog whether legacy
 * code had GL_FOG on or not, and never with the legacy code's own glFog parameters).
 *
 * <p>A legacy render type keeps its own shader while the legacy state is one it already draws the same (the usual GL_GREATER 0.1 test,
 * GL_FOG on with the frame's fog): only a different state wraps the type with one of three fixed-function programs (one per vertex
 * format, {@link FixedFunctionPrograms}) that replace its shader while it draws. The wrappers are cached by type and state in a bounded table. Not used under an Iris
 * shader pack (the pack's own programs draw the world) or for sky geometry (its fog has its own types), and off with
 * {@code legacyconnector.render.fixedFunction=false}.
 *
 * <p>Projective texture coordinates (a texture matrix or generated q that makes the coordinates' w vary: a framebuffer projected back onto
 * the screen through glTexGen eye planes and the projection matrix) are divided per fragment by the textured programs, as GL does
 * ({@link TexProj}); divided per vertex, a primitive with a corner behind the eye (a sphere around the camera) sampled nonsense.
 */
final class LegacyFixedFunction {
    private LegacyFixedFunction() {}

    private static final boolean ENABLED = FixedFunctionPrograms.enabled();

    /** Fog modes of legacy_ff.fsh. */
    static final int FOG_NONE = FixedFunctionPrograms.FOG_NONE, FOG_FRAME = FixedFunctionPrograms.FOG_FRAME,
            FOG_FRAME_FADE = FixedFunctionPrograms.FOG_FRAME_FADE, FOG_LINEAR = FixedFunctionPrograms.FOG_LINEAR, FOG_EXP = FixedFunctionPrograms.FOG_EXP,
            FOG_EXP2 = FixedFunctionPrograms.FOG_EXP2;

    /** What the base type's own shader does: its vertex format, lighting, its fog and its alpha cutoff. */
    enum Kind {
        /** The vanilla entity shaders (cutout, translucent): lit, lightmapped, overlaid, frame fog, texels below 0.1 alpha dropped. */
        LIT(DefaultVertexFormat.NEW_ENTITY, true, FOG_FRAME, true),
        /** The armour cutout shader: as {@link #LIT}, without the overlay (hurt red). */
        ARMOR(DefaultVertexFormat.NEW_ENTITY, true, FOG_FRAME, true),
        /** The eyes shader: unlit, fading to nothing in the fog. */
        EYES(DefaultVertexFormat.NEW_ENTITY, true, FOG_FRAME_FADE, true),
        /** position_tex_color: no fog, fragments below 0.1 alpha dropped. */
        TEX(DefaultVertexFormat.POSITION_TEX_COLOR, true, FOG_NONE, true),
        /** position_color: no fog, only fully transparent fragments dropped. */
        COLOR(DefaultVertexFormat.POSITION_COLOR, false, FOG_NONE, false),
        /** The lightning shader (untextured additive light): fading to nothing in the fog. */
        LIGHTNING(DefaultVertexFormat.POSITION_COLOR, false, FOG_FRAME_FADE, false);

        /** The vertex format of the program that stands in for the shader. */
        final VertexFormat format;
        final boolean textured;
        final int nativeFog;
        /** Whether the shader drops fragments below 0.1 alpha (the legacy GL_GREATER 0.1 default). */
        final boolean cutoff;

        Kind(VertexFormat format, boolean textured, int nativeFog, boolean cutoff) {
            this.format = format;
            this.textured = textured;
            this.nativeFog = nativeFog;
            this.cutoff = cutoff;
        }
    }

    private static ShaderInstance program(Kind kind) {
        return FixedFunctionPrograms.get(kind.format);
    }

    /**
     * Projective texture coordinates: (s, t, r, q) = A * (u, v, 0, 1) + B * (position, 1), divided by q per fragment. The position is the
     * one the vertex is emitted with (the legacy eye space of RenderContext's texgen); A and B fold the texgen planes and the texture matrix.
     */
    static final class TexProj {
        final float[] m = new float[32];
        private int hash;

        TexProj(org.joml.Matrix4f a, org.joml.Matrix4f b) {
            a.get(m, 0);
            b.get(m, 16);
            hash = java.util.Arrays.hashCode(m);
        }

        /** The same coordinates for positions {@code pose} is still to be applied to. */
        TexProj under(org.joml.Matrix4f pose) {
            return new TexProj(new org.joml.Matrix4f().set(m, 0), new org.joml.Matrix4f().set(m, 16).mul(pose));
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof TexProj t && t.hash == hash && java.util.Arrays.equals(t.m, m);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    /**
     * The enabled user clip planes (glClipPlane, GL_CLIP_PLANE0..5) in eye space, as the columns of two matrices (planes 0-3, 4-5); a disabled
     * plane is (0, 0, 0, 1), which keeps everything. GL dropped the geometry on a plane's negative side; the programs discard it per fragment. With them the two
     * other parts of the state only those programs draw: the secondary colour and the polygon stipple.
     */
    static final class Clip {
        final float[] m = new float[32];
        /** What GL_COLOR_SUM adds after texturing, and the pattern of GL_POLYGON_STIPPLE; null while they are off. */
        final float[] sum;
        final int[] stipple;
        /** Where in the fog the draw lies by glFogCoord; -1: by its distance. */
        final float fogAt;
        private final int hash;

        Clip(float[][] planes, int mask) {
            this(planes, mask, null, null, -1);
        }

        Clip(float[][] planes, int mask, float[] sum, int[] stipple) {
            this(planes, mask, sum, stipple, -1);
        }

        Clip(float[][] planes, int mask, float[] sum, int[] stipple, float fogAt) {
            this.fogAt = fogAt;
            for (int i = 0; i < 8; i++) {
                boolean on = i < planes.length && (mask & (1 << i)) != 0;
                for (int k = 0; k < 4; k++) m[i * 4 + k] = on ? planes[i][k] : (k == 3 ? 1.0F : 0.0F);
            }
            this.sum = sum == null ? null : sum.clone();
            this.stipple = stipple == null ? null : stipple.clone();
            hash = (java.util.Arrays.hashCode(m) * 31 + java.util.Arrays.hashCode(this.sum)) * 31 + java.util.Arrays.hashCode(this.stipple) + Float.hashCode(fogAt);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Clip c && c.hash == hash && java.util.Arrays.equals(c.m, m) && java.util.Arrays.equals(c.sum, sum) && java.util.Arrays.equals(c.stipple, stipple) && c.fogAt == fogAt;
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    /** Whether projective texture coordinates are divided per fragment here (else RenderContext divides them per vertex). */
    static boolean projectiveAvailable(boolean world) {
        return ENABLED && program(Kind.LIT) != null && program(Kind.TEX) != null && !(world && IrisState.overridingShaders());
    }

    /**
     * The wrapper's state: the alpha test (GL function, GL_ALWAYS for none; reference in 1/1024), the fog (mode, own parameters or null) and
     * projective texture coordinates (or null).
     */
    private record Ff(Kind kind, int alphaFunc, int alphaRef, int fogMode, LegacyFog.WorldFog own, TexProj tex, Clip clip) {}

    private record Key(RenderType base, Ff ff) {}

    private static final java.util.Map<Key, RenderType> TYPES = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Key, RenderType> eldest) {
            return size() > 512;
        }
    });

    /**
     * {@code type} (whose shader is {@code kind}), or a wrapper drawing it with the legacy alpha test and fog when its shader would draw them
     * differently. {@code world}: outside a screen (legacy fog applies there only).
     */
    static RenderType apply(RenderType type, Kind kind, boolean world, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog) {
        return apply(type, kind, world, alphaTest, alphaFunc, alphaRef, fog, null, null);
    }

    static RenderType apply(RenderType type, Kind kind, boolean world, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, Clip clip) {
        return apply(type, kind, world, alphaTest, alphaFunc, alphaRef, fog, null, clip);
    }

    /**
     * {@link #apply(RenderType, Kind, boolean, boolean, int, float, boolean)} with projective texture coordinates {@code tex} (null: none;
     * only passed when {@link #projectiveAvailable} said so, for a textured kind).
     */
    static RenderType apply(RenderType type, Kind kind, boolean world, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex) {
        return apply(type, kind, world, alphaTest, alphaFunc, alphaRef, fog, tex, null);
    }

    /** ... and the legacy user clip planes {@code clip} (null: none enabled). */
    static RenderType apply(RenderType type, Kind kind, boolean world, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex, Clip clip) {
        if (!kind.textured) tex = null;
        boolean pack = world && IrisState.overridingShaders();
        if (!ENABLED || program(kind) == null) return type;
        int func = alphaTest && alphaFunc >= 512 && alphaFunc <= 519 ? alphaFunc : 519;
        float ref = Math.max(0.0F, Math.min(1.0F, alphaRef));
        boolean alphaSame = FixedFunctionPrograms.sameAlphaTest(kind.cutoff, func, ref); // the shader's own cutoff, or only alpha 0
        int fogMode;
        LegacyFog.WorldFog own = null;
        boolean fogSame;
        if (!world) {
            fogMode = kind.nativeFog;
            fogSame = true;
        } else if (!fog) {
            fogMode = FOG_NONE;
            fogSame = kind.nativeFog == FOG_NONE;
        } else if ((own = LegacyFog.worldFog()) != null) {
            fogMode = own.mode();
            fogSame = false;
        } else {
            fogMode = kind.nativeFog == FOG_NONE ? FOG_FRAME : kind.nativeFog;
            fogSame = kind.nativeFog != FOG_NONE;
        }
        if (pack) {
            // a shader pack's program draws it: the alpha test and fog go to the pack's uniforms around the draw (IrisFixedState)
            return alphaSame && fogSame ? type : packType(type, kind, func, ref, fogMode, own);
        }
        if (alphaSame && fogSame && tex == null && clip == null) return type;
        if (alphaSame) {
            // the shader's own cutoff stays: drawn by the fixed-function program it is the legacy GL_GREATER 0.1 / no test it stands for
            func = kind.cutoff ? 516 : 519;
            ref = kind.cutoff ? 0.1F : 0.0F;
        }
        Key key = new Key(type, new Ff(kind, func, Math.round(ref * 1024.0F), fogMode, own, tex, clip));
        RenderType known = TYPES.get(key);
        if (known != null) return known;
        RenderType made = wrap(key);
        TYPES.put(key, made);
        return made;
    }

    /**
     * Whether the sky's textured types cut faint pixels as the legacy alpha test did. Their shader drops all below 0.1 alpha; a sky renderer
     * turns the test off for what fades out softly (The Betweenlands' fog domes, black at 0.25 and 0.15, ended in a hard ring).
     */
    static boolean skyCutoffSame(int func, float ref) {
        return FixedFunctionPrograms.sameAlphaTest(Kind.TEX.cutoff, func, ref);
    }

    /**
     * A sky renderer's textured geometry (position / texture / colour). It keeps its sky type unless it has projective texture coordinates
     * ({@code tex}) or GL_FOG is on with fog parameters the legacy code set itself (glFog start, end or density): GL 1.x fogged it then
     * (The Betweenlands' rift projection and overlay, drawn with the fog it set for them), or the legacy alpha test is not the shader's own
     * cutoff ({@link #skyCutoffSame}). Drawn by the fixed-function program with the
     * legacy alpha test and that fog (none otherwise, as the sky's textured types).
     */
    static RenderType applySky(RenderType type, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex) {
        return applySky(type, alphaTest, alphaFunc, alphaRef, fog, tex, null);
    }

    static RenderType applySky(RenderType type, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex, Clip clip) {
        if (!ENABLED || program(Kind.TEX) == null || IrisState.overridingShaders()) return type;
        LegacyFog.WorldFog own = fog ? LegacyFog.worldFog() : null;
        if (own != null && Float.isNaN(own.start()) && Float.isNaN(own.end()) && Float.isNaN(own.density())) own = null;
        int func = alphaTest && alphaFunc >= 512 && alphaFunc <= 519 ? alphaFunc : 519;
        float ref = Math.max(0.0F, Math.min(1.0F, alphaRef));
        if (own == null && tex == null && clip == null && skyCutoffSame(func, ref)) return type;
        Key key = new Key(type, new Ff(Kind.TEX, func, Math.round(ref * 1024.0F), own == null ? FOG_NONE : own.mode(), own, tex, clip));
        RenderType known = TYPES.get(key);
        if (known != null) return known;
        RenderType made = wrap(key);
        TYPES.put(key, made);
        return made;
    }

    private record PackAlphaKey(RenderType base, int alphaFunc, int alphaRef) {}

    private static final java.util.Map<PackAlphaKey, RenderType> PACK_ALPHA_TYPES = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<PackAlphaKey, RenderType> eldest) {
            return size() > 256;
        }
    });

    /**
     * Under a shader pack, for the types drawn by a pack program of their own (sky, particles, beacon beam light): the legacy alpha test handed to
     * that program, when it is not the usual GL_GREATER 0.1 the programs are made for. A fading particle drawn at GL_GREATER 0.004, or with the test
     * off, vanished at 0.1. The fog stays the program's.
     */
    static RenderType packAlpha(RenderType type, boolean alphaTest, int alphaFunc, float alphaRef) {
        return packAlpha(type, true, alphaTest, alphaFunc, alphaRef);
    }

    /** {@code cutoff}: the pack's program drops faint fragments by itself; the one for glowing eyes drops only alpha 0. */
    static RenderType packAlpha(RenderType type, boolean cutoff, boolean alphaTest, int alphaFunc, float alphaRef) {
        if (!ENABLED || !IrisState.overridingShaders()) return type;
        int func = alphaTest && alphaFunc >= 512 && alphaFunc <= 519 ? alphaFunc : 519;
        float ref = Math.max(0.0F, Math.min(1.0F, alphaRef));
        if (FixedFunctionPrograms.sameAlphaTest(cutoff, func, ref)) return type;
        PackAlphaKey key = new PackAlphaKey(type, func, func == 519 ? 0 : Math.round(ref * 1024.0F));
        RenderType known = PACK_ALPHA_TYPES.get(key);
        if (known != null) return known;
        IrisFixedState.Source source = st -> {
            st.alphaFunc = func;
            st.alphaRef = key.alphaRef() / 1024.0F;
            st.keepFog = true;
        };
        RenderType made = new RenderType(type + "/legacy_pack_alpha_" + func + "_" + key.alphaRef(), type.format(), type.mode(), type.bufferSize(),
                type.affectsCrumbling(), type.sortOnUpload(), () -> {
                    type.setupRenderState();
                    IrisFixedState.arm(source);
                }, () -> {
                    IrisFixedState.disarm(source);
                    type.clearRenderState();
                }) {};
        IrisState.copyBatchingClass(type, made);
        PACK_ALPHA_TYPES.put(key, made);
        return made;
    }

    private record PackKey(RenderType base, int alphaFunc, int alphaRef, int fogMode, LegacyFog.WorldFog own) {}

    private static final java.util.Map<PackKey, RenderType> PACK_TYPES = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<PackKey, RenderType> eldest) {
            return size() > 512;
        }
    });

    /**
     * Under a shader pack: the base type, drawn by the pack's program in its place, with the legacy alpha test and fog handed to that program's
     * uniforms from the setup to the clear ({@link IrisFixedState}).
     */
    private static RenderType packType(RenderType base, Kind kind, int func, float ref, int fogMode, LegacyFog.WorldFog own) {
        PackKey key = new PackKey(base, func, Math.round(ref * 1024.0F), fogMode, own);
        RenderType known = PACK_TYPES.get(key);
        if (known != null) return known;
        float alphaRef = key.alphaRef() / 1024.0F;
        IrisFixedState.Source source = st -> {
            st.alphaFunc = func;
            st.alphaRef = alphaRef;
            float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd(), density = 1.0F;
            float[] frame = RenderSystem.getShaderFogColor();
            float r = frame[0], g = frame[1], b = frame[2];
            int mode = fogMode;
            if (own != null) {
                if (!Float.isNaN(own.start())) start = own.start();
                if (!Float.isNaN(own.end())) end = own.end();
                if (!Float.isNaN(own.density())) density = own.density();
                if (!Float.isNaN(own.r())) {
                    r = own.r();
                    g = own.g();
                    b = own.b();
                }
            }
            st.fogMode = mode == FOG_NONE ? IrisFixedState.FOG_NONE : mode == FOG_EXP ? IrisFixedState.GL_EXP : mode == FOG_EXP2 ? IrisFixedState.GL_EXP2
                    : IrisFixedState.GL_LINEAR;
            st.fogStart = start;
            st.fogEnd = end;
            st.fogDensity = density;
            st.fogR = r;
            st.fogG = g;
            st.fogB = b;
        };
        RenderType made = new RenderType(base + "/legacy_pack_" + func + "_" + key.alphaRef() + "_fog" + fogMode
                + (own == null ? "" : "_" + Integer.toHexString(own.hashCode())), base.format(), base.mode(), base.bufferSize(), base.affectsCrumbling(),
                base.sortOnUpload(), () -> {
                    base.setupRenderState();
                    IrisFixedState.arm(source);
                }, () -> {
                    IrisFixedState.disarm(source);
                    base.clearRenderState();
                }) {};
        IrisState.copyBatchingClass(base, made);
        PACK_TYPES.put(key, made);
        return made;
    }

    private static RenderType wrap(Key key) {
        RenderType base = key.base();
        Ff ff = key.ff();
        String name = base + "/legacy_ff_" + ff.alphaFunc() + "_" + ff.alphaRef() + "_fog" + ff.fogMode() + (ff.tex() == null ? "" : "_proj" + Integer.toHexString(ff.tex().hashCode()))
                + (ff.clip() == null ? "" : "_clip" + Integer.toHexString(ff.clip().hashCode()));
        RenderType wrapper = new RenderType(name, base.format(), base.mode(),
                base.bufferSize(), base.affectsCrumbling(), base.sortOnUpload(), () -> {
                    base.setupRenderState();
                    ShaderInstance shader = program(ff.kind());
                    if (shader == null) return;
                    RenderSystem.setShader(() -> shader);
                    configure(shader, ff);
                }, base::clearRenderState) {};
        IrisState.copyBatchingClass(base, wrapper);
        return wrapper;
    }

    /** The projection a kept mesh is drawn under, in place of the one its render type was made with; null outside such a draw (render thread only). */
    private static TexProj current;

    static void projection(TexProj tex) {
        current = tex;
    }

    private static void configure(ShaderInstance shader, Ff ff) {
        Kind kind = ff.kind();
        TexProj tex = ff.tex() != null && current != null ? current : ff.tex();
        if (tex != null) FixedFunctionPrograms.texProj(shader, new org.joml.Matrix4f().set(tex.m, 0), new org.joml.Matrix4f().set(tex.m, 16));
        else FixedFunctionPrograms.texProj(shader, null, null);
        Clip clip = ff.clip();
        if (clip != null) FixedFunctionPrograms.clip(shader, new org.joml.Matrix4f().set(clip.m, 0), new org.joml.Matrix4f().set(clip.m, 16));
        else FixedFunctionPrograms.clip(shader, null, null);
        if (clip != null) FixedFunctionPrograms.extras(shader, clip.sum, clip.stipple);
        FixedFunctionPrograms.alpha(shader, ff.alphaFunc(), ff.alphaRef() / 1024.0F, kind.textured);
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd(), density = 0.0F;
        float[] frame = RenderSystem.getShaderFogColor();
        float r = frame[0], g = frame[1], b = frame[2];
        LegacyFog.WorldFog own = ff.own();
        if (own != null) {
            if (!Float.isNaN(own.start())) start = own.start();
            if (!Float.isNaN(own.end())) end = own.end();
            if (!Float.isNaN(own.density())) density = own.density();
            else density = 1.0F; // GL's default density
            if (!Float.isNaN(own.r())) {
                r = own.r();
                g = own.g();
                b = own.b();
            }
        }
        // GL 1.x fogged by the eye-plane depth (no NVIDIA radial distance in 1.7.10 / 1.12.2)
        FixedFunctionPrograms.fog(shader, ff.fogMode(), start, end, density, r, g, b, false);
        if (clip != null && clip.fogAt >= 0) FixedFunctionPrograms.fogAt(shader, clip.fogAt);
        boolean lit = kind == Kind.LIT || kind == Kind.ARMOR; // EYES: unlit, no lightmap, no overlay, as the eyes shader
        FixedFunctionPrograms.shading(shader, lit, lit, kind == Kind.LIT);
    }
}
