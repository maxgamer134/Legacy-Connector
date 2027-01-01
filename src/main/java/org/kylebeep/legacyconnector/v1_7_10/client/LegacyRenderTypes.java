package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Render types for legacy geometry drawn after {@code glDisable(GL_DEPTH_TEST)}: the entity types the emulation normally uses always
 * depth-test, so geometry a mod meant to draw over everything (Thaumcraft's Thaumonomicon tab icons at z = -80 behind the tab,
 * node reveal through walls) was hidden.
 */
public final class LegacyRenderTypes extends RenderType {
    /**
     * No depth test, for real: vanilla's NO_DEPTH_TEST (GL_ALWAYS) leaves the depth test as it finds it, relying on every
     * other type switching it off afterwards. Legacy code draws straight to GL as well (blits with GL_DEPTH_TEST on), and
     * geometry meant to ignore depth then failed against it (Thaumonomicon category icons behind their tabs).
     */
    private static final DepthTestStateShard LEGACY_NO_DEPTH = new DepthTestStateShard("legacyconnector_no_depth", 519) {
        @Override
        public void setupRenderState() {
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        }
    };

    /** The texture as the old game drew it: smoothed when its .mcmeta says {@code "blur"}, which a render type of today overrules at every draw. */
    private static TextureStateShard textured(ResourceLocation texture) {
        return new TextureStateShard(texture, false, false) {
            @Override
            public void setupRenderState() {
                super.setupRenderState();
                LegacyTextureFilters.applyFile(texture);
            }
        };
    }

    private LegacyRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
            Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }

    private static final Function<ResourceLocation, RenderType> CUTOUT_NO_DEPTH = Util.memoize(texture -> batchingClass(create(
            "legacyconnector_cutout_no_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .createCompositeState(true)), "WATER_MASK"));

    /**
     * Translucent textured geometry drawn in the world without depth test, lighting and lightmap (what 1.7.10 left on at the
     * block outline and RenderWorldLastEvent): the entity shader's directional light and lightmap darkened Thaumcraft's aspect icons
     * over an aura node to about 0.72 of their colour. The eyes shader is plain texture times vertex colour.
     */
    private static final Function<ResourceLocation, RenderType> TRANSLUCENT_UNLIT_NO_DEPTH = Util.memoize(texture -> batchingClass(create(
            "legacyconnector_translucent_unlit_no_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)), "WATER_MASK"));

    public static RenderType translucentUnlitNoDepth(ResourceLocation texture) {
        return TRANSLUCENT_UNLIT_NO_DEPTH.apply(texture);
    }

    private static final Function<ResourceLocation, RenderType> TRANSLUCENT_NO_DEPTH = Util.memoize(texture -> batchingClass(create(
            "legacyconnector_translucent_no_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true)), "WATER_MASK"));

    private static final RenderType UNTEXTURED_NO_DEPTH = batchingClass(create("legacyconnector_untextured_no_depth", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)), "WATER_MASK");

    /** Untextured geometry with GL_BLEND off: drawn solid whatever its alpha (GL 1.x blends only while GL_BLEND is on). */
    private static final RenderType UNTEXTURED_SOLID = create("legacyconnector_untextured_solid", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private static final RenderType UNTEXTURED_SOLID_NO_DEPTH = batchingClass(create("legacyconnector_untextured_solid_no_depth",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)), "WATER_MASK");

    public static RenderType untexturedSolid() {
        return UNTEXTURED_SOLID;
    }

    public static RenderType untexturedSolidNoDepth() {
        return UNTEXTURED_SOLID_NO_DEPTH;
    }

    /**
     * glBlendFunc(GL_SRC_ALPHA, GL_ONE) with a texture: additive light weighted by alpha (Thaumcraft's aura nodes, beams and
     * glows). The eyes type adds ONE, ONE and ignores alpha, so faint layers stacked into solid white.
     */
    private static final Function<ResourceLocation, RenderType> ADDITIVE_ALPHA = Util.memoize(texture -> create(
            "legacyconnector_additive_alpha", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    /**
     * glBlendFunc(GL_ONE, GL_ONE) with a texture in the world: glow layers of mob models. 1.7.10 drew them with its default alpha test
     * (texels below 0.1 alpha dropped), and such textures keep white RGB in their transparent texels; the eyes type adds ONE, ONE and
     * ignores alpha, so the whole model turned white. This type drops the transparent texels (the cutout shader) and adds the rest.
     */
    /**
     * Fog toward black while drawn. The cutout shader mixes distant fragments toward the fog colour; added (GL_ONE, GL_ONE) on top of the
     * model, the fog colour covered the whole silhouette of a mob's glow layer (an eyes texture is opaque black but for the eyes), so mobs
     * looked washed out and see-through at a distance. 1.12's eye layers asked for black fog for that reason (setupFogColor(true)), and
     * black fog is what additive light gets in fixed-function GL too: it fades to nothing.
     */
    private static final float[] SAVED_FOG = new float[4];
    private static final LayeringStateShard BLACK_FOG = new LayeringStateShard("legacyconnector_black_fog", () -> {
        float[] fog = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        SAVED_FOG[0] = fog[0];
        SAVED_FOG[1] = fog[1];
        SAVED_FOG[2] = fog[2];
        SAVED_FOG[3] = fog[3];
        com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(0.0F, 0.0F, 0.0F, fog[3]);
    }, () -> com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(SAVED_FOG[0], SAVED_FOG[1], SAVED_FOG[2], SAVED_FOG[3]));

    private static final Function<ResourceLocation, RenderType> ADDITIVE_CUTOUT = Util.memoize(texture -> create(
            "legacyconnector_additive_cutout", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(BLACK_FOG)
                    .createCompositeState(false)));

    public static RenderType additiveCutout(ResourceLocation texture) {
        return ADDITIVE_CUTOUT.apply(texture);
    }

    /**
     * The game's entity_translucent types, but drawn in the order the quads were given. Today's types sort them by distance; 1.7.10 and 1.12.2 never
     * did, and what a mod draws with blending on and depth writes shows it: a closed tube whose near side comes first let the sky through, because
     * the far side then failed the depth test. Sorted, the far side was drawn first and filled the see-through texels.
     */
    private static final java.util.function.BiFunction<ResourceLocation, Boolean, RenderType> TRANSLUCENT = Util.memoize((texture, cull) -> create(
            cull ? "legacyconnector_translucent_cull" : "legacyconnector_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            CompositeState.builder()
                    .setShaderState(cull ? RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER : RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(cull ? CULL : NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(true)));

    /** Blended textured geometry of legacy code, in its own order; {@code cull} as the game's entityTranslucentCull. */
    public static RenderType translucent(ResourceLocation texture, boolean cull) {
        return TRANSLUCENT.apply(texture, cull);
    }

    /** Blended untextured geometry of legacy code: the game's debug quads in the order they were given (see {@link #translucent}). */
    private static final RenderType UNTEXTURED = create("legacyconnector_untextured", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    public static RenderType untextured() {
        return UNTEXTURED;
    }

    /**
     * See-through armour: blended, and in front of the body it lies on like the game's own armour type. Not sorted by distance: the old game drew the
     * faces in the model's order, and they write depth.
     */
    private static final Function<ResourceLocation, RenderType> ARMOR_TRANSLUCENT = Util.memoize(texture -> create(
            "legacyconnector_armor_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(true)));

    /** {@code texture}, {@code worn}: in front of the body, as {@link #armorTranslucent}. */
    private record ShiningKey(ResourceLocation texture, boolean worn) {}

    private static final Function<ShiningKey, RenderType> SHINING = Util.memoize(key -> create(
            "legacyconnector_shining_overlay", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(textured(key.texture()))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLayeringState(key.worn() ? VIEW_OFFSET_Z_LAYERING : NO_LAYERING)
                    .createCompositeState(true)));

    /** A blended part of a model that shines by itself, under a shader pack: blended by its alpha, drawn with the pack's program for glowing eyes. */
    static RenderType shining(ResourceLocation texture, boolean worn) {
        return SHINING.apply(new ShiningKey(texture, worn));
    }

    /** What the game draws armour with, a little nearer to the viewer ({@link RenderContext#setOverSkin}). */
    static void nearer(boolean on) {
        if (on) VIEW_OFFSET_Z_LAYERING.setupRenderState();
        else VIEW_OFFSET_Z_LAYERING.clearRenderState();
    }

    public static RenderType armorTranslucent(ResourceLocation texture) {
        return ARMOR_TRANSLUCENT.apply(texture);
    }

    private static final Function<ResourceLocation, RenderType> ADDITIVE_ALPHA_NO_DEPTH = Util.memoize(texture -> batchingClass(create(
            "legacyconnector_additive_alpha_no_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(textured(texture))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEGACY_NO_DEPTH)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)), "WATER_MASK"));

    /**
     * Additive (GL_SRC_ALPHA, GL_ONE) textured geometry in screens: the eyes shader applies the world's fog, which at GUI
     * depths faded it to black (Thaumcraft's glowing aspect icons in the Thaumonomicon).
     */
    private static final Function<ResourceLocation, RenderType> GUI_ADDITIVE = Util.memoize(texture -> create(
            "legacyconnector_gui_additive", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    /** Legacy GL_GREATER 0.1 depth mask, alpha-tested after texture and vertex/global color modulation. */
    private static final Function<ResourceLocation, RenderType> GUI_DEPTH_MASK = Util.memoize(texture -> create(
            "legacyconnector_gui_depth_mask", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(LegacyDepthMaskShader::get))
                    .setTextureState(textured(texture))
                    .setCullState(NO_CULL)
                    .createCompositeState(false)));

    static RenderType guiDepthMask(ResourceLocation texture) {
        return GUI_DEPTH_MASK.apply(texture);
    }

    /** Unlit textured geometry in screens with GL lighting off (alpha blended): no entity shading, no world fog. */
    private static final Function<ResourceLocation, RenderType> GUI_UNLIT = Util.memoize(texture -> create(
            "legacyconnector_gui_unlit", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false)));

    /** {@link #guiUnlit} with GL_BLEND off: texels drawn opaque (the shader still drops those below 0.1 alpha, the legacy alpha test's default). */
    private static final Function<ResourceLocation, RenderType> GUI_UNLIT_SOLID = Util.memoize(texture -> create(
            "legacyconnector_gui_unlit_solid", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false)));

    public static RenderType guiUnlitSolid(ResourceLocation texture) {
        return GUI_UNLIT_SOLID.apply(texture);
    }

    /** Unlit screen quads keep their original blend mode with legacy depth disabled. */
    private static final Function<ResourceLocation, RenderType> GUI_UNLIT_NO_DEPTH_BLEND = Util.memoize(texture -> guiUnlitNoDepthType(texture, true));
    private static final Function<ResourceLocation, RenderType> GUI_UNLIT_NO_DEPTH_SOLID = Util.memoize(texture -> guiUnlitNoDepthType(texture, false));

    private static RenderType guiUnlitNoDepthType(ResourceLocation texture, boolean blend) {
        // POSITION_TEX_COLOR discards alpha below 0.1, the same cutoff as the former entity cutout shader.
        return batchingClass(create("legacyconnector_gui_unlit_no_depth", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
                1536, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                        .setTextureState(textured(texture))
                        .setTransparencyState(blend ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEGACY_NO_DEPTH)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)), "WATER_MASK");
    }

    public static RenderType guiUnlitNoDepth(ResourceLocation texture, boolean blend) {
        return (blend ? GUI_UNLIT_NO_DEPTH_BLEND : GUI_UNLIT_NO_DEPTH_SOLID).apply(texture);
    }

    private static RenderType legacyLines(boolean depthTest) {
        return legacyLines(depthTest, false, java.util.OptionalDouble.empty(), TRANSLUCENT_TRANSPARENCY);
    }

    private static RenderType legacyLines(boolean depthTest, boolean depthWrite, java.util.OptionalDouble width, TransparencyStateShard blending) {
        return create(depthTest ? "legacyconnector_lines" : "legacyconnector_lines_no_depth", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(width))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(blending)
                        .setWriteMaskState(depthWrite ? COLOR_DEPTH_WRITE : COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .setDepthTestState(depthTest ? LEQUAL_DEPTH_TEST : LEGACY_NO_DEPTH)
                        .createCompositeState(false));
    }

    private static final RenderType LINES = batchingClass(legacyLines(true), "LINES");
    private static final RenderType LINES_IN_DEPTH = batchingClass(
            legacyLines(true, true, java.util.OptionalDouble.empty(), TRANSLUCENT_TRANSPARENCY), "LINES");
    private static final RenderType LINES_NO_DEPTH = batchingClass(legacyLines(false), "WATER_MASK");

    /**
     * Iris's batched entity rendering (with a shader pack) draws render types sorted by a class it derives from vanilla state
     * shards: vanilla's no-depth types (NO_DEPTH_TEST) and "lines" are drawn after everything else. The legacy no-depth types use
     * a state shard of their own and the lines type another name, so they fell into the opaque or general translucent class and
     * were drawn before geometry they were meant to cover. They get the class of their vanilla counterparts.
     */
    private static RenderType batchingClass(RenderType type, String irisClass) {
        org.kylebeep.legacyconnector.compat.IrisState.setBatchingClass(type, irisClass);
        return type;
    }

    // ---------------------------------------------------------------- shader packs (Iris)
    // Iris picks a gbuffers program by the shader a render type sets (GameRenderer's getters, which it overrides) and the phase.
    // The emulation's normal types use the entity shaders, which Iris maps to gbuffers_entities / gbuffers_block (lit, shadowed,
    // fogged as a solid object). With a shader pack in use, legacy geometry that is not an object takes the shader of its vanilla
    // equivalent instead: sky geometry the position_tex_color / position_color shaders (gbuffers_skytextured / skybasic during
    // the sky phase), particles the particle shader (gbuffers_particles / weather), additive glows the beacon beam shader
    // (gbuffers_beaconbeam in every phase; the eyes shader becomes the lit gbuffers_block while block entities draw).

    /** Legacy sky geometry: unlit, no depth writes (1.7.10's renderSky ran with glDepthMask(false)). */
    private static final java.util.function.BiFunction<ResourceLocation, Boolean, RenderType> SKY_TEXTURED = Util.memoize((texture, blend) -> create(
            "legacyconnector_sky_textured", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(blend ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    private static final RenderType SKY_UNTEXTURED = create("legacyconnector_sky_untextured", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Legacy particles as vanilla's particle sheets draw: the particle shader, lightmap, depth writes, both sides. */
    private static final java.util.function.BiFunction<ResourceLocation, Boolean, RenderType> PARTICLE = Util.memoize((texture, blend) -> create(
            "legacyconnector_particle", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS, 1536, false, blend,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getParticleShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(blend ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .createCompositeState(false)));

    private record GlowKey(ResourceLocation texture, boolean alphaWeighted, boolean depthTest) {}

    /** Additive light (GL_SRC_ALPHA or GL_ONE, GL_ONE) through the beacon beam shader: no depth writes, both sides. */
    private static final Function<GlowKey, RenderType> GLOW = Util.memoize(k -> {
        RenderType type = create(k.depthTest() ? "legacyconnector_glow" : "legacyconnector_glow_no_depth", DefaultVertexFormat.BLOCK,
                VertexFormat.Mode.QUADS, 1536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_BEACON_BEAM_SHADER)
                        .setTextureState(textured(k.texture()))
                        .setTransparencyState(k.alphaWeighted() ? LIGHTNING_TRANSPARENCY : ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(k.depthTest() ? LEQUAL_DEPTH_TEST : LEGACY_NO_DEPTH)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
        return k.depthTest() ? type : batchingClass(type, "WATER_MASK");
    });

    public static RenderType skyTextured(ResourceLocation texture, boolean blend) {
        return SKY_TEXTURED.apply(texture, blend);
    }

    public static RenderType skyUntextured() {
        return SKY_UNTEXTURED;
    }

    /** {@link #skyUntextured()} with GL_FOG on: the sky fog applies (see LegacySkyFogShader). */
    private static final RenderType SKY_UNTEXTURED_FOGGED = create("legacyconnector_sky_untextured_fogged", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(LegacySkyFogShader::get))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static RenderType skyUntexturedFogged() {
        return LegacySkyFogShader.available() ? SKY_UNTEXTURED_FOGGED : SKY_UNTEXTURED;
    }

    /** Sky fog the sky renderer set itself (LegacyFog.SkyFog), or the frame's when null. A few looks per frame: kept in a small cache. */
    private static final java.util.Map<LegacyFog.SkyFog, RenderType> SKY_FOGGED_BY = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(16, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<LegacyFog.SkyFog, RenderType> eldest) {
                    return size() > 32;
                }
            });

    private static final float[] SAVED_SKY_FOG = new float[6];

    public static RenderType skyUntexturedFogged(LegacyFog.SkyFog fog) {
        if (fog == null || !LegacySkyFogShader.available()) return skyUntexturedFogged();
        return SKY_FOGGED_BY.computeIfAbsent(fog, f -> create("legacyconnector_sky_untextured_fogged_own", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(LegacySkyFogShader::get))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setTexturingState(new TexturingStateShard("legacyconnector_sky_own_fog", () -> {
                            float[] c = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
                            System.arraycopy(c, 0, SAVED_SKY_FOG, 0, 4);
                            SAVED_SKY_FOG[4] = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
                            SAVED_SKY_FOG[5] = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(f.r(), f.g(), f.b(), f.a());
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(f.start());
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(f.end());
                        }, () -> {
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(SAVED_SKY_FOG[0], SAVED_SKY_FOG[1], SAVED_SKY_FOG[2], SAVED_SKY_FOG[3]);
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(SAVED_SKY_FOG[4]);
                            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(SAVED_SKY_FOG[5]);
                        }))
                        .createCompositeState(false)));
    }

    private static final RenderType SKY_UNTEXTURED_ADDITIVE = skyUntexturedAdditive("legacyconnector_sky_untextured_additive", ADDITIVE_TRANSPARENCY);
    private static final RenderType SKY_UNTEXTURED_ADDITIVE_ALPHA = skyUntexturedAdditive("legacyconnector_sky_untextured_additive_alpha", LIGHTNING_TRANSPARENCY);

    private static RenderType skyUntexturedAdditive(String name, TransparencyStateShard transparency) {
        return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(transparency)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }

    /** Untextured sky geometry blended with GL_ONE (GL_SRC_ALPHA, GL_ONE when {@code alpha}): no depth writes, as every 1.7.10 sky. */
    public static RenderType skyUntexturedAdditive(boolean alpha) {
        return alpha ? SKY_UNTEXTURED_ADDITIVE_ALPHA : SKY_UNTEXTURED_ADDITIVE;
    }

    /**
     * Textured sky geometry blended with GL_ONE (moons, star boxes, glows): the sky's unfogged position_tex_color shader, no depth writes.
     * The world's additive types fog it: at 100 blocks, past the fog of a short render distance, a night moon added nothing.
     */
    private static final java.util.function.BiFunction<ResourceLocation, Boolean, RenderType> SKY_TEXTURED_ADDITIVE = Util.memoize((texture, alpha) -> create(
            "legacyconnector_sky_textured_additive", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(textured(texture))
                    .setTransparencyState(alpha ? LIGHTNING_TRANSPARENCY : ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    public static RenderType skyTexturedAdditive(ResourceLocation texture, boolean alpha) {
        return SKY_TEXTURED_ADDITIVE.apply(texture, alpha);
    }

    /**
     * Additive light of an item in the world, under a shader pack: as {@link #GLOW}, through the shader of glowing eyes. Iris draws that with the
     * pack's program for eyes (gbuffers_spidereyes), in the hand too, which adds the colour unlit and uncut.
     */
    private static final Function<GlowKey, RenderType> ITEM_GLOW = Util.memoize(k -> {
        RenderType type = create(k.depthTest() ? "legacyconnector_item_glow" : "legacyconnector_item_glow_no_depth", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(textured(k.texture()))
                        .setTransparencyState(k.alphaWeighted() ? LIGHTNING_TRANSPARENCY : ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(k.depthTest() ? LEQUAL_DEPTH_TEST : LEGACY_NO_DEPTH)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
        return k.depthTest() ? type : batchingClass(type, "WATER_MASK");
    });

    static RenderType itemGlow(ResourceLocation texture, boolean alphaWeighted, boolean depthTest) {
        return ITEM_GLOW.apply(new GlowKey(texture, alphaWeighted, depthTest));
    }

    public static RenderType particle(ResourceLocation texture, boolean blend) {
        return PARTICLE.apply(texture, blend);
    }

    /** Additive textured light under a shader pack; {@code alphaWeighted}: GL_SRC_ALPHA, GL_ONE rather than GL_ONE, GL_ONE. */
    public static RenderType glow(ResourceLocation texture, boolean alphaWeighted, boolean depthTest) {
        return GLOW.apply(new GlowKey(texture, alphaWeighted, depthTest));
    }

    private static final java.util.Map<Integer, RenderType> WIDE_LINES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * GL_LINES in the world (the vanilla line shader widens them in screen space); {@code width}: the pixels glLineWidth asked for, or 0
     * for the layer's default when the mod set none. A thin white core drawn over a wide coloured line needs the two widths (Advanced
     * Lightsabers' force lightning came out plain white).
     * {@code additive}: blended as light, GL_ONE, GL_ONE, or with {@code alphaWeighted} GL_SRC_ALPHA, GL_ONE.
     */
    public static RenderType lines(boolean depthTest, float width, boolean additive, boolean alphaWeighted) {
        return lines(depthTest, false, width, additive, alphaWeighted);
    }

    /**
     * {@code depthWrite}: the lines stand in the depth buffer as any GL primitive did under {@code glDepthMask(true)}, so that a face drawn after them
     * along the same edge does not cover them (the pale edges of ChromatiCraft's avolite lamps). GL never wrote depth with the depth test off.
     */
    public static RenderType lines(boolean depthTest, boolean depthWrite, float width, boolean additive, boolean alphaWeighted) {
        boolean writes = depthTest && depthWrite;
        if (width <= 0 && !additive) return !depthTest ? LINES_NO_DEPTH : writes ? LINES_IN_DEPTH : LINES;
        int quarters = width <= 0 ? 0 : Math.max(4, Math.min(64, Math.round(width * 4)));
        int blending = !additive ? 0 : alphaWeighted ? 1 : 2;
        // (a width of exactly 1 would set nothing: LineStateShard leaves the current width then)
        return WIDE_LINES.computeIfAbsent((quarters * 3 + blending) * 3 + (writes ? 2 : depthTest ? 1 : 0),
                k -> batchingClass(legacyLines(depthTest, writes,
                        quarters == 0 ? java.util.OptionalDouble.empty() : java.util.OptionalDouble.of(Math.max(quarters / 4.0, 1.001)),
                        blending == 0 ? TRANSLUCENT_TRANSPARENCY : blending == 1 ? LIGHTNING_TRANSPARENCY : ADDITIVE_TRANSPARENCY),
                        depthTest ? "LINES" : "WATER_MASK"));
    }

    public static RenderType guiUnlit(ResourceLocation texture) {
        return GUI_UNLIT.apply(texture);
    }

    public static RenderType guiAdditive(ResourceLocation texture) {
        return GUI_ADDITIVE.apply(texture);
    }

    public static RenderType additiveAlpha(ResourceLocation texture, boolean depthTest) {
        return depthTest ? ADDITIVE_ALPHA.apply(texture) : ADDITIVE_ALPHA_NO_DEPTH.apply(texture);
    }

    public static RenderType cutoutNoDepth(ResourceLocation texture) {
        return CUTOUT_NO_DEPTH.apply(texture);
    }

    public static RenderType translucentNoDepth(ResourceLocation texture) {
        return TRANSLUCENT_NO_DEPTH.apply(texture);
    }

    public static RenderType untexturedNoDepth() {
        return UNTEXTURED_NO_DEPTH;
    }
}
