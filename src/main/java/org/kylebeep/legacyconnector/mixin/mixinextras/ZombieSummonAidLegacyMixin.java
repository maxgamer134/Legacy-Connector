package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.entity.ZombieAid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.7.10-1.12.2's {@code ZombieEvent.SummonAidEvent} for the game's zombies, where {@code Zombie.hurt} picks whom to call help against.
 * Without a legacy listener nothing is posted and every injector returns the game's value.
 */
@Mixin(Zombie.class)
public abstract class ZombieSummonAidLegacyMixin extends Monster {
    protected ZombieSummonAidLegacyMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/zombie/Zombie;getTarget()Lnet/minecraft/world/entity/LivingEntity;"),
            cancellable = true, require = 0)
    private void legacyconnector$askLegacySummonAid(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Share("legacyconnector$legacyAid") LocalRef<ZombieAid.Answer> answer) {
        LivingEntity attacker = getTarget();
        if (attacker == null && source.getEntity() instanceof LivingEntity living) attacker = living;
        Zombie self = (Zombie) (Object) this;
        int x = Mth.floor(getX()), y = Mth.floor(getY()), z = Mth.floor(getZ());
        double chance = getAttributeValue(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        ZombieAid.Answer given = ZombieAid.combine(org.kylebeep.legacyconnector.v1_7_10.bridge.ZombieAid1710.ask(self, attacker, x, y, z, chance),
                org.kylebeep.legacyconnector.v1_12_2.bridge.ZombieAid1122.ask(self, attacker, x, y, z, chance));
        if (given == ZombieAid.Answer.DENY) cir.setReturnValue(true);
        else answer.set(given);
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getDifficulty()Lnet/minecraft/world/Difficulty;"),
            require = 0)
    private Difficulty legacyconnector$legacyAllowedDifficulty(Difficulty original, @Share("legacyconnector$legacyAid") LocalRef<ZombieAid.Answer> answer) {
        return answer.get() == ZombieAid.Answer.ALLOW ? Difficulty.HARD : original;
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextFloat()F", ordinal = 0), require = 0)
    private float legacyconnector$legacyAllowedRoll(float original, @Share("legacyconnector$legacyAid") LocalRef<ZombieAid.Answer> answer) {
        return answer.get() == ZombieAid.Answer.ALLOW ? Float.NEGATIVE_INFINITY : original;
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"), require = 0)
    private boolean legacyconnector$legacyAllowedRule(boolean original, @Share("legacyconnector$legacyAid") LocalRef<ZombieAid.Answer> answer) {
        return original || answer.get() == ZombieAid.Answer.ALLOW;
    }
}
