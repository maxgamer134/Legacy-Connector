package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 1.12's {@code Block.isBeaconBase(world, pos, beacon)}: the beacon asked each block of its pyramid, with its place and the
 * beacon's. The modern beacon asks the tag {@code minecraft:beacon_base_blocks}; for a hosted 1.12 block that overrides isBeaconBase the
 * base scan asks the block instead (a block may answer per state or by what is around it). Vanilla and modern blocks keep the tag.
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBaseLegacy1122Mixin {
    /** The place the base scan is reading (set when it reads the state, used when it asks the tag; the scan runs on one thread). */
    @Unique
    private static final ThreadLocal<BlockPos> legacyconnector$scanned = new ThreadLocal<>();

    @WrapOperation(method = "updateBase", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState legacyconnector$rememberPos(Level level, BlockPos pos, Operation<BlockState> original) {
        legacyconnector$scanned.set(pos);
        return original.call(level, pos);
    }

    @WrapOperation(method = "updateBase", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private static boolean legacyconnector$askLegacyBlock(BlockState state, TagKey<Block> tag, Operation<Boolean> original,
            Level level, int x, int y, int z) {
        BlockPos pos = legacyconnector$scanned.get();
        if (pos != null && state.getBlock() instanceof org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase host) {
            Boolean answer = host.mcc$core().mcc$beaconBase(level, pos, new BlockPos(x, y, z));
            if (answer != null) return answer;
        }
        return original.call(state, tag);
    }
}
