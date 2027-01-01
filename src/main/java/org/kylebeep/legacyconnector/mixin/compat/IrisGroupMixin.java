package org.kylebeep.legacyconnector.mixin.compat;

import org.kylebeep.legacyconnector.compat.IrisState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (Iris 1.8, checked against 1.8.14; mod id "iris"; not legacy code): tells {@link IrisState#group} when Iris's batched drawing opens and
 * closes a group, which is one entity. Within a group Iris keeps the order of the render types; {@code DrawOrder} numbers them by it. Does nothing
 * without Iris, and when its class is another one the blended types are batched as before.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.batchedentityrendering.impl.ordering.GraphTranslucencyRenderOrderManager", remap = false)
public abstract class IrisGroupMixin {
    @Inject(method = "startGroup()V", at = @At("RETURN"), remap = false, require = 0)
    private void legacyconnector$started(CallbackInfo ci) {
        IrisState.groupStarted();
    }

    @Inject(method = "maybeStartGroup()Z", at = @At("RETURN"), remap = false, require = 0)
    private void legacyconnector$maybeStarted(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) IrisState.groupStarted();
    }

    @Inject(method = "endGroup()V", at = @At("RETURN"), remap = false, require = 0)
    private void legacyconnector$ended(CallbackInfo ci) {
        IrisState.groupEnded();
    }
}
