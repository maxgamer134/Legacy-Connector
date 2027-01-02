package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.shaders.BlendMode;
import net.minecraft.client.renderer.EffectInstance;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Blend1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A screen effect's blend mode and those of 1.20.1 mods' core shaders count as one, as they did there ({@link Blend1201#effect}). */
@Mixin(EffectInstance.class)
public abstract class EffectInstanceBlend1201Mixin {
    @WrapOperation(method = "apply", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/BlendMode;apply()V"), require = 0)
    private void legacyconnector$oneLastMode1201(BlendMode mode, Operation<Void> original) {
        Blend1201.effect(mode, () -> original.call(mode));
    }
}
