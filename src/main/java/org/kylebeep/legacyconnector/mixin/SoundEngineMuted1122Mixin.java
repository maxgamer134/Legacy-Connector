package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.kylebeep.legacyconnector.core.client.PlaysWhenMuted;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** {@link PlaysWhenMuted}: the two places where the game gives up a sound for a volume of zero. The listener keeps its own volume, so nothing is heard. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMuted1122Mixin {
    @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/Listener;getGain()F"), require = 0)
    private float legacyconnector$startsUnheard(float gain, SoundInstance sound) {
        return gain <= 0.0F && sound instanceof PlaysWhenMuted ? 1.0F : gain;
    }

    @ModifyExpressionValue(method = "tickNonPaused", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Options;getSoundSourceVolume(Lnet/minecraft/sounds/SoundSource;)F"), require = 0)
    private float legacyconnector$runsOnUnheard(float volume, @Local SoundInstance sound) {
        return volume <= 0.0F && sound instanceof PlaysWhenMuted ? 1.0F : volume;
    }
}
