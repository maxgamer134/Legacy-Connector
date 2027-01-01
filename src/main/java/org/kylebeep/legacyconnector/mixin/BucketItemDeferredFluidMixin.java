package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.item.BucketItem;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LiquidBlocks1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A bucket a legacy mod built from a fluid supplier that did not answer yet: it waits for the fluid ({@link LiquidBlocks1201}). */
@Mixin(BucketItem.class)
public abstract class BucketItemDeferredFluidMixin {
    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$deferredFluid(CallbackInfo ci) {
        LiquidBlocks1201.constructed(this);
    }
}
