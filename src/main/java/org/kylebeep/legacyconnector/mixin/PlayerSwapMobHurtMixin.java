package org.kylebeep.legacyconnector.mixin;

import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime;
import org.kylebeep.legacyconnector.core.swap.SwapSlot;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Class swap of a legacy coremod for mobs (see {@code PlayerSwapRuntime}, only with a swap that names a class other than a player's): {@code hurt}.
 * A modern mob class that overrides {@code hurt} runs its own remainder after {@code super.hurt}; the override of the legacy subclass is therefore
 * dispatched at the head of each such class (the outermost call), not at {@code LivingEntity.hurt} alone, where the forwarded call would run that
 * remainder a second time. Nested calls of the same entity inside the dispatch run natively ({@code SwapGuard}).
 */
@CoremodHook
@Mixin(targets = {
        "net.minecraft.world.entity.LivingEntity", "net.minecraft.world.entity.animal.equine.AbstractHorse", "net.minecraft.world.entity.ambient.Bat",
        "net.minecraft.world.entity.monster.zombie.Zombie", "net.minecraft.world.entity.monster.EnderMan", "net.minecraft.world.entity.monster.Ghast",
        "net.minecraft.world.entity.animal.squid.Squid", "net.minecraft.world.entity.animal.golem.IronGolem", "net.minecraft.world.entity.monster.Silverfish",
        "net.minecraft.world.entity.boss.wither.WitherBoss", "net.minecraft.world.entity.animal.wolf.Wolf", "net.minecraft.world.entity.animal.parrot.Parrot",
        "net.minecraft.world.entity.monster.Guardian", "net.minecraft.world.entity.monster.Shulker"
    })
public abstract class PlayerSwapMobHurtMixin {
    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapMobHurt(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.NON_PLAYER || !PlayerSwapRuntime.wants(this, SwapSlot.HURT)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.HURT, source, amount, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }
}
