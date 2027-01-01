package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Redstone lies on a mod's block, climbs it and is drawn up its side by the questions of the mod's version ({@link SolidFaces.Asker}). Today's wire asks one
 * method whether it can lie there and whether it climbs; the old ones asked twice.
 */
@Mixin(RedStoneWireBlock.class)
public abstract class RedstoneWireAsksOldBlockMixin {
    @WrapOperation(method = "canSurvive", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/RedStoneWireBlock;canSurviveOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 0)
    private boolean legacyconnector$liesOn(RedStoneWireBlock self, BlockGetter level, BlockPos pos, BlockState holder, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.WIRE, (Block) (Object) this, holder, level, pos, Direction.UP);
        return old != null ? old : original.call(self, level, pos, holder);
    }

    @WrapOperation(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/RedStoneWireBlock;canSurviveOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 0)
    private boolean legacyconnector$climbs(RedStoneWireBlock self, BlockGetter level, BlockPos pos, BlockState beside, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.WIRE_CLIMBS, (Block) (Object) this, beside, level, pos, Direction.UP);
        return old != null ? old : original.call(self, level, pos, beside);
    }

    @WrapOperation(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 0)
    private boolean legacyconnector$drawnUp(BlockState beside, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.WIRE_DRAWN_UP, (Block) (Object) this, beside, level, pos, face);
        return old != null ? old : original.call(beside, level, pos, face);
    }
}
