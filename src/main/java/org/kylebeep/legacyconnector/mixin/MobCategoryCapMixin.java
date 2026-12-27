package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.MobCategory;
import org.kylebeep.legacyconnector.core.SpawnCaps;
import org.spongepowered.asm.mixin.Mixin;

/** The mob caps legacy mods set: {@link SpawnCaps}. Wraps the whole method, as a mod with caps of its own answers at its head. */
@Mixin(MobCategory.class)
public abstract class MobCategoryCapMixin {
    @WrapMethod(method = "getMaxInstancesPerChunk")
    private int legacyconnector$legacyCap(Operation<Integer> original) {
        return SpawnCaps.of(((Enum<?>) (Object) this).ordinal(), original.call());
    }
}
