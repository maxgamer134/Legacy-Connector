package org.kylepitcock.legacyconnector.mixin.compat;

import net.minecraft.world.entity.Entity;
import org.kylepitcock.legacyconnector.compat.pehkui.PehkuiBoxScaleCache;
import org.kylepitcock.legacyconnector.compat.pehkui.PehkuiCachedScale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleType;
import virtuoel.pehkui.api.ScaleTypes;
import virtuoel.pehkui.util.ScaleUtils;

/**
 * MOD-SPECIFIC (Pehkui speed-up, from the Pehkui performance work): Pehkui reads the interaction box scales of every entity each entity
 * lookup scans (hit tests, collisions, AABB searches). The full-tick value comes from the entity's own copy ({@link PehkuiBoxScaleCache}),
 * stored only while the scale data's cache is valid and cleared with it.
 */
@Mixin(value = ScaleUtils.class, remap = false)
public abstract class PehkuiInteractionBoxScaleMixin {
    @Inject(method = "getInteractionBoxWidthScale(Lnet/minecraft/world/entity/Entity;F)F", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$cachedWidth(Entity entity, float delta, CallbackInfoReturnable<Float> cir) {
        if (delta == 1.0F && entity instanceof PehkuiBoxScaleCache box) cir.setReturnValue(legacyconnector$cached(entity, box, ScaleTypes.INTERACTION_BOX_WIDTH, false));
    }

    @Inject(method = "getInteractionBoxHeightScale(Lnet/minecraft/world/entity/Entity;F)F", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$cachedHeight(Entity entity, float delta, CallbackInfoReturnable<Float> cir) {
        if (delta == 1.0F && entity instanceof PehkuiBoxScaleCache box) cir.setReturnValue(legacyconnector$cached(entity, box, ScaleTypes.INTERACTION_BOX_HEIGHT, true));
    }

    private static float legacyconnector$cached(Entity entity, PehkuiBoxScaleCache box, ScaleType type, boolean height) {
        float cached = box.legacyconnector$boxScale(height);
        if (!Float.isNaN(cached)) return cached;
        ScaleData data = type.getScaleData(entity);
        float scale = data.getScale(1.0F);
        if (data instanceof PehkuiCachedScale c && c.legacyconnector$hasCachedScale()) box.legacyconnector$setBoxScale(height, scale);
        return scale;
    }
}
