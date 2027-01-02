package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Up to 1.20.1 Forge played nothing for a sound that is null (a mod that looks up a name its version no longer had); without it the server throws.
 */
@Mixin(value = ServerLevel.class, priority = 500)
public abstract class NullSoundMixin {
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
