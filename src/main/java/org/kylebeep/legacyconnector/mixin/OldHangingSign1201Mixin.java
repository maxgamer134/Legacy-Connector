package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DroppedMembers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Forge 1.20.1's hanging sign constructor with a type of the mod's own: the type the mod's class passed goes into the game's constructor. */
@Mixin(HangingSignBlockEntity.class)
public abstract class OldHangingSign1201Mixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;<init>(Lnet/minecraft/world/level/block/entity/BlockEntityType;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"), index = 0, require = 0)
    private static BlockEntityType<?> legacyconnector$ownType(BlockEntityType<?> type) {
        return DroppedMembers1201.hangingSignType(type);
    }
}
