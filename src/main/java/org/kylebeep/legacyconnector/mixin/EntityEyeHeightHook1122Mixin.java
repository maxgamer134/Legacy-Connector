package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.PLAYER_EYE_HEIGHT}, {@code PLAYER_EYE_HEIGHT_CHANGED}): 1.12.2 coremods answer
 * {@code EntityPlayer.getEyeHeight}. 1.21 reads the stored height in {@code getEyeHeight} and {@code getEyeY}, so both get the answer. Applied only when a
 * coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}): both are asked many times a tick.
 */
@CoremodHook
@Mixin(Entity.class)
public abstract class EntityEyeHeightHook1122Mixin {
    @ModifyReturnValue(method = "getEyeHeight()F", at = @At("RETURN"), require = 0)
    private float legacyconnector$coremodEyeHeight(float height) {
        return CoremodSitesMore1122.eyeHeightListed() ? CoremodSitesMore1122.playerEyeHeight((Entity) (Object) this, height) : height;
    }

    @ModifyReturnValue(method = "getEyeY", at = @At("RETURN"), require = 0)
    private double legacyconnector$coremodEyeY(double eyeY) {
        if (!CoremodSitesMore1122.eyeHeightListed()) return eyeY;
        Entity self = (Entity) (Object) this;
        float height = (float) (eyeY - self.getY());
        float answer = CoremodSitesMore1122.playerEyeHeight(self, height);
        return answer == height ? eyeY : self.getY() + answer;
    }
}
