package org.kylepitcock.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.kylepitcock.legacyconnector.compat.IrisState;
import org.kylepitcock.legacyconnector.core.flags.Flags;

/**
 * The parts of GL 1.x fixed-function state the modern render types cannot express: the alpha test with any comparison and reference
 * (or none: the vanilla shaders always drop texels below 0.1 alpha, so a texture drawn with GL_ALPHA_TEST off and blending off lost its
 * transparent texels instead of drawing them opaque), and GL fog in the world (the vanilla shaders fog by the frame's fog whether legacy
 * code had GL_FOG on or not, and never with the legacy code's own glFog parameters).
 *
 * <p>A legacy render type keeps its own shader while the legacy state is one it already draws the same (the usual GL_GREATER 0.1 test,
 * GL_FOG on with the frame's fog): only a different state wraps the type with one of three fixed-function programs (one per vertex
 * format) that replace its shader while it draws. The wrappers are cached by type and state in a bounded table. Not used under an Iris
 * shader pack (the pack's own programs draw the world) or for sky geometry (its fog has its own types), and off with
 * {@code legacyconnector.render.fixedFunction=false}.
 *
 * <p>Projective texture coordinates (a texture matrix or generated q that makes the coordinates' w vary: a framebuffer projected back onto
 * the screen through glTexGen eye planes and the projection matrix) are divided per fragment by the textured programs, as GL does
 * ({@link TexProj}); divided per vertex, a primitive with a corner behind the eye (a sphere around the camera) sampled nonsense.
 */
final class LegacyFixedFunction {
    private LegacyFixedFunction() {}

    private static final boolean ENABLED = !"false".equals(Flags.FIXED_FUNCTION.get());

    /** Fog modes of legacy_ff.fsh. */
    static final int FOG_NONE = 0, FOG_FRAME = 1, FOG_FRAME_FADE = 2, FOG_LINEAR = 3, FOG_EXP = 4, FOG_EXP2 = 5;

    /** What the base type's own shader does: its vertex format, lighting, its fog and its alpha cutoff. */
    enum Kind {
        /** The vanilla entity shaders (cutout, translucent): lit, lightmapped, overlaid, frame fog, texels below 0.1 alpha dropped. */
        LIT(0, true, FOG_FRAME, true),
        /** The eyes shader: unlit, fading to nothing in the fog. */
        EYES(0, true, FOG_FRAME_FADE, true),
        /** position_tex_color: no fog, fragments below 0.1 alpha dropped. */
        TEX(1, true, FOG_NONE, true),
        /** position_color: no fog, only fully transparent fragments dropped. */
        COLOR(2, false, FOG_NONE, false),
        /** The lightning shader (untextured additive light): fading to nothing in the fog. */
        LIGHTNING(2, false, FOG_FRAME_FADE, false);

        final int program;
        final boolean textured;
        final int nativeFog;
        /** Whether the shader drops fragments below 0.1 alpha (the legacy GL_GREATER 0.1 default). */
        final boolean cutoff;

        Kind(int program, boolean textured, int nativeFog, boolean cutoff) {
            this.program = program;
            this.textured = textured;
            this.nativeFog = nativeFog;
            this.cutoff = cutoff;
        }
    }

    private static final String[] NAMES = {"legacy_ff_entity", "legacy_ff_tex", "legacy_ff_color"};
    private static final VertexFormat[] FORMATS = {DefaultVertexFormat.NEW_ENTITY, DefaultVertexFormat.POSITION_TEX_COLOR, DefaultVertexFormat.POSITION_COLOR};
    private static final ShaderInstance[] SHADERS = new ShaderInstance[3];

    static void register(RegisterShadersEvent event) {
        for (int i = 0; i < NAMES.length; i++) {
            int program = i;
            SHADERS[program] = null; // a resource reload closes the previous programs
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("legacyconnector", NAMES[program]),
                        FORMATS[program]), loaded -> SHADERS[program] = loaded);
            } catch (IOException | RuntimeException error) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the fixed-function shader {}", NAMES[program], error);
            }
        }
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
     * plane is (0, 0, 0, 1), which keeps everything. GL dropped the geometry on a plane's negative side; the programs discard it per fragment.
     */
    static final class Clip {
        final float[] m = new float[32];
        private final int hash;

        Clip(float[][] planes, int mask) {
            for (int i = 0; i < 8; i++) {
                boolean on = i < planes.length && (mask & (1 << i)) != 0;
                for (int k = 0; k < 4; k++) m[i * 4 + k] = on ? planes[i][k] : (k == 3 ? 1.0F : 0.0F);
            }
            hash = java.util.Arrays.hashCode(m);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Clip c && c.hash == hash && java.util.Arrays.equals(c.m, m);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    /** Whether projective texture coordinates are divided per fragment here (else RenderContext divides them per vertex). */
    static boolean projectiveAvailable(boolean world) {
        return ENABLED && SHADERS[0] != null && SHADERS[1] != null && !(world && IrisState.compatPack());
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
        if (!ENABLED || SHADERS[kind.program] == null || world && IrisState.compatPack()) return type;
        int func = alphaTest && alphaFunc >= 512 && alphaFunc <= 519 ? alphaFunc : 519;
        float ref = Math.max(0.0F, Math.min(1.0F, alphaRef));
        boolean alphaSame;
        if (kind.cutoff) {
            // the shader's own "below 0.1 is dropped" is GL_GREATER (or GL_GEQUAL) 0.1
            alphaSame = (func == 516 || func == 518) && Math.abs(ref - 0.1F) < 0.005F;
        } else {
            // only fully transparent fragments (or none) dropped: the same as no test, or a test that passes everything but alpha 0
            alphaSame = func == 519 || (func == 516 || func == 517) && ref <= 0.0F;
        }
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
     * A sky renderer's textured geometry (position / texture / colour). It keeps its sky type unless it has projective texture coordinates
     * ({@code tex}) or GL_FOG is on with fog parameters the legacy code set itself (glFog start, end or density): GL 1.x fogged it then
     * (The Betweenlands' rift projection and overlay, drawn with the fog it set for them). Drawn by the fixed-function program with the
     * legacy alpha test and that fog (none otherwise, as the sky's textured types).
     */
    static RenderType applySky(RenderType type, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex) {
        return applySky(type, alphaTest, alphaFunc, alphaRef, fog, tex, null);
    }

    static RenderType applySky(RenderType type, boolean alphaTest, int alphaFunc, float alphaRef, boolean fog, TexProj tex, Clip clip) {
        if (!ENABLED || SHADERS[Kind.TEX.program] == null || IrisState.compatPack()) return type;
        LegacyFog.WorldFog own = fog ? LegacyFog.worldFog() : null;
        if (own != null && Float.isNaN(own.start()) && Float.isNaN(own.end()) && Float.isNaN(own.density())) own = null;
        if (own == null && tex == null && clip == null) return type;
        int func = alphaTest && alphaFunc >= 512 && alphaFunc <= 519 ? alphaFunc : 519;
        float ref = Math.max(0.0F, Math.min(1.0F, alphaRef));
        Key key = new Key(type, new Ff(Kind.TEX, func, Math.round(ref * 1024.0F), own == null ? FOG_NONE : own.mode(), own, tex, clip));
        RenderType known = TYPES.get(key);
        if (known != null) return known;
        RenderType made = wrap(key);
        TYPES.put(key, made);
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
                    ShaderInstance shader = SHADERS[ff.kind().program];
                    if (shader == null) return;
                    RenderSystem.setShader(() -> shader);
                    configure(shader, ff);
                }, base::clearRenderState) {};
        IrisState.copyBatchingClass(base, wrapper);
        return wrapper;
    }

    private static final org.joml.Matrix4f IDENTITY = new org.joml.Matrix4f(), ZERO = new org.joml.Matrix4f().zero();
    /** Every column (0, 0, 0, 1): no clip plane. */
    private static final org.joml.Matrix4f NO_CLIP = new org.joml.Matrix4f().zero().m03(1.0F).m13(1.0F).m23(1.0F).m33(1.0F);

    private static void configure(ShaderInstance shader, Ff ff) {
        Kind kind = ff.kind();
        TexProj tex = ff.tex();
        if (tex != null) {
            shader.safeGetUniform("LegacyTexA").set(new org.joml.Matrix4f().set(tex.m, 0));
            shader.safeGetUniform("LegacyTexB").set(new org.joml.Matrix4f().set(tex.m, 16));
        } else {
            shader.safeGetUniform("LegacyTexA").set(IDENTITY);
            shader.safeGetUniform("LegacyTexB").set(ZERO);
        }
        Clip clip = ff.clip();
        shader.safeGetUniform("LegacyClipA").set(clip == null ? NO_CLIP : new org.joml.Matrix4f().set(clip.m, 0));
        shader.safeGetUniform("LegacyClipB").set(clip == null ? NO_CLIP : new org.joml.Matrix4f().set(clip.m, 16));
        shader.safeGetUniform("LegacyAlpha").set(ff.alphaFunc() - 512.0F, ff.alphaRef() / 1024.0F, kind.textured ? 1.0F : 0.0F, 0.0F);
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
        shader.safeGetUniform("LegacyFog").set((float) ff.fogMode(), start, end, density);
        shader.safeGetUniform("LegacyFogColor").set(r, g, b, 1.0F);
        if (kind.program == 0) {
            float lit = kind == Kind.LIT ? 1.0F : 0.0F;
            shader.safeGetUniform("LegacyShading").set(lit, lit, lit, 0.0F);
        }
    }
}
