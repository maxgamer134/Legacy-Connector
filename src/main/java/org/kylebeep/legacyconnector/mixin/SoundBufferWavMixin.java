package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyWavSounds;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The WAV files 1.4 to 1.6 mods put into the sound pools ({@link LegacyWavSounds}): the engine decodes OGG only, so these are decoded here. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferWavMixin {
    /** The engine releases the buffers in here with its own. */
    @Shadow
    @Final
    private Map<ResourceLocation, CompletableFuture<SoundBuffer>> cache;

    @Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$wavBuffer(ResourceLocation id, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
        if (LegacyWavSounds.has(id)) cir.setReturnValue(cache.computeIfAbsent(id, LegacyWavSounds::buffer));
    }

    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$wavStream(ResourceLocation id, boolean looping, CallbackInfoReturnable<CompletableFuture<AudioStream>> cir) {
        if (LegacyWavSounds.has(id)) cir.setReturnValue(LegacyWavSounds.stream(id, looping));
    }
}
