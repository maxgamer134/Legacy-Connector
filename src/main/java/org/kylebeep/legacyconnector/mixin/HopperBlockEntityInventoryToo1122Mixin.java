package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HopperPush1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A hopper goes on to the inventory of a 1.12.2 tile entity whose item handler took nothing ({@link HopperPush1122}). */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityInventoryToo1122Mixin {
    @ModifyExpressionValue(method = "ejectItems", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/items/VanillaInventoryCodeHooks;insertHook(Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z"))
    private static boolean legacyconnector$inventoryToo(boolean pushed, Level level, BlockPos pos, HopperBlockEntity hopper) {
        return pushed || HopperPush1122.push(hopper);
    }
}
