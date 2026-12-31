package org.kylebeep.legacyconnector.mixin;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.core.OldForgeStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fluid the original game saved ({@code FluidName}, {@code Amount}, {@code Tag}), which NeoForge reads as none: see {@link ItemStackOldEntriesMixin}. */
@Mixin(FluidStack.class)
public abstract class FluidStackOldEntriesMixin {
    @Inject(method = "parse", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$oldEntry(HolderLookup.Provider provider, Tag tag, CallbackInfoReturnable<Optional<FluidStack>> cir) {
        Optional<FluidStack> old = OldForgeStacks.readFluid(tag, provider);
        if (old != null) cir.setReturnValue(old);
    }
}
