package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.LevelTells;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Notes that the client plays a sound because the server sent it, as a sound or as a game event (an arrow that hit): 1.7.10's client played those without
 * telling its world listeners, and heard them a second time here ({@link LevelTells#sent}).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientSentSoundsMixin {
    @WrapOperation(method = "handleSoundEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"))
    private void legacyconnector$sentToPlace(ClientLevel level, Player except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
            float pitch, long seed, Operation<Void> play) {
        LevelTells.sent(() -> play.call(level, except, x, y, z, sound, source, volume, pitch, seed));
    }

    @WrapOperation(method = "handleSoundEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"))
    private void legacyconnector$sentToEntity(ClientLevel level, Player except, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
            long seed, Operation<Void> play) {
        LevelTells.sent(() -> play.call(level, except, entity, sound, source, volume, pitch, seed));
    }

    @WrapOperation(method = "handleGameEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;playSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private void legacyconnector$sentAsGameEvent(ClientLevel level, Player except, double x, double y, double z, SoundEvent sound, SoundSource source, float volume,
            float pitch, Operation<Void> play) {
        LevelTells.sent(() -> play.call(level, except, x, y, z, sound, source, volume, pitch));
    }
}
