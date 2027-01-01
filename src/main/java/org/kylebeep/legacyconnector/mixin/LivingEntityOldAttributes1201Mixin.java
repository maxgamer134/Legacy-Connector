package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAttributes1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Step height, falls and jump a legacy mod's mob inherited from its game class ({@link OldAttributes1201}). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityOldAttributes1201Mixin extends Entity {
    private LivingEntityOldAttributes1201Mixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/attributes/DefaultAttributes;"
            + "getSupplier(Lnet/minecraft/world/entity/EntityType;)Lnet/minecraft/world/entity/ai/attributes/AttributeSupplier;"))
    private AttributeSupplier legacyconnector$defaults(AttributeSupplier type) {
        return OldAttributes1201.defaults((LivingEntity) (Object) this, type);
    }

    @ModifyReturnValue(method = "maxUpStep", at = @At("RETURN"))
    private float legacyconnector$ridden(float step) {
        return OldAttributes1201.ridden((LivingEntity) (Object) this, step);
    }

    @ModifyReturnValue(method = "getJumpPower()F", at = @At("RETURN"))
    private float legacyconnector$jump(float power) {
        return OldAttributes1201.jump((LivingEntity) (Object) this, power, getBlockJumpFactor());
    }
}
