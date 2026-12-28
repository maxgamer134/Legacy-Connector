package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122.CAPE}): 1.12.2 coremods answered a player's cape texture (AbstractClientPlayer.getLocationCape).
 * Here a hook's cape reaches the skin vanilla's cape and elytra layers read. A no-op without such hooks.
 */
@CoremodHook
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerRender1122Mixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122Cape(CallbackInfoReturnable<PlayerSkin> cir) {
        if (!CoremodSitesRender1122.CAPE.listed()) return;
        PlayerSkin skin = cir.getReturnValue();
        PlayerSkin changed = CoremodSitesRender1122.cape((AbstractClientPlayer) (Object) this, skin);
        if (changed != skin) cir.setReturnValue(changed);
    }
}
