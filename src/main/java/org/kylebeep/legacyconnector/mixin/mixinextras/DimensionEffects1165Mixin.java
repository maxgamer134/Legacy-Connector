package org.kylebeep.legacyconnector.mixin.mixinextras;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.DimensionSpecialEffectsManager;
import org.kylebeep.legacyconnector.v1_16_5.client.DimensionEffects1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The effects a Forge 36-40 mod put into {@code DimensionSpecialEffects.EFFECTS} for an id ({@link DimensionEffects1165}) are the effects of that id,
 * as 1.16's {@code forType} answered them.
 */
@Mixin(value = DimensionSpecialEffectsManager.class, remap = false)
public abstract class DimensionEffects1165Mixin {
    @Inject(method = "getForType", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$putByLegacyMod(Identifier type, CallbackInfoReturnable<DimensionSpecialEffects> cir) {
        DimensionSpecialEffects own = DimensionEffects1165.put(type);
        if (own == null) own = org.kylebeep.legacyconnector.v1_15_2.world.DimensionEffects1152.of(type);
        if (own != null) cir.setReturnValue(own);
    }
}
