package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.kylebeep.legacyconnector.core.client.StopBeforeStart;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A sound stopped before its file was decoded does not play (see {@link StopBeforeStart}). It is started and stopped at once, not left unstarted: the
 * engine gives a channel back only when OpenAL says it has stopped. A channel is made for one sound, so the mark never reaches another.
 */
@Mixin(Channel.class)
public abstract class ChannelStoppedBeforeStartMixin {
    @Shadow
    @Final
    private int source;

    @Unique
    private final StopBeforeStart legacyconnector$stop = new StopBeforeStart();

    @Inject(method = "stop", at = @At("HEAD"), require = 0)
    private void legacyconnector$stopAsked(CallbackInfo ci) {
        legacyconnector$stop.stopAsked();
    }

    @Inject(method = "play", at = @At("TAIL"), require = 0)
    private void legacyconnector$started(CallbackInfo ci) {
        legacyconnector$stop.started(() -> AL10.alSourceStop(source));
    }
}
