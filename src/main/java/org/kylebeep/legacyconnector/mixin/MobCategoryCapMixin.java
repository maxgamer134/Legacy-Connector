package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.MobCategory;
import org.kylebeep.legacyconnector.core.SpawnCaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The mob caps legacy mods set: {@link SpawnCaps}. */
@Mixin(MobCategory.class)
public abstract class MobCategoryCapMixin {
    @ModifyReturnValue(method = "getMaxInstancesPerChunk", at = @At("RETURN"))
    private int legacyconnector$legacyCap(int cap) {
        return SpawnCaps.of(((Enum<?>) (Object) this).ordinal(), cap);
    }
}
