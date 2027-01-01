package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A repeater or comparator stands on a mod's block by the question of the mod's version ({@link SolidFaces.Asker}). */
@Mixin(DiodeBlock.class)
public abstract class DiodeAsksOldBlockMixin {
    @WrapOperation(method = "canSurviveOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z"), require = 0)
    private boolean legacyconnector$oldTop(BlockState holder, BlockGetter level, BlockPos pos, Direction face, SupportType type, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.DIODE, (Block) (Object) this, holder, level, pos, face);
        return old != null ? old : original.call(holder, level, pos, face, type);
    }
}
