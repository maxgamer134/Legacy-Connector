package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook places of 1.12.2 at the keys ({@link CoremodSitesView1122#KEYS_READ}, {@link CoremodSitesView1122#LAST_VIEW}). No-ops without such hooks. */
@CoremodHook
@Mixin(Minecraft.class)
public abstract class ViewKeysHook1122Mixin {
    @Inject(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V", shift = At.Shift.AFTER), cancellable = true, require = 0)
    private void legacyconnector$coremodKeysRead(CallbackInfo ci) {
        if (CoremodSitesView1122.KEYS_READ.listed() && CoremodSitesView1122.keysRead()) ci.cancel();
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;cycle()Lnet/minecraft/client/CameraType;"), require = 0)
    private CameraType legacyconnector$coremodLastView(CameraType type, Operation<CameraType> original) {
        if (CoremodSitesView1122.LAST_VIEW.listed() && type.ordinal() + 1 > CoremodSitesView1122.lastView()) return CameraType.FIRST_PERSON;
        return original.call(type);
    }
}
