package org.kylebeep.legacyconnector.mixin;

import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.core.OffHandUse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@link OffHandUse}: no window opens while the code of an old item in the off hand runs. */
@Mixin(ServerPlayer.class)
public abstract class OffHandNoWindowMixin {
    @Inject(method = "openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$noWindow(CallbackInfoReturnable<OptionalInt> cir) {
        if (OffHandUse.running((ServerPlayer) (Object) this)) cir.setReturnValue(OptionalInt.empty());
    }
}
