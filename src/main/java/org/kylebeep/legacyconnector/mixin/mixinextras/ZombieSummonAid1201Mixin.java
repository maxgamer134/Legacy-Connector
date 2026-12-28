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
import org.kylebeep.legacyconnector.v1_20_1.ZombieAid1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Posts Forge's {@code ZombieEvent.SummonAidEvent} for legacy listeners where Forge 47's {@code Zombie.hurt} did, and applies its answer to the
 * vanilla reinforcement code ({@link ZombieAid1201}). Without a legacy listener nothing is posted and every injector returns the vanilla value.
 */
@Mixin(Zombie.class)
public abstract class ZombieSummonAid1201Mixin extends Monster {
    protected ZombieSummonAid1201Mixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    /** At vanilla's target lookup, inside the server branch: the attacker as vanilla resolves it next, then the event. */
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/zombie/Zombie;getTarget()Lnet/minecraft/world/entity/LivingEntity;"),
            cancellable = true, require = 0)
    private void legacyconnector$postSummonAid(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Share("legacyconnector$aid") LocalRef<Object> aid) {
        LivingEntity attacker = getTarget();
        if (attacker == null && source.getEntity() instanceof LivingEntity living) attacker = living;
        Object event = ZombieAid1201.post((Zombie) (Object) this, level(), Mth.floor(getX()), Mth.floor(getY()), Mth.floor(getZ()), attacker,
                getAttributeValue(Attributes.SPAWN_REINFORCEMENTS_CHANCE));
        if (ZombieAid1201.deny(event)) {
            cir.setReturnValue(true);
            return;
        }
        aid.set(event);
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getDifficulty()Lnet/minecraft/world/Difficulty;"),
            require = 0)
    private Difficulty legacyconnector$allowedDifficulty(Difficulty original, @Share("legacyconnector$aid") LocalRef<Object> aid) {
        return ZombieAid1201.allow(aid.get()) ? Difficulty.HARD : original;
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextFloat()F", ordinal = 0), require = 0)
    private float legacyconnector$allowedRoll(float original, @Share("legacyconnector$aid") LocalRef<Object> aid) {
        return ZombieAid1201.allow(aid.get()) ? Float.NEGATIVE_INFINITY : original;
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/gamerules/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"), require = 0)
    private boolean legacyconnector$allowedRule(boolean original, @Share("legacyconnector$aid") LocalRef<Object> aid) {
        return original || ZombieAid1201.allow(aid.get());
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/monster/zombie/Zombie;"),
            require = 0)
    private Zombie legacyconnector$customAid(Zombie original, @Share("legacyconnector$aid") LocalRef<Object> aid) {
        return ZombieAid1201.aid(aid.get(), original);
    }
}
