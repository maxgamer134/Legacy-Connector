package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.function.Consumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** The glint of an enchanted armor model, which 1.13 and 1.14 drew by rendering the model again with GL state of their own. */
public final class ArmorGlint1144 {
    private ArmorGlint1144() {}

    /**
     * {@code renderFoil(bindTexture, entity, model, limbSwing, amount, partialTicks, age, headYaw, headPitch, scale)}. A model with a drawing method of its own
     * draws with plain textures there, so it gets no glint instead of being drawn over itself.
     */
    public static void renderFoil(Consumer<Identifier> bindTexture, Entity entity, EntityModel<?> model, float limbSwing, float amount, float partialTicks,
            float age, float headYaw, float headPitch, float scale) {
        if (model instanceof Model1144.OldModel || model instanceof Model1144.OldLivingModel) return;
        Model1144.callSetupAnim(model, entity, limbSwing, amount, age, headYaw, headPitch, scale);
        Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) ->
                model.renderToBuffer(pose, buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY, -1));
    }

    /** 1.13's {@code renderEnchantedGlint(renderer, entity, model, ...)}. */
    public static void renderFoil(LivingEntityRenderer<?, ?> renderer, LivingEntity entity, EntityModel<?> model, float limbSwing, float amount, float partialTicks,
            float age, float headYaw, float headPitch, float scale) {
        renderFoil((Consumer<Identifier>) null, entity, model, limbSwing, amount, partialTicks, age, headYaw, headPitch, scale);
    }
}
