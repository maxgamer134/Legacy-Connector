package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122;
import org.kylebeep.legacyconnector.v1_12_2.client.TintedGlint1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesR8A1122.GLINT_TINT}): 1.12.2 coremods answer the colour of the item glint (RenderItem.renderEffect's
 * -8372020). 1.21's item foil buffers (item, translucent, entity and direct entity glint, compass glint) take the glint buffer here; when the hooks answer
 * another colour for the item being drawn, its tinted copy ({@link TintedGlint1122}) is taken instead. Armour glint is not 1.12.2's item glint and
 * stays. A no-op without such a hook.
 */
@CoremodHook
@Mixin(ItemRenderer.class)
public abstract class ItemRendererGlintHook1122r8AMixin {
    @WrapOperation(method = {"getFoilBuffer", "getFoilBufferDirect", "getCompassFoilBuffer"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
            require = 0)
    private static VertexConsumer legacyconnector$coremodGlintTint(MultiBufferSource source, RenderType type, Operation<VertexConsumer> original) {
        if (CoremodSitesR8A1122.GLINT_TINT.listed()) {
            RenderType tinted = TintedGlint1122.tinted(type, source);
            if (tinted != null) {
                int color = CoremodSitesR8A1122.glintColor();
                if (!CoremodSitesR8A1122.vanillaGlint(color)) return TintedGlint1122.consumer(original.call(source, tinted), color | 0xFF000000);
            }
        }
        return original.call(source, type);
    }
}
