package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.Channel;
import java.util.function.Consumer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.kylebeep.legacyconnector.core.client.EarlyStops;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A legacy-namespace sound is played as its {@link LegacyAttenuation} wrapper, but the code that played it stops and checks it by the
 * original instance (the level renderer stops a jukebox's song so when the disc is ejected). The engine keys its channels by instance,
 * so stop and isActive are pointed at the wrapper that actually plays. A stopped play is also no longer one that a repeat in the same tick
 * is merged into, and one whose file is still being read does not start afterwards ({@link EarlyStops}).
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineWrappedSoundMixin {
    @ModifyVariable(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), argsOnly = true)
    private SoundInstance legacyconnector$stopWrapped(SoundInstance sound) {
        return LegacyAttenuation.stopping(sound);
    }

    @WrapOperation(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V"))
    private void legacyconnector$stopEarly(ChannelAccess.ChannelHandle channel, Consumer<Channel> stop, Operation<Void> original, @Local(argsOnly = true) SoundInstance sound) {
        original.call(channel, EarlyStops.stopping(sound, stop));
    }

    @Inject(method = "stopAll", at = @At("HEAD"), require = 0)
    private void legacyconnector$stopAll(CallbackInfo ci) {
        LegacyAttenuation.stoppingAll();
    }

    @ModifyVariable(method = "isActive(Lnet/minecraft/client/resources/sounds/SoundInstance;)Z", at = @At("HEAD"), argsOnly = true)
    private SoundInstance legacyconnector$isActiveWrapped(SoundInstance sound) {
        return LegacyAttenuation.playing(sound);
    }
}
