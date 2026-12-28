package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesGame1122b.MINECART_CHEST_SIZE}): 1.12.2 coremods answer the size of a chest minecart (27); kept to the
 * cart's 36 slots, the screen shows its rows ({@code ChestMenuHookGame1122bMixin}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(MinecartChest.class)
public abstract class MinecartChestHookGame1122bMixin {
    @Inject(method = "getContainerSize", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodG2bMinecartChestSize(CallbackInfoReturnable<Integer> cir) {
        if (CoremodSitesGame1122b.MINECART_CHEST_SIZE.listed()) cir.setReturnValue(CoremodSitesGame1122b.minecartChestSize(cir.getReturnValueI()));
    }
}
