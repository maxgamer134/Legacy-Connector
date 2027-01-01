package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An item fell in water and lava as in air up to 1.12.2 ({@code EntityItem.onUpdate}): so it does in a mod's; the game's own carry it. */
@Mixin(ItemEntity.class)
public abstract class ItemModsLiquidMixin {
    @WrapOperation(method = "tick", at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;isInWater()Z"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;isInLava()Z")})
    private boolean legacyconnector$falls(ItemEntity item, Operation<Boolean> original) {
        return original.call(item) && !ModsWater.falls(item);
    }
}
