package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client half of {@link NullSoundMixin}.
 */
@Mixin(value = ClientLevel.class, priority = 500)
public abstract class NullSoundClientMixin {
    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"), cancellable = true)
    private void legacyconnector$noSoundAt(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
            float pitch, long seed, CallbackInfo ci) {
        if (sound == null || sound.value() == null) ci.cancel();
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"), cancellable = true)
    private void legacyconnector$noSoundFrom(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
            long seed, CallbackInfo ci) {
        if (sound == null || sound.value() == null) ci.cancel();
    }
}
