package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import java.util.Stack;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageHooks1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HurtAmount1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1's hurt and damage events at the places Forge's patch of {@code LivingEntity.actuallyHurt} posted them ({@link DamageHooks1201}), and the steps
 * between them, where mods change the amount ({@link HurtAmount1201}).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHurtEvents1201Mixin {
    @Shadow protected Stack<DamageContainer> damageContainers;

    @Inject(method = "hurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;setNewDamage(F)V"))
    private void legacyconnector$given(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        HurtAmount1201.given(damageContainers.peek(), amount);
    }

    @Inject(method = "hurt", require = 0, at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;"
            + "setReduction(Lnet/neoforged/neoforge/common/damagesource/DamageContainer$Reduction;F)V"))
    private void legacyconnector$aboveLastHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        HurtAmount1201.aboveLastHit(damageContainers.peek(), ((LivingEntity) (Object) this).lastHurt);
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean legacyconnector$hurtEvent(boolean invulnerable, @Local(argsOnly = true) DamageSource source, @Local(argsOnly = true) LocalFloatRef amount) {
        return invulnerable || !HurtAmount1201.start((LivingEntity) (Object) this, source, damageContainers.peek(), amount);
    }

    /** What a mod made of the amount after the hurt event, before the armor. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F"))
    private float legacyconnector$beforeArmor(float damage, @Local(argsOnly = true) LocalFloatRef amount) {
        return HurtAmount1201.next((LivingEntity) (Object) this, damageContainers.peek(), amount, damage);
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float legacyconnector$afterArmor(float left, @Local(argsOnly = true) LocalFloatRef amount) {
        HurtAmount1201.left((LivingEntity) (Object) this, damageContainers.peek(), amount, left);
        return left;
    }

    /** ... after the armor, before the enchantments. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F"))
    private float legacyconnector$beforeMagic(float damage, @Local(argsOnly = true) LocalFloatRef amount) {
        return HurtAmount1201.next((LivingEntity) (Object) this, damageContainers.peek(), amount, damage);
    }

    /** The game drops this result: the container has the reductions. */
    @ModifyExpressionValue(method = "actuallyHurt", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float legacyconnector$afterMagic(float left, @Local(argsOnly = true) LocalFloatRef amount) {
        HurtAmount1201.left((LivingEntity) (Object) this, damageContainers.peek(), amount, damageContainers.peek().getNewDamage());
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
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setAbsorptionAmount(F)V")))
    private float legacyconnector$damageEvent(float damage, @Local(argsOnly = true) DamageSource source) {
        return DamageHooks1201.damage((LivingEntity) (Object) this, source, damageContainers.peek());
    }
}
