package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 1.7.10 told a block that it goes ({@code onBlockPreDestroy}) before the chunk wrote the new one; the game only tells it afterwards. What goes is also
 * remembered for the mod that asks for its drops next ({@code core.TakenAway}). */
@Mixin(LevelChunk.class)
public abstract class LevelChunkBeforeBlockGoesMixin {
    @Shadow
    @Final
    Level level;

    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;"
            + "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState legacyconnector$beforeBlockGoes(LevelChunkSection section, int x, int y, int z, BlockState next, Operation<BlockState> write,
            @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) boolean moving) {
        if (level.isClientSide) return write.call(section, x, y, z, next);
        org.kylebeep.legacyconnector.core.AbsentBlocks.placed((LevelChunk) (Object) this, pos, next);
        BlockState before = section.getBlockState(x, y, z);
        org.kylebeep.legacyconnector.core.TakenAway.before(level, pos, before, next);
        if (before == next || !(before.getBlock() instanceof LegacyBlockAdapter)) return write.call(section, x, y, z, next);
        LegacyBlockCore.beforeWrite(level, pos, before, next, moving);
        BlockState old = write.call(section, x, y, z, next);
        // nothing changed, or the block put another in its place: no onRemove of a hosted block follows
        if (old == next || !(old.getBlock() instanceof LegacyBlockAdapter)) LegacyBlockCore.notWritten();
        return old;
    }
}
