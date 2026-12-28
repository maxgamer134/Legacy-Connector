package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The key of a cat's variant ({@code Entities1165.setData}: 1.18.2 kept the number of the type there). */
@Mixin(Cat.class)
public interface CatVariantKeyAccessor {
    @Accessor("DATA_VARIANT_ID")
    static EntityDataAccessor<Holder<CatVariant>> legacyconnector$variantKey() {
        throw new AssertionError();
    }
}
