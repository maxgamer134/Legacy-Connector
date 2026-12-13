package org.kylepitcock.legacyconnector.mixin.compat;

import net.minecraft.world.entity.Entity;
import org.kylepitcock.legacyconnector.compat.pehkui.PehkuiBoxScaleCache;
import org.kylepitcock.legacyconnector.compat.pehkui.PehkuiCachedScale;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleType;
import virtuoel.pehkui.api.ScaleTypes;

/**
 * MOD-SPECIFIC (Pehkui speed-up, from the Pehkui performance work): {@code ScaleData.getScale(1)} first works out whether its cached value
 * may be used (the entity's level, its side, the type's dimension flag, the entity's first-update flag) and only then reads the cache. The
 * cache is written only while those conditions hold, and none of them reverts once true, so a cached value is returned at once. Clearing
 * the cache also clears the entity's interaction box copy ({@link PehkuiBoxScaleCache}).
 */
@Mixin(value = ScaleData.class, remap = false)
public abstract class PehkuiScaleDataCacheMixin implements PehkuiCachedScale {
    @Shadow private float cachedScale;
    @Shadow @Final private ScaleType scaleType;
    @Shadow @Final private Entity entity;

    @Inject(method = "getScale(F)F", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$cachedScale(float delta, CallbackInfoReturnable<Float> cir) {
        if (delta == 1.0F) {
            float cached = cachedScale;
            if (!Float.isNaN(cached)) cir.setReturnValue(cached);
        }
    }

    @Inject(method = "invalidateCachedScales()V", at = @At("TAIL"), require = 0)
    private void legacyconnector$clearBoxCopy(CallbackInfo ci) {
        if (entity instanceof PehkuiBoxScaleCache box) {
            if (scaleType == ScaleTypes.INTERACTION_BOX_WIDTH) box.legacyconnector$setBoxScale(false, Float.NaN);
            else if (scaleType == ScaleTypes.INTERACTION_BOX_HEIGHT) box.legacyconnector$setBoxScale(true, Float.NaN);
        }
    }

    @Override
    public boolean legacyconnector$hasCachedScale() {
        return !Float.isNaN(cachedScale);
    }
}
