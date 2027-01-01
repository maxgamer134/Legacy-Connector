package org.kylebeep.legacyconnector.mixin;

import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.v1_20_1.client.EarlyClientExtensions1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@link EarlyClientExtensions1201Mixin} for fluid types, a NeoForge class, so listed with the guarded mixins. */
@Mixin(FluidType.class)
public abstract class FluidTypeEarlyExtensions1201Mixin {
    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$askAsForgeDid(CallbackInfo ci) {
        EarlyClientExtensions1201.construct(this);
    }
}
