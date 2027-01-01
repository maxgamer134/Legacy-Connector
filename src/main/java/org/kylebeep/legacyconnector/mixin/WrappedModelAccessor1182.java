package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.resources.model.BakedModel;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The model a {@code BakedModelWrapper} wraps. */
@Mixin(value = BakedModelWrapper.class, remap = false)
public interface WrappedModelAccessor1182 {
    @Accessor("originalModel")
    BakedModel legacyconnector$wrapped();
}
