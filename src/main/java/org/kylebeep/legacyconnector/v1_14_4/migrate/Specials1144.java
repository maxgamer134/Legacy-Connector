package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.util.TriState;
import org.joml.Vector3f;

/**
 * Forge 28's {@code RenderLivingEvent.Specials}: posted before a living entity's name is drawn; cancelling {@code Pre} hides the name. Posted from
 * NeoForge's {@code RenderNameTagEvent}, which asks the same question.
 */
public abstract class Specials1144 extends RenderLivingEvent {
    private static boolean installed;

    @SuppressWarnings({"unchecked", "rawtypes"})
    protected Specials1144(LivingEntity entity, LivingEntityRenderer renderer, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super(entity, renderer, partialTick, pose, buffers, light);
    }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(Specials1144::name);
    }

    private static void name(RenderNameTagEvent event) {
        if (event.canRender() == TriState.FALSE || !(event.getEntity() instanceof LivingEntity living)
                || !(event.getEntityRenderer() instanceof LivingEntityRenderer<?, ?> renderer)) return;
        Pre pre = new Pre(living, renderer, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        NeoForge.EVENT_BUS.post(pre);
        if (pre.isCanceled()) event.setCanRender(TriState.FALSE);
    }

    private Vector3f place() {
        return getPoseStack().last().pose().getTranslation(new Vector3f());
    }

    public double getX() {
        return place().x;
    }

    public double getY() {
        return place().y;
    }

    public double getZ() {
        return place().z;
    }

    public static class Pre extends Specials1144 implements ICancellableEvent {
        public Pre(LivingEntity entity, LivingEntityRenderer<?, ?> renderer, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            super(entity, renderer, partialTick, pose, buffers, light);
        }
    }
}
