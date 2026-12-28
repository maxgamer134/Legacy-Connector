package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BaseFireBlock;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Fire1152;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fire burns a 1.13 to 1.15 entity through its own {@code burn(amount)}, as those versions did. */
@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockBurns1152Mixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 0)
    private boolean legacyconnector$ownBurn(Entity entity, DamageSource source, float amount, Operation<Boolean> original) {
        if (!(entity instanceof Fire1152.Burns own)) return original.call(entity, source, amount);
        if (!entity.level().isClientSide()) own.burn(Math.max(1, Math.round(amount)));
        return true;
    }
}
