package org.kylebeep.legacyconnector.mixin;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mod's fluid without a fluid type: 1.13.2 had none, a fluid was water or lava by its tag. NeoForge refuses it with "Mod fluids must override
 * getFluidType" when a bucket or a placed block asks; here it gets the type of its tag, and none's behaviour without one.
 */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class VanillaFluidTypeFallbackMixin {
    @SuppressWarnings("deprecation")
    @Inject(method = "getVanillaFluidType", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$typeByTag(Fluid fluid, CallbackInfoReturnable<FluidType> result) {
        if (fluid == Fluids.EMPTY || fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER || fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA
                || NeoForgeMod.MILK.isBound() && (fluid == NeoForgeMod.MILK.value() || fluid == NeoForgeMod.FLOWING_MILK.value())) {
            return;
        }
        result.setReturnValue(fluid.builtInRegistryHolder().is(FluidTags.WATER) ? NeoForgeMod.WATER_TYPE.value()
                : fluid.builtInRegistryHolder().is(FluidTags.LAVA) ? NeoForgeMod.LAVA_TYPE.value() : NeoForgeMod.EMPTY_TYPE.value());
    }
}
