package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import org.kylebeep.legacyconnector.core.GuestDispenser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's dispenser and dropper dispense from a mod's own dispenser tile entity that stands in them ({@link GuestDispenser}). */
@Mixin({DispenserBlock.class, DropperBlock.class})
public abstract class GuestDispenserMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntityType;)Ljava/util/Optional;"))
    private Optional<?> legacyconnector$guestDispenser(ServerLevel level, BlockPos pos, BlockEntityType<?> type, Operation<Optional<?>> original) {
        return GuestDispenser.in((Optional<DispenserBlockEntity>) original.call(level, pos, type), level, pos, (BlockEntityType) type);
    }
}
