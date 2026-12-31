package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.EntitySounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Notes the entity whose sound the level is about to play ({@link EntitySounds}). */
@Mixin(Entity.class)
public abstract class EntityOwnSoundMixin {
    @WrapOperation(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private void legacyconnector$noteEntity(Level level, Player except, double x, double y, double z, SoundEvent sound, SoundSource source, float volume,
            float pitch, Operation<Void> original) {
        EntitySounds.from((Entity) (Object) this, () -> original.call(level, except, x, y, z, sound, source, volume, pitch));
    }
}
