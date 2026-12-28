package org.kylebeep.legacyconnector.mixin;

import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime;
import org.kylebeep.legacyconnector.core.swap.SwapSlot;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Class swap of a legacy coremod (see {@code PlayerSwapRuntime}): {@code AbstractClientPlayer} (client): {@code isSpectator}.
 * Each handler asks first whether the player's legacy class overrides the method ({@code ClassSwaps.ACTIVE} is false in a pack without such a coremod: one boolean
 * read) and then runs the override in place of the game's method; the override's own {@code super} call reaches the game's code again.
 */
@CoremodHook
@Mixin(net.minecraft.client.player.AbstractClientPlayer.class)
public abstract class PlayerSwapAbstractClientMixin {
    @Inject(method = "isSpectator", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapIsSpectator(CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.SPECTATOR)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.SPECTATOR, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$swapGetSkin(CallbackInfoReturnable<net.minecraft.world.entity.player.PlayerSkin> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.CAPE)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.CAPE, null, null, null);
        if (!(result instanceof net.minecraft.resources.Identifier cape)) return;
        var skin = cir.getReturnValue();
        if (skin != null && !cape.equals(skin.capeTexture())) {
            cir.setReturnValue(new net.minecraft.world.entity.player.PlayerSkin(skin.body().texturePath(), skin.textureUrl(), cape, skin.elytraTexture(), skin.model(), skin.secure()));
        }
    }
}
