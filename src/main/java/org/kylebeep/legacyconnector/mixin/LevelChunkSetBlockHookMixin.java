package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesCollision;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesWorld.SET_BLOCK_PRE/POST}): 1.7.10 coremods hooked the start and end of {@code Chunk.setBlock}
 * and {@code setBlockMetadata} (DragonAPI's set-block events, which other mods track machines and structures with), and asked there whether the change
 * may happen ({@code CoremodSitesCollision.CHANGE_ALLOWED}). A no-op without such hooks.
 */
@CoremodHook
@Mixin(LevelChunk.class)
public abstract class LevelChunkSetBlockHookMixin {
    /** {@code CoremodSitesCollision.CHANGE_ALLOWED}: a hook that answers false leaves the block as it is (no change: null, as for the same state). */
    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodChangeAllowed(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (CoremodSitesCollision.CHANGE_ALLOWED.listed() && !CoremodSitesCollision.changeAllowed((LevelChunk) (Object) this, pos, state)) cir.setReturnValue(null);
    }

    @Inject(method = "setBlockState", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodSetBlockPre(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (CoremodSitesWorld.SET_BLOCK_PRE.listed()) CoremodSitesWorld.blockChanging((LevelChunk) (Object) this, pos, state);
    }

    /** {@code CoremodSitesLimits1122.CHUNK_SET} and its like: 1.12.2's {@code Chunk.setBlockState}, first thing. */
    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodChunkSetting1122(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (!CoremodSitesLimits1122.chunkStartListed()) return;
        BlockState[] answer = CoremodSitesLimits1122.chunkSetting((LevelChunk) (Object) this, pos, state);
        if (answer != null) cir.setReturnValue(answer[0]);
    }

    /** {@code CoremodSitesLimits1122.CHUNK_SET_DONE} and its like: the same method, last thing. */
    @Inject(method = "setBlockState", at = @At("TAIL"), cancellable = true, require = 0)
    private void legacyconnector$coremodChunkSet1122(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (!CoremodSitesLimits1122.chunkEndListed()) return;
        BlockState before = cir.getReturnValue();
        BlockState after = CoremodSitesLimits1122.chunkSet((LevelChunk) (Object) this, pos, state, before);
        if (after != before) cir.setReturnValue(after);
    }

    @Inject(method = "setBlockState", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodSetBlockPost(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (CoremodSitesWorld.SET_BLOCK_POST.listed() && cir.getReturnValue() != null) CoremodSitesWorld.blockChanged((LevelChunk) (Object) this, pos);
    }
}
