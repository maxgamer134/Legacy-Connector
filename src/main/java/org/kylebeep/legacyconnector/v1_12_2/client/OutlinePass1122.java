package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The second draw of a glowing entity. 1.12.2's RenderGlobal drew each of them once more into the outline's own picture, with {@code renderOutlines} set:
 * the renderer then draws what its outline is to follow, in the colour it gives {@code GlStateManager.enableOutlineMode}. The modern game takes the shape
 * off the one normal draw, which a legacy renderer's own render types do not offer. Render thread only.
 */
public final class OutlinePass1122 {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static boolean running;
    /** ARGB; the entity's team colour until the renderer gives one. */
    private static int colour, teamColour;

    private OutlinePass1122() {}

    /** The buffers for the normal draw of an entity given {@code buffers}: a glowing one's picture without its outline, which {@link #draw} makes. */
    public static MultiBufferSource picture(MultiBufferSource buffers) {
        if (!(buffers instanceof OutlineBufferSource)) return buffers;
        MultiBufferSource inner = RenderContext.behindOutline(buffers);
        return inner == null ? buffers : inner;
    }

    /** Runs {@code draw}, one whole draw of the entity by {@code renderer} in a frame of its own over the buffers it is given. */
    public static void draw(OutlineBufferSource outline, int team, RenderManager manager, Render<?> renderer, java.util.function.Consumer<MultiBufferSource> draw) {
        boolean outer = running;
        int outerColour = colour, outerTeam = teamColour;
        running = true;
        colour = teamColour = team | 0xFF000000;
        manager.setRenderOutlines(true);
        renderer.setRenderOutlines(true);
        try {
            draw.accept(type -> consumer(outline, type));
        } finally {
            renderer.setRenderOutlines(false);
            manager.setRenderOutlines(false);
            running = outer;
            colour = outerColour;
            teamColour = outerTeam;
        }
    }

    /** {@code GlStateManager.enableOutlineMode}: the one colour everything is drawn in now. */
    public static void colour(int rgb) {
        if (!running) return;
        RenderContext.flushPending(); // what waits was drawn in the colour before
        colour = rgb | 0xFF000000;
    }

    /** {@code GlStateManager.disableOutlineMode}. */
    public static void colourEnds() {
        if (!running) return;
        RenderContext.flushPending();
        colour = teamColour;
    }

    private static VertexConsumer consumer(OutlineBufferSource outline, RenderType type) {
        if (type.mode() != VertexFormat.Mode.QUADS) return new Shape(null, 0, false); // the outline's picture takes quads only
        boolean textured = type.format().contains(VertexFormatElement.UV0);
        ResourceLocation texture = textured && RenderContext.texture2dEnabled() ? RenderContext.texture() : null;
        RenderType shape = type.isOutline() ? type : type.outline().orElseGet(() -> RenderType.outline(texture == null ? WHITE : texture));
        outline.setColor(colour >> 16 & 255, colour >> 8 & 255, colour & 255, 255);
        return new Shape(outline.getBuffer(shape), colour, textured);
    }

    /** Position and texture place of every corner; the colour is the outline's. Without a target nothing is drawn. */
    record Shape(VertexConsumer to, int colour, boolean textured) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (to == null) return this;
            to.addVertex(x, y, z); // the source gives it the colour
            if (!textured) to.setUv(0.5F, 0.5F);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (to != null && textured) to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
