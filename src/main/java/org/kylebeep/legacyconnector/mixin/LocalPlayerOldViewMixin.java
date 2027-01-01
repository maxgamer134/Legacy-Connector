package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.core.client.OldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The own player's view between two ticks while old code turns or moves the player ({@link OldView}). The game's own answers stay when none does. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerOldViewMixin {
    @ModifyReturnValue(method = "getViewYRot", at = @At("RETURN"), require = 0)
    private float legacyconnector$oldYaw(float now, float partialTick) {
        Entity self = (Entity) (Object) this;
        return self.isPassenger() ? OldView.riderYaw(self, now, partialTick) : OldView.yaw(self, self.yRotO, now, partialTick);
    }

    @ModifyReturnValue(method = "getViewXRot", at = @At("RETURN"), require = 0)
    private float legacyconnector$oldPitch(float now, float partialTick) {
        Entity self = (Entity) (Object) this;
        return OldView.pitch(self, self.xRotO, now, partialTick);
    }

    @Inject(method = "aiStep", at = @At("TAIL"), require = 0)
    private void legacyconnector$oldTilt(CallbackInfo ci) {
        OldView.step((LocalPlayer) (Object) this);
    }
}
