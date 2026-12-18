package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Render types a 1.16 mod builds itself. 1.16 drew them with the fixed-function pipeline: a {@code CompositeState} had no shader, the draw mode was a
 * GL constant, and alpha test, shade model, diffuse lighting and fog were state shards. 1.17 draws everything with a shader and dropped those shards.
 * <ul>
 *   <li>Every {@code CompositeState} a 1.16 mod builds ({@link #composite}) gets a shader shard whose shader is chosen once the state meets its vertex
 *       format in {@link #create}: the core shader 1.17's own code uses with that format (entity and block formats: the translucent entity and block
 *       shaders, which also cut out transparent pixels).</li>
 *   <li>The draw mode is converted to {@code VertexFormat.Mode} ({@link #create}, {@link #modeOf} for {@code new RenderType(...)}); {@link #glMode}
 *       answers 1.16's {@code mode()}.</li>
 *   <li>The four removed shards stand in as shards ({@code AlphaStateShard1165}, ...). The builder remembers the alpha and fog shards set on it: a
 *       cut-off picks a shader that discards below a matching threshold where vanilla has one (block format: cutout below 0.1, cutout mipped below
 *       0.5), and the fog shard runs around the type's draws (no fog, black fog, or the mod's own shard). An entity-format type without the lightmap
 *       draws fullbright as in 1.16: the emissive entity shader with diffuse lighting, the eyes shader without. Otherwise diffuse lighting and the
 *       shade model have no counterpart (the core shaders light and interpolate by themselves).</li>
 * </ul>
 */
public final class RenderTypes1165 {
    private RenderTypes1165() {}

    /** The shader of a legacy state, filled in when the state meets its format, and the removed shards the builder was given. */
    static final class Holder {
        volatile Supplier<ShaderInstance> shader;
        float cutoff;
        FogStateShard1165 fog;
        boolean diffuse;
    }

    /** The alpha and fog shards set on a builder that has not made its state yet. */
    private static final Map<RenderType.CompositeState.CompositeStateBuilder, Holder> PENDING = Collections.synchronizedMap(new WeakHashMap<>());

    static final class LegacyShader extends RenderStateShard.ShaderStateShard {
        final Holder holder;

        LegacyShader(Holder holder) {
            super(() -> {
                Supplier<ShaderInstance> s = holder.shader;
                return s != null ? s.get() : GameRenderer.getPositionTexColorShader();
            });
            this.holder = holder;
        }

        private float savedFogStart;
        private float[] savedFogColor;

        @Override
        public void setupRenderState() {
            super.setupRenderState();
            FogStateShard1165 fog = holder.fog;
            if (fog == null || fog == FOG) return;
            if (fog == NO_FOG) {
                savedFogStart = RenderSystem.getShaderFogStart();
                RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            } else if (fog == BLACK_FOG) {
                savedFogColor = RenderSystem.getShaderFogColor().clone();
                RenderSystem.setShaderFogColor(0.0F, 0.0F, 0.0F, savedFogColor.length > 3 ? savedFogColor[3] : 1.0F);
            } else {
                fog.setupRenderState();
            }
        }

        @Override
        public void clearRenderState() {
            FogStateShard1165 fog = holder.fog;
            if (fog == NO_FOG) RenderSystem.setShaderFogStart(savedFogStart);
            else if (fog == BLACK_FOG && savedFogColor != null) RenderSystem.setShaderFogColor(savedFogColor[0], savedFogColor[1], savedFogColor[2], savedFogColor[3]);
            else if (fog != null && fog != FOG) fog.clearRenderState();
            super.clearRenderState();
        }
    }

    private static final Map<RenderType.CompositeState, Holder> SHADERS = Collections.synchronizedMap(new WeakHashMap<>());

    public static RenderType.CompositeState composite(RenderType.CompositeState.CompositeStateBuilder builder, boolean outline) {
        Holder holder = holderOf(builder);
        RenderType.CompositeState state = builder.setShaderState(new LegacyShader(holder)).createCompositeState(outline);
        SHADERS.put(state, holder);
        return state;
    }

    public static RenderType.CompositeState composite(RenderType.CompositeState.CompositeStateBuilder builder, RenderType.OutlineProperty outline) {
        Holder holder = holderOf(builder);
        RenderType.CompositeState state = builder.setShaderState(new LegacyShader(holder)).createCompositeState(outline);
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

    static Holder holderForTest(RenderType.CompositeState state) {
        return SHADERS.get(state);
    }

    /** A fresh holder that takes over what was set on the builder (a builder can make several states: it keeps its shards). */
    private static Holder holderOf(RenderType.CompositeState.CompositeStateBuilder builder) {
        Holder holder = new Holder();
        Holder pending = PENDING.get(builder);
        if (pending != null) {
            holder.cutoff = pending.cutoff;
            holder.fog = pending.fog;
            holder.diffuse = pending.diffuse;
        }
        return holder;
    }

    private static void bind(RenderType.CompositeState state, VertexFormat format) {
        Holder holder = SHADERS.get(state);
        if (holder == null || holder.shader != null) return;
        if (format == DefaultVertexFormat.NEW_ENTITY && !lightmapOn(state)) {
            // 1.16 drew such a type fullbright; the entity shader would read whatever texture is left on the lightmap slot (black)
            holder.shader = holder.diffuse ? GameRenderer::getRendertypeEntityTranslucentEmissiveShader : GameRenderer::getRendertypeEyesShader;
        } else {
            holder.shader = shaderFor(format, holder.cutoff);
        }
    }

    private static volatile java.lang.reflect.Field lightmapField;
    private static volatile java.lang.reflect.Field enabledField;
    private static volatile boolean reflectionFailed;

    /** Whether the state's lightmap shard is on (1.21.1 keeps it private); true when it cannot be read. */
    static boolean lightmapOn(RenderType.CompositeState state) {
        if (reflectionFailed) return true;
        try {
            if (lightmapField == null) {
                java.lang.reflect.Field l = RenderType.CompositeState.class.getDeclaredField("lightmapState");
                l.setAccessible(true);
                java.lang.reflect.Field e = RenderStateShard.BooleanStateShard.class.getDeclaredField("enabled");
                e.setAccessible(true);
                enabledField = e;
                lightmapField = l;
            }
            Object shard = lightmapField.get(state);
            return shard == null || enabledField.getBoolean(shard);
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            return true;
        }
    }

    static Supplier<ShaderInstance> shaderFor(VertexFormat format) {
        return shaderFor(format, 0.0F);
    }

    /**
     * The core shader for a format and 1.16 alpha cut-off. Block format: cutout mipped discards below 0.5 (1.16's midway alpha), cutout below 0.1 (the
     * default alpha of 1/255 is closest to it), translucent discards nothing. The entity shaders already discard below 0.1.
     */
    static Supplier<ShaderInstance> shaderFor(VertexFormat format, float cutoff) {
        if (format == DefaultVertexFormat.NEW_ENTITY) return GameRenderer::getRendertypeEntityTranslucentShader;
        if (format == DefaultVertexFormat.BLOCK) {
            if (cutoff >= 0.5F) return GameRenderer::getRendertypeCutoutMippedShader;
            if (cutoff > 0.0F) return GameRenderer::getRendertypeCutoutShader;
            return GameRenderer::getRendertypeTranslucentShader;
        }
        if (format == DefaultVertexFormat.PARTICLE) return GameRenderer::getParticleShader;
        Supplier<ShaderInstance> core = Render1165.shaderFor(format);
        return core != null ? core : GameRenderer::getPositionTexColorShader;
    }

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
     * Setting one of the removed shards on a builder (the rows keep the name {@code ignore}): the alpha, fog and diffuse lighting shards are remembered
     * for the state the builder makes; the shade model has nothing to set.
     */
    public static RenderType.CompositeState.CompositeStateBuilder ignore(RenderType.CompositeState.CompositeStateBuilder builder, Object shard) {
        if (builder == null || !(shard instanceof AlphaStateShard1165 || shard instanceof FogStateShard1165 || shard instanceof DiffuseLightingStateShard1165)) return builder;
        synchronized (PENDING) {
            Holder pending = PENDING.computeIfAbsent(builder, b -> new Holder());
            if (shard instanceof AlphaStateShard1165 alpha) pending.cutoff = alpha.cutoff;
            else if (shard instanceof DiffuseLightingStateShard1165 light) pending.diffuse = light.enabled;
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
