package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesWhole1122.FIRE}: {@code Entity.isImmuneToFire}. A no-op without such a hook. */
@CoremodHook
@Mixin(Entity.class)
public abstract class EntityFireHook1122Mixin {
    @ModifyReturnValue(method = "fireImmune", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodFireImmune(boolean immune) {
        return CoremodSitesWhole1122.FIRE.listed() ? CoremodSitesWhole1122.fireImmune((Entity) (Object) this, immune) : immune;
    }
}
