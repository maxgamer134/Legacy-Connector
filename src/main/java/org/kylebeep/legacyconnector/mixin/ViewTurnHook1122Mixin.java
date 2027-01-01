package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook places of 1.12.2 where the mouse turns the player ({@link CoremodSitesView1122#MOUSE_OFF}, {@link CoremodSitesView1122#MOUSE_TURNS}). No-ops without such hooks. */
@CoremodHook
@Mixin(MouseHandler.class)
public abstract class ViewTurnHook1122Mixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), require = 0)
    private void legacyconnector$coremodMouseTurns(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
        if (CoremodSitesView1122.mouseListed() && CoremodSitesView1122.mouseTurns(player, yaw, pitch)) return;
        original.call(player, yaw, pitch);
    }
}
