package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.core.client.TranslatedRenderGuard;

/**
 * The two parts of 1.14's living entity render that a renderer could override and 1.15 wrote into {@code render}: {@code renderModel(entity, 6 floats)} and
 * {@code renderLayers(entity, 7 floats)}. {@code LivingRenderParts1144Mixin} hands the game's own drawing of the part to the old override, which draws
 * something else or calls {@code super}, in a matrix it may have changed.
 */
public final class LivingParts1144 {
    private LivingParts1144() {}

    /** A 1.14.4 renderer with its own {@code renderModel}. */
    public interface OldModelPart {
        void renderModel(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale);
    }

    /** A 1.14.4 renderer with its own {@code renderLayers}. */
    public interface OldLayersPart {
        void renderLayers(LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTicks, float age, float headYaw, float headPitch, float scale);
    }

    /** The model draw the game was about to make for {@code renderer} ({@code anim}: the five numbers its model was posed with). */
    private record ModelPass(Object renderer, float[] anim, Consumer<PoseStack> draw) {}

    private static final ThreadLocal<ModelPass> MODEL_PASS = new ThreadLocal<>();

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Handles {
        static final MethodHandle LAYERS, BODY_VISIBLE, RENDER_TYPE;

        static {
            try {
                Class<?> c = LivingEntityRenderer.class;
                MethodHandles.Lookup in = MethodHandles.privateLookupIn(c, MethodHandles.lookup());
                LAYERS = in.findGetter(c, "layers", List.class);
                BODY_VISIBLE = in.findVirtual(c, "isBodyVisible", MethodType.methodType(boolean.class, LivingEntity.class));
                RENDER_TYPE = in.findVirtual(c, "getRenderType",
                        MethodType.methodType(RenderType.class, LivingEntity.class, boolean.class, boolean.class, boolean.class));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** The game is about to draw the model: the old override does. {@code draw} is the game's draw with a pose. */
    public static void model(Object renderer, LivingEntity entity, float[] anim, PoseStack pose, MultiBufferSource buffers, int light, Consumer<PoseStack> draw) {
        ModelPass outer = MODEL_PASS.get();
        MODEL_PASS.set(new ModelPass(renderer, anim, draw));
        try {
            Render1144.posed(renderer, pose, buffers, light,
                    () -> ((OldModelPart) renderer).renderModel(entity, anim[0], anim[1], anim[2], anim[3], anim[4], Model1144.SCALE));
        } finally {
            MODEL_PASS.set(outer);
        }
    }

    /** The game is about to draw the layers: the old override does. */
    public static void layers(Object renderer, LivingEntity entity, float[] anim, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        Render1144.posed(renderer, pose, buffers, light,
                () -> ((OldLayersPart) renderer).renderLayers(entity, anim[0], anim[1], partialTicks, anim[2], anim[3], anim[4], Model1144.SCALE));
    }

    /**
     * {@code super.renderModel(...)}, or a call of a {@code renderModel} the mod does not override: the draw the game was about to make, in the matrix the
     * mod has now; from a mod's own render method the model is drawn here, solid, or see-through for an invisible entity the player may see.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderModel(Object self, LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, float scale) {
        if (!(self instanceof LivingEntityRenderer renderer)) return;
        EntityModel model = renderer.getModel();
        float[] anim = {limbSwing, limbSwingAmount, age, headYaw, headPitch};
        ModelPass pass = MODEL_PASS.get();
        if (pass != null && pass.renderer() == self) {
            if (!Arrays.equals(anim, pass.anim())) model.setupAnim(entity, limbSwing, limbSwingAmount, age, headYaw, headPitch);
            Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) -> pass.draw().accept(pose));
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean visible, ghost;
        RenderType type;
        try {
            visible = (boolean) Handles.BODY_VISIBLE.invoke(renderer, entity);
            ghost = !visible && mc.player != null && !entity.isInvisibleTo(mc.player);
            type = (RenderType) Handles.RENDER_TYPE.invoke(renderer, entity, visible, ghost, mc.shouldEntityAppearGlowing(entity));
        } catch (Throwable t) {
            throw NameTags1144.unchecked(t);
        }
        if (type == null) return;
        model.setupAnim(entity, limbSwing, limbSwingAmount, age, headYaw, headPitch);
        Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) -> {
            VertexConsumer out = buffers.getBuffer(type);
            model.renderToBuffer(pose, out, light, OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(entity.hurtTime > 0 || entity.deathTime > 0)),
                    ghost ? 0x26FFFFFF : -1);
        });
    }

    /** {@code super.renderLayers(...)}, or a call of a {@code renderLayers} the mod does not override: each layer, in the matrix the mod has now. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderLayers(Object self, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTicks, float age, float headYaw,
            float headPitch, float scale) {
        if (!(self instanceof LivingEntityRenderer<?, ?> renderer)) return;
        List<RenderLayer> layers;
        try {
            layers = (List<RenderLayer>) Handles.LAYERS.invoke(renderer);
        } catch (Throwable t) {
            throw NameTags1144.unchecked(t);
        }
        Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) -> {
            for (RenderLayer layer : layers) {
                TranslatedRenderGuard.render(layer, pose,
                        () -> layer.render(pose, buffers, light, entity, limbSwing, limbSwingAmount, partialTicks, age, headYaw, headPitch));
            }
        });
    }
}
