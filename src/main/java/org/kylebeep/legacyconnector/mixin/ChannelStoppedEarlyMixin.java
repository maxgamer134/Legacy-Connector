package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.kylebeep.legacyconnector.core.client.EarlyStops;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A source an old mod stopped while its file was being read does not start with the file (see {@link EarlyStops}). */
@Mixin(Channel.class)
public abstract class ChannelStoppedEarlyMixin implements EarlyStops.Waiting {
    @Shadow
    @Final
    private int source;

    @Shadow
    private int getState() {
        throw new AssertionError();
    }

    @Unique
    private boolean legacyconnector$stoppedEarly;

    @Override
    public void legacyconnector$stopped() {
        if (getState() == AL10.AL_INITIAL) legacyconnector$stoppedEarly = true;
    }

    /** Started without loudness and stopped at once: only a source that has played counts as stopped, which is what the engine gives back. */
    @Inject(method = "play", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$stayStopped(CallbackInfo ci) {
        if (!legacyconnector$stoppedEarly) return;
        ci.cancel();
        AL10.alSourcef(source, AL10.AL_GAIN, 0.0F);
        AL10.alSourcePlay(source);
        AL10.alSourceStop(source);
    }
}
