package org.kylepitcock.legacyconnector.mixin.compat;

import net.minecraft.world.entity.Entity;
import org.kylepitcock.legacyconnector.compat.pehkui.PehkuiBoxScaleCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** MOD-SPECIFIC (Pehkui speed-up): the per-entity interaction box scale copy, see {@link PehkuiBoxScaleCache}. */
@Mixin(value = Entity.class, remap = false)
public abstract class PehkuiEntityBoxCacheMixin implements PehkuiBoxScaleCache {
    @Unique
    private volatile float legacyconnector$boxWidthScale = Float.NaN;
    @Unique
    private volatile float legacyconnector$boxHeightScale = Float.NaN;

    @Override
    public float legacyconnector$boxScale(boolean height) {
        return height ? legacyconnector$boxHeightScale : legacyconnector$boxWidthScale;
    }

    @Override
    public void legacyconnector$setBoxScale(boolean height, float scale) {
        if (height) legacyconnector$boxHeightScale = scale;
        else legacyconnector$boxWidthScale = scale;
    }
}
