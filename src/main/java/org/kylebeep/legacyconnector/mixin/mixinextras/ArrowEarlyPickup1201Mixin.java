package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArrowPickup1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.21.1 asks an arrow for its item while it is built and loaded, before a 1.14 to 1.20.1 arrow has it ({@link ArrowPickup1201}). */
@Mixin(AbstractArrow.class)
public abstract class ArrowEarlyPickup1201Mixin {
    @WrapOperation(method = {"<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V", "readAdditionalSaveData", "setPickupItemStack"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;getDefaultPickupItem()Lnet/minecraft/world/item/ItemStack;"), require = 0)
    private ItemStack legacyconnector$earlyPickup(AbstractArrow arrow, Operation<ItemStack> original) {
        return ArrowPickup1201.early(arrow.getClass(), () -> original.call(arrow));
    }
}
