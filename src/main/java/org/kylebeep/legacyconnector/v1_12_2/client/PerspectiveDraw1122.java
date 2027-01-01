package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;

/**
 * Baked models that draw their item inside {@code handlePerspective} (MDXLib's item renderers: AVP's guns, tools, spawn
 * items and block items): 1.12 called it in the middle of {@code RenderItem}, with GL ready to draw. The game asks for the
 * transform where nothing can be drawn, so the item draw's buffers are noted around {@code ItemRenderer.render} and opened
 * as a legacy render frame for a mod's own perspective handler (#337).
 *
 * <p>The same holds for a model's {@code getQuads}: 1.12 asked it for an item's quads in the middle of {@code RenderItem},
 * and some models draw the item right there and return no quads (iChunUtil's {@code ModelBaseWrapper}: PortalGun's guns
 * were invisible, #397). The quad queries of a mod's own item model therefore run inside a render frame too, and with the shared
 * Tessellator begun, as RenderItem.renderModel had it: a model that draws ends that draw first and begins it again afterwards
 * (guns threw "Not building!" and were not drawn).
 */
public final class PerspectiveDraw1122 {
    private record Draw(MultiBufferSource buffers, int light, int overlay) {}

    private static Draw current; // item drawing happens on the render thread only
    private static final ClassValue<Boolean> OWN_HANDLER = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                var declared = org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "handlePerspective", ItemCameraTransforms.TransformType.class);
                return !declared.getName().startsWith("legacyconnector.") && !declared.getName().startsWith("org.kylebeep.");
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                return false;
            }
        }
    };

    private static final ClassValue<Boolean> OWN_QUADS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                var declared = org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "getQuads", IBlockState.class, EnumFacing.class, long.class);
                return !declared.getName().startsWith("legacyconnector.") && !declared.getName().startsWith("org.kylebeep.");
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                return false;
            }
        }
    };

    private PerspectiveDraw1122() {}

    /** Runs the modern loop over a legacy model's item quads, inside a render frame on {@code pose} when the quads come from the mod's own code. */
    public static void quads(Models1122.ModernView view, PoseStack pose, Runnable loop) {
        Draw draw = current;
        if (draw == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() || !OWN_QUADS.get(view.mcc$legacy().getClass())) {
            asked(view.mcc$legacy(), loop); // asked by a mod that draws the model itself
            return;
        }
        RenderContext.beginItem(pose, draw.buffers, draw.light, draw.overlay);
        try {
            RenderContext.bindTexture(TextureAtlas.LOCATION_BLOCKS);
            asked(view.mcc$legacy(), loop);
        } finally {
            RenderContext.endItem();
        }
    }

    /**
     * Runs a loop over an item model's quads as RenderItem.renderModel did: between the begin and the draw of the shared Tessellator, so what the
     * model adds to it is drawn too. One that is open already stays as it is.
     */
    public static void asked(IBakedModel legacy, Runnable loop) {
        if (legacy == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() || !OWN_QUADS.get(legacy.getClass())) {
            loop.run();
            return;
        }
        var tessellator = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
        if (tessellator.getBuffer().isDrawing) {
            loop.run();
            return;
        }
        tessellator.getBuffer().mcc$open();
        try {
            loop.run();
            if (tessellator.getBuffer().isDrawing) tessellator.draw();
        } finally {
            // a draw the model began and never finished must not make the next one fail with "Already building!"
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
        }
    }

    /** Runs a modern item draw with its buffers known to perspective handlers. */
    public static void during(MultiBufferSource buffers, int light, int overlay, Runnable draw) {
        Draw outer = current;
        current = new Draw(buffers, light, overlay);
        try {
            draw.run();
        } finally {
            current = outer;
        }
    }

    /** Calls the model's perspective handler, inside a render frame on {@code pose} when it is the mod's own and an item is being drawn. */
    static <T> T perspective(IBakedModel legacy, PoseStack pose, java.util.function.Supplier<T> call) {
        Draw draw = current;
        if (draw == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() || !OWN_HANDLER.get(legacy.getClass())) return call.get();
        RenderContext.beginItem(pose, draw.buffers, draw.light, draw.overlay);
        try {
            RenderContext.bindTexture(TextureAtlas.LOCATION_BLOCKS); // 1.12's RenderItem had the block atlas bound
            return call.get();
        } catch (RuntimeException | LinkageError failure) {
            RenderContext.failed(); // caught by the caller
            throw failure;
        } finally {
            RenderContext.endItem();
        }
    }
}
