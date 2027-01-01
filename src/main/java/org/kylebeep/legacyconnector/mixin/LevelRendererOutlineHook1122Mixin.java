package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesWhole1122.Client.OUTLINE}: {@code Render.getTeamColor}. A no-op without such a hook. */
@CoremodHook
@Mixin(LevelRenderer.class)
public abstract class LevelRendererOutlineHook1122Mixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getTeamColor()I"), require = 0)
    private int legacyconnector$coremodOutline(Entity entity, Operation<Integer> original) {
        int own = original.call(entity);
        return CoremodSitesWhole1122.Client.OUTLINE.listed() ? CoremodSitesWhole1122.Client.outline(entity, own) : own;
    }
}
