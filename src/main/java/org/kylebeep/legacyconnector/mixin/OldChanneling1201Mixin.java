package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.EntityHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mod's thrown weapon with its own {@code isChanneling()}: 1.20.1's trident asked it, 1.21.1 reads the enchantments of the stack only. */
@Mixin(ThrownTrident.class)
public abstract class OldChanneling1201Mixin {
    @WrapOperation(method = "onHitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ThrownTrident;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"), require = 0)
    private void legacyconnector$strike(ThrownTrident trident, SoundEvent sound, float volume, float pitch, Operation<Void> original, EntityHitResult result) {
        if (AskedOverrides1201.strikesHit(trident, result.getEntity().blockPosition())) original.call(trident, SoundEvents.TRIDENT_THUNDER.value(), 5.0F, 1.0F);
        else original.call(trident, sound, volume, pitch);
    }
}
