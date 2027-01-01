package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook place of 1.12.2's {@code Render.renderLivingLabel}, which drew every name over an entity. Here the layer's own class asks it for what legacy
 * renderers draw, and 1.21's {@code EntityRenderer.renderNameTag} (mixin {@code EntityRendererNameTagHook1122Mixin}) for everything else.
 */
public final class CoremodNameTags1122 {
    private CoremodNameTags1122() {}

    /** First thing: true leaves the name out. Values: renderer, entity, text, position of the feet from the camera, how far the name is seen. */
    public static final Site LABEL = CoremodSites.site("name over an entity",
            new Class<?>[] {Render.class, Entity.class, String.class, double.class, double.class, double.class, int.class},
            "net/minecraft/client/renderer/entity/Render.func_147906_a(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V#head-cancel").returns(boolean.class);

    private static final int SEEN = 64;

    public static void touch() {}

    /** Whether a hook leaves out the name 1.21 is about to draw. */
    public static boolean leftOut(net.minecraft.world.entity.Entity entity, net.minecraft.network.chat.Component text, float partialTick) {
        if (!LABEL.active()) return false;
        try {
            Entity view = EntityBridge1122.wrap(entity);
            if (view == null) return false;
            Render<?> renderer = RenderManager.mcc$instance().getEntityRenderObject(view);
            var from = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            var at = entity.getPosition(partialTick);
            return LABEL.cancels(renderer, view, text.getString(), at.x - from.x, at.y - from.y, at.z - from.z, SEEN);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
