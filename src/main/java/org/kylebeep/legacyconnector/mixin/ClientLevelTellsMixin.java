package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.core.LevelTells;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sounds, effects and cracks of a client level are told to 1.7.10 and 1.12.2 mods ({@link LevelTells}). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelTellsMixin {
    @WrapOperation(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;onPlaySoundAtPosition(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FF)Lnet/neoforged/neoforge/event/PlayLevelSoundEvent$AtPosition;"))
    private PlayLevelSoundEvent.AtPosition legacyconnector$tellsSoundAtPlace(Level level, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
            float volume, float pitch, Operation<PlayLevelSoundEvent.AtPosition> asked, @Local(argsOnly = true) Player except) {
        boolean sent = LevelTells.takeSent();
        return LevelTells.place(level, except, x, y, z, asked.call(level, x, y, z, sound, source, volume, pitch), sent);
    }

    @WrapOperation(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;onPlaySoundAtEntity(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FF)Lnet/neoforged/neoforge/event/PlayLevelSoundEvent$AtEntity;"))
    private PlayLevelSoundEvent.AtEntity legacyconnector$tellsSoundOfEntity(Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
            Operation<PlayLevelSoundEvent.AtEntity> asked, @Local(argsOnly = true) Player except) {
        boolean sent = LevelTells.takeSent();
        return LevelTells.entity((Level) (Object) this, except, entity, asked.call(entity, sound, source, volume, pitch), sent);
    }

    @Inject(method = "levelEvent", at = @At("HEAD"))
    private void legacyconnector$tellsEffect(Player except, int type, BlockPos pos, int data, CallbackInfo ci) {
        LevelTells.effect((Level) (Object) this, except, type, pos, data);
    }

    @Inject(method = "globalLevelEvent", at = @At("HEAD"))
    private void legacyconnector$tellsBroadcast(int type, BlockPos pos, int data, CallbackInfo ci) {
        LevelTells.broadcast((Level) (Object) this, type, pos, data);
    }

    @Inject(method = "destroyBlockProgress", at = @At("HEAD"))
    private void legacyconnector$tellsCracks(int breaker, BlockPos pos, int progress, CallbackInfo ci) {
        LevelTells.cracks((Level) (Object) this, breaker, pos, progress);
    }
}
