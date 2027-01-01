package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageHooks1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HurtAmount1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;

/** {@link LivingEntityHurtEvents1201Mixin} for {@code Player.actuallyHurt}, which does not call its parent. */
@Mixin(Player.class)
public abstract class PlayerHurtEvents1201Mixin extends LivingEntity {
    private PlayerHurtEvents1201Mixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/player/Player;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean legacyconnector$hurtEvent(boolean invulnerable, @Local(argsOnly = true) DamageSource source, @Local(argsOnly = true) LocalFloatRef amount) {
        return invulnerable || !HurtAmount1201.start(this, source, damageContainers.peek(), amount);
    }

    /** What a mod made of the amount after the hurt event, before the armor. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F"))
    private float legacyconnector$beforeArmor(float damage, @Local(argsOnly = true) LocalFloatRef amount) {
        return HurtAmount1201.next(this, damageContainers.peek(), amount, damage);
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float legacyconnector$afterArmor(float left, @Local(argsOnly = true) LocalFloatRef amount) {
        HurtAmount1201.left(this, damageContainers.peek(), amount, left);
        return left;
    }

    /** ... after the armor, before the enchantments. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F"))
    private float legacyconnector$beforeMagic(float damage, @Local(argsOnly = true) LocalFloatRef amount) {
        return HurtAmount1201.next(this, damageContainers.peek(), amount, damage);
    }

    /** The game drops this result: the container has the reductions. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float legacyconnector$afterMagic(float left, @Local(argsOnly = true) LocalFloatRef amount) {
        HurtAmount1201.left(this, damageContainers.peek(), amount, damageContainers.peek().getNewDamage());
        return left;
    }

    /** ... after the enchantments, before NeoForge's own event and the absorption; mods read the amount as this step leaves it. */
    @WrapOperation(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/CommonHooks;onLivingDamagePre(Lnet/minecraft/world/entity/LivingEntity;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)F"))
    private float legacyconnector$beforeAbsorption(LivingEntity entity, DamageContainer container, Operation<Float> original,
            @Local(argsOnly = true) LocalFloatRef amount) {
        HurtAmount1201.next(entity, container, amount, container.getNewDamage());
        float left = original.call(entity, container);
        HurtAmount1201.left(entity, container, amount, left);
        return left;
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F"),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setAbsorptionAmount(F)V")))
    private float legacyconnector$damageEvent(float damage, @Local(argsOnly = true) DamageSource source, @Share("taken") LocalFloatRef taken) {
        float left = DamageHooks1201.damage(this, source, damageContainers.peek());
        taken.set(damage - left);
        return left;
    }

    /** Forge's patch of the player's method posted the event before the "damage absorbed" statistic, which counted what the mods took off too. */
    @ModifyVariable(method = "actuallyHurt", at = @At("STORE"), index = 6)
    private float legacyconnector$absorbedStatistic(float absorbed, @Share("taken") LocalFloatRef taken) {
        return absorbed + taken.get();
    }
}
