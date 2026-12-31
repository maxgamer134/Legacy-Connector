package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sneaking pulled nobody down in 1.7.10's water: it would come on top of the old fall in a mod's. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerModsWater1710Mixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;sinkInFluid(Lnet/neoforged/neoforge/fluids/FluidType;)V"))
    private void legacyconnector$noDive(LocalPlayer player, FluidType fluid, Operation<Void> original) {
        if (!ModsWater.only(player)) original.call(player, fluid);
    }
}
