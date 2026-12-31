package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.kylebeep.legacyconnector.compat.IrisFixedState;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.kylebeep.legacyconnector.core.glsl.FixedFunctionPrograms;
import org.kylebeep.legacyconnector.core.glsl.FlatShading;
import org.kylebeep.legacyconnector.core.glsl.LegacyDrawHook;
import org.kylebeep.legacyconnector.core.glsl.LightTint;
import org.kylebeep.legacyconnector.core.glsl.TexGenMesh;
import org.kylebeep.legacyconnector.core.glsl.FormatBridge;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_16_5.client.GlState1165;
import org.kylebeep.legacyconnector.v1_16_5.client.NoTexture1165;

/**
 * Render types a 1.16 mod builds itself. 1.16 drew them with the fixed-function pipeline: a {@code CompositeState} had no shader, the draw mode was a
 * GL constant, and alpha test, shade model, diffuse lighting and fog were state shards. 1.17 draws everything with a shader and dropped those shards.
 * <ul>
 *   <li>Every {@code CompositeState} a 1.16 mod builds ({@link #composite}) gets a shader shard that draws the state as 1.16 did, once the state meets its
 *       vertex format in {@link #create}: the fixed-function program of that format ({@link FixedFunctionPrograms}) with the state as uniforms: the alpha
 *       test ({@code GL_GREATER} the shard's cut-off, none without one), diffuse lighting by the normals, the lightmap and overlay as their shards say,
 *       texturing unless the state has no texture, and the fog (none, the frame's fog, black fog, a mod's own fog shard, exponential fog with its
 *       density: {@link GlState1165}).</li>
 *   <li>Flat shading, 1.16's default for a state that set no shade model, makes the draw flat ({@link FlatShading}).</li>
 *   <li>At the draw ({@link LegacyDrawHook}) the program takes the GL state the render type's own setup set after the shards: texture coordinate
 *       generation and the texture matrix ({@link GlFixed1165}), fog. A state no draw-mode call bound to a format (a mod's {@code RenderType}
 *       subclass) is bound to the format of its draw there.</li>
 *   <li>Under an Iris shader pack (whose programs replace the core shaders and skip unknown ones), with the program unavailable or with
 *       {@code legacyconnector.render.fixedFunction=false}, the state draws with the core shader 1.17's own code uses with the format instead
 *       ({@link #coreShader}); the fog shard then runs around the draw on the shader fog, and lights a mod recoloured ({@code glLight}) tint the
 *       vertex colours of a lit state's draw ({@link LightTint}); texture coordinate generation and the texture matrix are applied to the
 *       vertices' texture coordinates, a format without them widened ({@link TexGenMesh}).</li>
 *   <li>The draw mode is converted to {@code VertexFormat.Mode} ({@link #create}, {@link #modeOf} for {@code new RenderType(...)}); {@link #glMode}
 *       answers 1.16's {@code mode()}.</li>
 * </ul>
 */
public final class RenderTypes1165 {
    private RenderTypes1165() {}

    /** The removed shards a builder was given (1.16's builder defaults otherwise) and what the state meets in {@link #create}. */
    static final class Holder {
        /** The 1.16 alpha cut-off: {@code GL_GREATER cutoff}; 0 = no alpha test (1.16's default {@code NO_ALPHA}). */
        float cutoff;
        /** The fog shard; null = 1.16's default {@code FOG}. */
        FogStateShard1165 fog;
        /** Diffuse lighting (1.16's default: none). */
        boolean diffuse;
        /** Flat shading (1.16's default {@code FLAT_SHADE}: a state that set no shade model drew flat). */
        boolean flat = true;
        /** The vertex format the state is drawn with, the core shader for it, and the state's texture, lightmap and overlay switches. */
        volatile VertexFormat format;
        volatile Supplier<ShaderInstance> core;
        boolean textured = true, lightmap = true, overlay = true;

        void copy(Holder from) {
            cutoff = from.cutoff;
            fog = from.fog;
            diffuse = from.diffuse;
            flat = from.flat;
        }

        /** The fixed-function program to draw with now, or null for the core shader. */
        ShaderInstance program() {
            return program(format);
        }

        static ShaderInstance program(VertexFormat f) {
            if (f == null || !FixedFunctionPrograms.enabled() || IrisState.overridingShaders()) return null;
            return FixedFunctionPrograms.get(f);
        }

        /**
         * For a draw a core shader makes (no program for its format): unit 0's texture projection when the state textures and coordinates are
         * generated or the texture matrix is set, as the program would apply it ({@link TexGenMesh}); else null.
         */
        final java.util.function.Function<VertexFormat, Matrix4f[]> texGen = f -> {
            if (program(f) != null || !textured || !f.contains(VertexFormatElement.UV0) && !GlFixed1165.generatesST()) return null;
            return GlFixed1165.texProj(new Matrix4f(RenderSystem.getModelViewMatrix()));
        };

        /**
         * Under a shader pack: the state's alpha test ({@code GL_GREATER cutoff}) and fog, read at the draw, for the pack's program
         * ({@link IrisFixedState}); armed from the setup to the clear of the state.
         */
        final IrisFixedState.Source packState = s -> {
            s.alphaFunc = cutoff > 0.0F ? IrisFixedState.GL_GREATER : IrisFixedState.GL_ALWAYS;
            s.alphaRef = Math.max(0.0F, cutoff);
            float start = RenderSystem.getShaderFogStart();
            int mode = fogMode(fog, start, GlState1165.fogEquation());
            s.fogMode = mode == FixedFunctionPrograms.FOG_NONE ? IrisFixedState.FOG_NONE : mode == FixedFunctionPrograms.FOG_EXP ? IrisFixedState.GL_EXP
                    : mode == FixedFunctionPrograms.FOG_EXP2 ? IrisFixedState.GL_EXP2 : IrisFixedState.GL_LINEAR;
            s.fogStart = start;
            s.fogEnd = RenderSystem.getShaderFogEnd();
            s.fogDensity = GlState1165.fogDensityValue();
            float[] c = RenderSystem.getShaderFogColor();
            s.fogR = c[0];
            s.fogG = c[1];
            s.fogB = c[2];
        };

        /** Armed from the setup to the clear of the state ({@link LegacyDrawHook}). */
        final java.util.function.Consumer<VertexFormat> drawHook = this::atDraw;

        /**
         * The draw of this state is about to read its shader: GL state the render type's own setup set after the shards ran (texture coordinate
         * generation, the texture matrix, fog) is put into the program now, as GL drew with the state of the draw. A state no draw-mode call bound
         * (a mod's own {@code RenderType} subclass, whose constructor takes no state) is bound to the format of its draw here, so it draws with the
         * program as well, or with the core shader of that format instead of a stand-in.
         */
        void atDraw(VertexFormat drawn) {
            boolean unbound = format == null;
            if (unbound) {
                core = coreShader(drawn, this);
                format = drawn;
            }
            ShaderInstance program = program(drawn);
            if (program != null) {
                RenderSystem.setShader(() -> program);
                configure(program, this, drawn);
            } else if (unbound) {
                RenderSystem.setShader(core);
            }
        }
    }

    /**
     * A lit state's draw of {@code format} is made by a core shader (an Iris shader pack's program in its place, or the programs switched off): the
     * lights a mod recoloured reach it through the vertex colours ({@link LightTint}).
     */
    private static final java.util.function.Predicate<VertexFormat> CORE_SHADER_DRAWS = f -> Holder.program(f) == null;

    /** The shards set on a builder that has not made its state yet. */
    private static final Map<RenderType.CompositeState.CompositeStateBuilder, Holder> PENDING = Collections.synchronizedMap(new WeakHashMap<>());

    static final class LegacyShader extends RenderStateShard.ShaderStateShard {
        final Holder holder;

        LegacyShader(Holder holder) {
            super(() -> {
                Supplier<ShaderInstance> s = holder.core;
                return s != null ? s.get() : GameRenderer.getPositionTexColorShader();
            });
            this.holder = holder;
        }

        private float savedFogStart;
        private float[] savedFogColor;
        private boolean programUsed;

        @Override
        public void setupRenderState() {
            FogStateShard1165 fog = holder.fog;
            boolean own = fog != null && fog != FOG && fog != NO_FOG && fog != BLACK_FOG;
            if (own) fog.setupRenderState(); // the mod's GL fog calls set the fog drawn (GlState1165)
            if (fog == BLACK_FOG) {
                savedFogColor = RenderSystem.getShaderFogColor().clone();
                RenderSystem.setShaderFogColor(0.0F, 0.0F, 0.0F, savedFogColor.length > 3 ? savedFogColor[3] : 1.0F);
            }
            ShaderInstance program = holder.program();
            programUsed = program != null;
            if (program != null) {
                RenderSystem.setShader(() -> program);
                configure(program, holder);
            } else {
                super.setupRenderState();
                if (fog == NO_FOG) {
                    savedFogStart = RenderSystem.getShaderFogStart();
                    RenderSystem.setShaderFogStart(Float.MAX_VALUE);
                }
            }
            if (program == null && IrisState.overridingShaders()) IrisFixedState.arm(holder.packState);
            FlatShading.arm(holder.flat);
            org.kylebeep.legacyconnector.v1_16_5.client.ShadeModel1165.shadeModel(holder.flat
                    ? org.kylebeep.legacyconnector.v1_16_5.client.ShadeModel1165.GL_FLAT : org.kylebeep.legacyconnector.v1_16_5.client.ShadeModel1165.GL_SMOOTH);
            LegacyDrawHook.arm(holder.drawHook);
            if (holder.diffuse) LightTint.arm(CORE_SHADER_DRAWS);
            TexGenMesh.arm(holder.texGen);
        }

        @Override
        public void clearRenderState() {
            IrisFixedState.disarm(holder.packState);
            LegacyDrawHook.disarm(holder.drawHook);
            LightTint.disarm(CORE_SHADER_DRAWS);
            TexGenMesh.disarm(holder.texGen);
            FlatShading.arm(false);
            org.kylebeep.legacyconnector.v1_16_5.client.ShadeModel1165.reset(); // ShadeModelState's clear: GL_FLAT
            FogStateShard1165 fog = holder.fog;
            if (fog == NO_FOG && !programUsed) RenderSystem.setShaderFogStart(savedFogStart);
            else if (fog == BLACK_FOG && savedFogColor != null) RenderSystem.setShaderFogColor(savedFogColor[0], savedFogColor[1], savedFogColor[2], savedFogColor[3]);
            else if (fog != null && fog != FOG && fog != NO_FOG && fog != BLACK_FOG) fog.clearRenderState();
            super.clearRenderState();
        }
    }

    /** The state as the program's uniforms: alpha test, texturing, lighting, lightmap, overlay and fog (see the class comment). */
    static void configure(ShaderInstance program, Holder h) {
        configure(program, h, h.format);
    }

    /**
     * The state as the uniforms of the program for {@code format}. Texture coordinates: the vertex's, or those unit 0 generates, through its texture
     * matrix ({@link GlFixed1165#texProj}, with the model-view matrix the draw uses); a format without texture coordinates is textured when S and T
     * are generated.
     */
    static void configure(ShaderInstance program, Holder h, VertexFormat format) {
        Matrix4f[] tex = GlFixed1165.texProj(new Matrix4f(RenderSystem.getModelViewMatrix()));
        FixedFunctionPrograms.alpha(program, h.cutoff > 0.0F ? FixedFunctionPrograms.GL_GREATER : FixedFunctionPrograms.GL_ALWAYS, Math.max(0.0F, h.cutoff),
                h.textured && (format.contains(VertexFormatElement.UV0) || GlFixed1165.generatesST()));
        FixedFunctionPrograms.shading(program, h.diffuse, h.lightmap, h.overlay);
        FixedFunctionPrograms.texProj(program, tex == null ? null : tex[0], tex == null ? null : tex[1]);
        if (FixedFunctionPrograms.multiTexture(format)) {
            // units 1 and 2: their texture matrices on their coordinate sets, and each unit's texture environment (TexEnv1165)
            boolean unit0 = h.textured && (format.contains(VertexFormatElement.UV0) || GlFixed1165.generatesST());
            FixedFunctionPrograms.units(program, GlFixed1165.textureMatrix(1), GlFixed1165.textureMatrix(2),
                    new float[][] {TexEnv1165.uniforms(0, unit0), TexEnv1165.uniforms(1, true), TexEnv1165.uniforms(2, true)});
        }
        Matrix4f[] clip = GlFixed1165.clip(); // raw glClipPlane planes that are on (a render type's own setup sets them)
        FixedFunctionPrograms.clip(program, clip == null ? null : clip[0], clip == null ? null : clip[1]);
        float[] c = RenderSystem.getShaderFogColor();
        int mode = fogMode(h.fog, RenderSystem.getShaderFogStart(), GlState1165.fogEquation());
        // the own modes measure the frame's fog distance, as the core shaders do (1.16 asked for NVIDIA's eye-radial distance)
        FixedFunctionPrograms.fog(program, mode, RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), GlState1165.fogDensityValue(), c[0], c[1], c[2], true);
    }

    /** GL's state outside any render type: no alpha test, no lighting, the frame's fog; textures, lightmap and overlay by the format. */
    private static final Holder PLAIN = new Holder();

    /**
     * The program a raw draw outside any 1.16 render type (client-side vertex arrays) draws {@code format} with, configured from GL's state, or the
     * core shader of the format where the fixed-function programs are off; null when there is none.
     */
    public static ShaderInstance plainProgram(VertexFormat format) {
        ShaderInstance program = Holder.program(format);
        if (program != null) {
            configure(program, PLAIN, format);
            // the alpha test a mod set outside any render type (AlphaTest1165), not PLAIN's none
            FixedFunctionPrograms.alpha(program, org.kylebeep.legacyconnector.v1_16_5.client.AlphaTest1165.glFunc(),
                    org.kylebeep.legacyconnector.v1_16_5.client.AlphaTest1165.ref(),
                    PLAIN.textured && (format.contains(VertexFormatElement.UV0) || GlFixed1165.generatesST()));
            return program;
        }
        Supplier<ShaderInstance> core = Render1165.shaderFor(format);
        return core == null ? null : core.get();
    }

    /**
     * The program's fog mode for a fog shard: none for {@code NO_FOG} or while fog is switched off ({@code disableFog}: the shader fog start out of reach);
     * otherwise the GL fog equation in force: the frame's (linear) fog, or exponential fog of the density set ({@code fogMode(EXP|EXP2)},
     * {@code fogDensity}).
     */
    static int fogMode(FogStateShard1165 fog, float shaderFogStart, int glEquation) {
        if (fog == NO_FOG || shaderFogStart >= Float.MAX_VALUE) return FixedFunctionPrograms.FOG_NONE;
        if (glEquation == GlState1165.GL_EXP) return FixedFunctionPrograms.FOG_EXP;
        if (glEquation == GlState1165.GL_EXP2) return FixedFunctionPrograms.FOG_EXP2;
        return FixedFunctionPrograms.FOG_FRAME;
    }

    private static final Map<RenderType.CompositeState, Holder> SHADERS = Collections.synchronizedMap(new WeakHashMap<>());

    public static RenderType.CompositeState composite(RenderType.CompositeState.CompositeStateBuilder builder, boolean outline) {
        Holder holder = holderOf(builder);
        RenderType.CompositeState state = builder.setShaderState(new LegacyShader(holder)).createCompositeState(outline);
        switches(state, holder);
        SHADERS.put(state, holder);
        return state;
    }

    public static RenderType.CompositeState composite(RenderType.CompositeState.CompositeStateBuilder builder, RenderType.OutlineProperty outline) {
        Holder holder = holderOf(builder);
        RenderType.CompositeState state = builder.setShaderState(new LegacyShader(holder)).createCompositeState(outline);
        switches(state, holder);
        SHADERS.put(state, holder);
        return state;
    }

    public static RenderType create(String name, VertexFormat format, int glMode, int bufferSize, RenderType.CompositeState state) {
        bind(state, format);
        return RenderType.create(name, format, modeOf(glMode, format), bufferSize, state);
    }

    public static RenderType create(String name, VertexFormat format, int glMode, int bufferSize, boolean crumbling, boolean sort,
            RenderType.CompositeState state) {
        bind(state, format);
        return RenderType.create(name, format, modeOf(glMode, format), bufferSize, crumbling, sort, state);
    }

    // (typed RenderType: 1.21.1's CompositeRenderType is package-private; the rows name this return type, so no cast is inserted)

    /**
     * 1.16's {@code RenderType.lines()}: position and colour, GL lines. 1.17's has a normal (its line shader widens each segment along it), which a 1.16
     * mod never writes: the first vertex after one of its lines failed with "Missing elements in vertex: Normal" (CB Multipart's block highlight). The
     * same state as 1.21.1's lines, drawn as plain lines of the 1.16 format.
     */
    public static RenderType lines() {
        RenderType t = lines;
        if (t == null) lines = t = Lines1165.make();
        return t;
    }

    private static volatile RenderType lines;

    /** Reaches the protected state shards (a subclass of RenderType, never constructed). */
    private abstract static class Lines1165 extends RenderType {
        private Lines1165() {
            super(null, null, null, 0, false, false, null, null);
        }

        static RenderType make() {
            return RenderType.create("legacyconnector_lines_1165", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.DEBUG_LINES, 256, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setLineState(new RenderStateShard.LineStateShard(java.util.OptionalDouble.empty()))
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setOutputState(ITEM_ENTITY_TARGET)
                            .setWriteMaskState(COLOR_DEPTH_WRITE)
                            .setCullState(NO_CULL)
                            .createCompositeState(false));
        }
    }

    /**
     * 1.16's {@code RenderType.dragonExplosionAlpha(texture, cutoff)} (1.15's {@code entityAlpha}): a texture whose pixels are drawn where their alpha is
     * above {@code cutoff}, not blended, both sides, without light. 1.17 took the cut-off away: its type compares with the vertex alpha instead and draws
     * nothing of the vertex colour.
     */
    public static RenderType dragonExplosionAlpha(net.minecraft.resources.ResourceLocation texture, float cutoff) {
        return ALPHA_TYPES.computeIfAbsent(new AlphaType(texture, cutoff), k -> AlphaTypes1165.make(k.texture, k.cutoff));
    }

    /**
     * {@code RenderType.outline(texture, cull)} (1.16): what a glowing entity's outline is drawn with. 1.17 keeps it for its own types, one for each pair:
     * the outline of a type with that texture and culling is the same one.
     */
    public static RenderType outline(net.minecraft.resources.ResourceLocation texture, RenderStateShard.CullStateShard cull) {
        return RenderType.create("outlined", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, RenderType.CompositeState.builder()
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false)).setCullState(cull).createCompositeState(true))
                .outline().orElseThrow();
    }

    private record AlphaType(net.minecraft.resources.ResourceLocation texture, float cutoff) {}

    /** The last ones asked for: an entity that dissolves asks for a new cut-off every tick. */
    static final int ALPHA_TYPES_KEPT = 64;

    private static final Map<AlphaType, RenderType> ALPHA_TYPES = Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<AlphaType, RenderType> eldest) {
            return size() > ALPHA_TYPES_KEPT;
        }
    });

    /** Reaches the protected state shards (a subclass of RenderType, never constructed). */
    private abstract static class AlphaTypes1165 extends RenderType {
        private AlphaTypes1165() {
            super(null, null, null, 0, false, false, null, null);
        }

        static RenderType make(net.minecraft.resources.ResourceLocation texture, float cutoff) {
            RenderType.CompositeState.CompositeStateBuilder state = RenderType.CompositeState.builder()
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setCullState(NO_CULL);
            ignore(state, new AlphaStateShard1165(cutoff));
            return RenderTypes1165.create("entity_alpha", DefaultVertexFormat.NEW_ENTITY, 7, 256, composite(state, true));
        }
    }

    static Holder holderForTest(RenderType.CompositeState state) {
        return SHADERS.get(state);
    }

    /** A fresh holder that takes over what was set on the builder (a builder can make several states: it keeps its shards). */
    private static Holder holderOf(RenderType.CompositeState.CompositeStateBuilder builder) {
        Holder holder = new Holder();
        Holder pending = PENDING.get(builder);
        if (pending != null) holder.copy(pending);
        return holder;
    }

    private static void bind(RenderType.CompositeState state, VertexFormat format) {
        Holder holder = SHADERS.get(state);
        if (holder == null || holder.format != null) return;
        holder.core = coreShader(format, holder);
        holder.format = format;
    }

    /** The texture, lightmap and overlay switches of a state, read when it is made (a state bound only at its draw has them too). */
    private static void switches(RenderType.CompositeState state, Holder holder) {
        holder.textured = textured(state);
        holder.lightmap = switchOn(state, "lightmapState");
        holder.overlay = switchOn(state, "overlayState");
    }

    private static final Map<String, java.lang.reflect.Field> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile java.lang.reflect.Field enabledField;
    private static volatile boolean reflectionFailed;

    /** A private shard of the state (1.21.1 keeps them private), or null when it cannot be read. */
    private static Object shard(RenderType.CompositeState state, String name) {
        if (reflectionFailed) return null;
        try {
            java.lang.reflect.Field f = FIELDS.get(name);
            if (f == null) {
                f = RenderType.CompositeState.class.getDeclaredField(name);
                f.setAccessible(true);
                FIELDS.put(name, f);
            }
            return f.get(state);
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            return null;
        }
    }

    /** Whether a boolean shard of the state ({@code lightmapState}, {@code overlayState}) is on; true when it cannot be read. */
    static boolean switchOn(RenderType.CompositeState state, String name) {
        Object shard = shard(state, name);
        if (shard == null) return true;
        try {
            java.lang.reflect.Field e = enabledField;
            if (e == null) {
                e = RenderStateShard.BooleanStateShard.class.getDeclaredField("enabled");
                e.setAccessible(true);
                enabledField = e;
            }
            return e.getBoolean(shard);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            reflectionFailed = true;
            return true;
        }
    }

    /** Whether the state samples a texture: 1.16's {@code NO_TEXTURE} disabled texturing. True when the shard cannot be read. */
    static boolean textured(RenderType.CompositeState state) {
        Object shard = shard(state, "textureState");
        return !(shard instanceof NoTexture1165 || shard != null && shard.getClass() == RenderStateShard.EmptyTextureStateShard.class);
    }

    /**
     * The core shader the state draws with when the fixed-function program does not (see the class comment): the shader 1.17's own code uses with the
     * format, nearest to the state. Entity format: the translucent entity shader (discards below 0.1 alpha); without the lightmap the emissive entity
     * shader (lit) or the eyes shader (unlit), which draw fullbright as 1.16 did. Block format: cutout mipped for a cut-off of 0.5 and more, cutout below
     * 0.1 for a smaller one, translucent without. Particles: the particle shader.
     */
    static Supplier<ShaderInstance> coreShader(VertexFormat format, Holder h) {
        if (format == DefaultVertexFormat.NEW_ENTITY) {
            if (!h.lightmap) return h.diffuse ? GameRenderer::getRendertypeEntityTranslucentEmissiveShader : GameRenderer::getRendertypeEyesShader;
            return GameRenderer::getRendertypeEntityTranslucentShader;
        }
        if (format == DefaultVertexFormat.BLOCK) {
            if (h.cutoff >= 0.5F) return GameRenderer::getRendertypeCutoutMippedShader;
            if (h.cutoff > 0.0F) return GameRenderer::getRendertypeCutoutShader;
            return GameRenderer::getRendertypeTranslucentShader;
        }
        if (format == DefaultVertexFormat.PARTICLE) return GameRenderer::getParticleShader;
        Supplier<ShaderInstance> core = Render1165.shaderFor(format);
        return core != null ? core : GameRenderer::getPositionTexColorShader;
    }

    /**
     * The setup of a 1.16 {@code new RenderType(name, format, ...)} (a mod's own type, IE's shader layers): GL 1.x drew its {@code format} with
     * whatever state the setup set, a shader of another format reads it wrongly; the draw converts it ({@link FormatBridge}).
     */
    public static Runnable legacySetup(Runnable setup, VertexFormat format) {
        if (FixedFunctionPrograms.multiTexture(format)) {
            return () -> {
                setup.run();
                // inside a shader pack's level render there is no program (the pack's replace the core shaders): the mesh is converted as any other
                if (Holder.program(format) != null) LegacyDrawHook.arm(MULTI_TEXTURE_DRAW);
                else FormatBridge.arm(format);
            };
        }
        return () -> {
            setup.run();
            FormatBridge.arm(format);
        };
    }

    public static Runnable legacyClear(Runnable clear, VertexFormat format) {
        if (FixedFunctionPrograms.multiTexture(format)) {
            return () -> {
                LegacyDrawHook.disarm(MULTI_TEXTURE_DRAW);
                FormatBridge.disarm(format);
                clear.run();
            };
        }
        return () -> {
            FormatBridge.disarm(format);
            clear.run();
        };
    }

    /**
     * A mod's own type whose format has texture coordinates for units 1 and 2 (GL 1.x multi-texturing: Xaero's lit map tiles): no core shader samples
     * those, and copying the mesh into a core shader's format ({@link FormatBridge}) would drop them, so its draws are made by the fixed-function
     * program of the format, set up from the GL state the type's own shards left (texture units, environments, matrices, alpha test), as
     * {@link #plainProgram} does for a draw outside any render type.
     */
    private static final java.util.function.Consumer<VertexFormat> MULTI_TEXTURE_DRAW = drawn -> {
        ShaderInstance program = plainProgram(drawn);
        if (program != null) RenderSystem.setShader(() -> program);
    };

    /** 1.16's GL draw mode as 1.17's mode (old arguments: the mode, the format). */
    public static VertexFormat.Mode modeOf(int glMode, VertexFormat format) {
        return Render1165.mode(glMode, format);
    }

    /** 1.16 {@code RenderType.mode()}: the GL constant. */
    public static int glMode(RenderType type) {
        return switch (type.mode()) {
            case LINES, DEBUG_LINES -> 1;
            case LINE_STRIP, DEBUG_LINE_STRIP -> 3;
            case TRIANGLES -> 4;
            case TRIANGLE_STRIP -> 5;
            case TRIANGLE_FAN -> 6;
            case QUADS -> 7;
        };
    }

    /**
     * Setting one of the removed shards on a builder (the rows keep the name {@code ignore}): the alpha, fog, diffuse lighting and shade model shards are
     * remembered for the state the builder makes.
     */
    public static RenderType.CompositeState.CompositeStateBuilder ignore(RenderType.CompositeState.CompositeStateBuilder builder, Object shard) {
        if (builder == null || !(shard instanceof AlphaStateShard1165 || shard instanceof FogStateShard1165 || shard instanceof DiffuseLightingStateShard1165
                || shard instanceof ShadeModelStateShard1165)) return builder;
        synchronized (PENDING) {
            Holder pending = PENDING.computeIfAbsent(builder, b -> new Holder());
            if (shard instanceof AlphaStateShard1165 alpha) pending.cutoff = alpha.cutoff;
            else if (shard instanceof DiffuseLightingStateShard1165 light) pending.diffuse = light.enabled;
            else if (shard instanceof ShadeModelStateShard1165 shade) pending.flat = !shade.smooth;
            else pending.fog = (FogStateShard1165) shard;
        }
        return builder;
    }

    // the removed shards' constants
    private static final AlphaStateShard1165 NO_ALPHA = new AlphaStateShard1165(0.0F);
    private static final AlphaStateShard1165 DEFAULT_ALPHA = new AlphaStateShard1165(0.003921569F);
    private static final AlphaStateShard1165 MIDWAY_ALPHA = new AlphaStateShard1165(0.5F);
    private static final ShadeModelStateShard1165 FLAT_SHADE = new ShadeModelStateShard1165(false);
    private static final ShadeModelStateShard1165 SMOOTH_SHADE = new ShadeModelStateShard1165(true);
    private static final DiffuseLightingStateShard1165 DIFFUSE_LIGHTING = new DiffuseLightingStateShard1165(true);
    private static final DiffuseLightingStateShard1165 NO_DIFFUSE_LIGHTING = new DiffuseLightingStateShard1165(false);
    private static final FogStateShard1165 NO_FOG = new FogStateShard1165("no_fog", () -> {}, () -> {});
    private static final FogStateShard1165 FOG = new FogStateShard1165("fog", () -> {}, () -> {});
    private static final FogStateShard1165 BLACK_FOG = new FogStateShard1165("black_fog", () -> {}, () -> {});

    public static AlphaStateShard1165 noAlpha() { return NO_ALPHA; }
    public static AlphaStateShard1165 defaultAlpha() { return DEFAULT_ALPHA; }
    public static AlphaStateShard1165 midwayAlpha() { return MIDWAY_ALPHA; }
    public static ShadeModelStateShard1165 flatShade() { return FLAT_SHADE; }
    public static ShadeModelStateShard1165 smoothShade() { return SMOOTH_SHADE; }
    public static DiffuseLightingStateShard1165 diffuseLighting() { return DIFFUSE_LIGHTING; }
    public static DiffuseLightingStateShard1165 noDiffuseLighting() { return NO_DIFFUSE_LIGHTING; }
    public static FogStateShard1165 noFog() { return NO_FOG; }
    public static FogStateShard1165 fog() { return FOG; }
    public static FogStateShard1165 blackFog() { return BLACK_FOG; }
}
