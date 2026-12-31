package org.kylebeep.legacyconnector.mixin;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.kylebeep.legacyconnector.core.OldForgeStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge's tank wrote its fluid into the given tag itself, NeoForge's looks for it under {@code Fluid} only and was empty. */
@Mixin(FluidTank.class)
public abstract class FluidTankOldTagMixin {
    @Shadow
    protected FluidStack fluid;

    @Inject(method = "readFromNBT", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldTag(HolderLookup.Provider provider, CompoundTag tag, CallbackInfoReturnable<FluidTank> cir) {
        Optional<FluidStack> old = tag.contains("Fluid", Tag.TAG_COMPOUND) ? null : OldForgeStacks.readFluid(tag, provider);
        if (old == null) return;
        fluid = old.orElse(FluidStack.EMPTY);
        cir.setReturnValue((FluidTank) (Object) this);
    }
}
