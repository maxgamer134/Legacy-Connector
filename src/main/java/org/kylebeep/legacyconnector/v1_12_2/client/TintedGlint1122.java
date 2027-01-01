package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * The enchantment glint in a colour. 1.12.2 drew the item glint as a grey texture tinted 0x8040CC by the vertex colour, and coremods replaced that
 * constant with a colour of their own (RenderItem.renderEffect, {@code CoremodSitesR8A1122.GLINT_TINT}). 1.21's glint types take no vertex colour and
 * have the purple baked into the texture, so each one (item, translucent item, entity, direct entity) has a copy here: the same states, the
 * {@code legacyconnector:tinted_glint} shader (vanilla's glint shader that also multiplies by vertex colour / 0x8040CC, so the legacy colour gives
 * the legacy look) and the {@code POSITION_TEX_COLOR} format. The copies are fixed buffers of the game's buffer source, flushed right after their
 * vanilla counterparts (so the glint's equal depth test still meets the item, as vanilla's does). Used only while a hook answers another colour, not
 * under a shader pack (whose programs replace vanilla's glint shaders, not this one).
 */
public final class TintedGlint1122 extends RenderType {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render");

    private static volatile ShaderInstance shader;
    /** Set once the copies were made fixed buffers of the game's buffer source; never used otherwise (a shared buffer could be cut off). */
    private static volatile boolean registered;

    private TintedGlint1122(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }

    /** The tinted program, or vanilla's glint program while it is not loaded (same attribute order: position, uv; the colour is then ignored). */
    private static final ShaderStateShard TINTED_SHADER = new ShaderStateShard(() -> {
        ShaderInstance current = shader;
        return current != null ? current : GameRenderer.getRendertypeGlintShader();
    });

    private static RenderType copy(String name, ResourceLocation texture, TexturingStateShard texturing, OutputStateShard output) {
        return copy(name, texture, texturing, output, NO_LAYERING);
    }

    private static RenderType copy(String name, ResourceLocation texture, TexturingStateShard texturing, OutputStateShard output, LayeringStateShard layering) {
        CompositeState.CompositeStateBuilder state = CompositeState.builder()
                .setShaderState(TINTED_SHADER)
                .setTextureState(new TextureStateShard(texture, true, false))
                .setWriteMaskState(COLOR_WRITE)
                .setCullState(NO_CULL)
                .setDepthTestState(EQUAL_DEPTH_TEST)
                .setTransparencyState(GLINT_TRANSPARENCY)
                .setLayeringState(layering)
                .setTexturingState(texturing);
        if (output != null) state.setOutputState(output);
        return create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false, state.createCompositeState(false));
    }

    private static final RenderType GLINT = copy("legacyconnector_tinted_glint", ItemRenderer.ENCHANTED_GLINT_ITEM, GLINT_TEXTURING, null);
    private static final RenderType GLINT_TRANSLUCENT = copy("legacyconnector_tinted_glint_translucent", ItemRenderer.ENCHANTED_GLINT_ITEM, GLINT_TEXTURING,
            ITEM_ENTITY_TARGET);
    private static final RenderType ENTITY_GLINT = copy("legacyconnector_tinted_entity_glint", ItemRenderer.ENCHANTED_GLINT_ENTITY, ENTITY_GLINT_TEXTURING,
            ITEM_ENTITY_TARGET);
    private static final RenderType ENTITY_GLINT_DIRECT = copy("legacyconnector_tinted_entity_glint_direct", ItemRenderer.ENCHANTED_GLINT_ENTITY,
            ENTITY_GLINT_TEXTURING, null);
    private static final RenderType ARMOR_GLINT = copy("legacyconnector_tinted_armor_glint", ItemRenderer.ENCHANTED_GLINT_ENTITY, ENTITY_GLINT_TEXTURING, null,
            VIEW_OFFSET_Z_LAYERING);

    /** The copy of a vanilla glint type (item, translucent item, entity, direct entity), or null for any other type. */
    private static RenderType counterpart(RenderType type) {
        if (type == RenderType.glint()) return GLINT;
        if (type == RenderType.glintTranslucent()) return GLINT_TRANSLUCENT;
        if (type == RenderType.entityGlint()) return ENTITY_GLINT;
        if (type == RenderType.entityGlintDirect()) return ENTITY_GLINT_DIRECT;
        if (type == RenderType.armorEntityGlint()) return ARMOR_GLINT;
        return null;
    }

    /**
     * The tinted copy to draw a vanilla glint type into {@code source} with, or null to draw vanilla's: not a glint type, the copies are not fixed
     * buffers or their program is missing, a shader pack replaces the core shaders (the level render; a screen keeps the tint), or the source is not the game's own (only there are the copies fixed buffers).
     */
    public static RenderType tinted(RenderType type, MultiBufferSource source) {
        if (!registered || shader == null || source == null) return null;
        RenderType copy = counterpart(type);
        if (copy == null) return null;
        var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers();
        if (source != buffers.bufferSource() && source != buffers.outlineBufferSource()) return null;
        if (org.kylebeep.legacyconnector.compat.IrisState.overridingShaders()) return null;
        return copy;
    }

    /** After {@code source} drew a vanilla glint type: its tinted copy too, at the same point of the frame. */
    public static void endBatch(MultiBufferSource.BufferSource source, RenderType type) {
        if (!registered || source == null) return;
        RenderType copy = counterpart(type);
        if (copy != null) source.endBatch(copy);
    }

    /** A consumer of a tinted copy that gives every vertex the hook's colour (the item renderer passes the item's tint, meant for the model). */
    public static VertexConsumer consumer(VertexConsumer delegate, int argb) {
        return new Tint(delegate, argb);
    }

    // ------------------------------------------------------------------ registration (mod bus, client)

    /** The copies as fixed buffers of the game's buffer source (RenderBuffers is made once, while the game starts). */
    static void registerBuffers(RegisterRenderBuffersEvent event) {
        try {
            event.registerRenderBuffer(GLINT);
            event.registerRenderBuffer(GLINT_TRANSLUCENT);
            event.registerRenderBuffer(ENTITY_GLINT);
            event.registerRenderBuffer(ENTITY_GLINT_DIRECT);
            event.registerRenderBuffer(ARMOR_GLINT);
            registered = true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not register the tinted glint buffers; coremod glint colours stay vanilla", e);
        }
    }

    static void registerShader(RegisterShadersEvent event) {
        shader = null; // a resource reload closes the previous program
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("legacyconnector", "tinted_glint"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not load the tinted glint shader; coremod glint colours stay vanilla", e);
        }
    }

    /** Forwards everything but the colour, which is the hook's for every vertex (set with the position, as the format needs one per vertex). */
    private static final class Tint implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int argb, r, g, b, a;

        Tint(VertexConsumer delegate, int argb) {
            this.delegate = delegate;
            this.argb = argb;
            this.a = argb >>> 24;
            this.r = argb >> 16 & 255;
            this.g = argb >> 8 & 255;
            this.b = argb & 255;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            delegate.setColor(r, g, b, a);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            delegate.addVertex(x, y, z, argb, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this; // set with the position
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
