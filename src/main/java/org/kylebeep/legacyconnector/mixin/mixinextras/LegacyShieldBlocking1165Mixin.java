package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbility;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The blocking half of {@link LegacyShield1165Mixin}: {@code isBlocking} is the living entity's. */
@Mixin(LivingEntity.class)
public abstract class LegacyShieldBlocking1165Mixin {
    @WrapOperation(method = "isBlocking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canPerformAction(Lnet/neoforged/neoforge/common/ItemAbility;)Z"), require = 0)
    private boolean legacyconnector$legacyBlocking(ItemStack stack, ItemAbility ability, Operation<Boolean> original) {
        Boolean own = Hooks1165.shieldBlocks(stack, ability);
        return own != null ? own : original.call(stack, ability);
    }
}
