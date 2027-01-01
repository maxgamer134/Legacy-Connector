package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.SwappedSignals;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A vanilla block that runs an old mod's block with a tile entity has one, ticks it and lets a comparator read it ({@link SwappedTiles}). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class SwappedTilesStateMixin {
    @Shadow
    protected abstract BlockState asState();

    @ModifyReturnValue(method = "hasBlockEntity", at = @At("RETURN"))
    private boolean legacyconnector$swappedTile(boolean has) {
        return has || SwappedTiles.of(asState()) != null;
    }

    @Inject(method = "getTicker", at = @At("HEAD"), cancellable = true)
    private <T extends BlockEntity> void legacyconnector$swappedTicker(Level level, BlockEntityType<T> type, CallbackInfoReturnable<BlockEntityTicker<T>> cir) {
        var maker = SwappedTiles.in(asState().getBlock()); // whatever the state: a mod that replaced the unlit furnace alone put its tile entity into the game's lit one too
        if (maker != null && maker.type() == type) cir.setReturnValue(maker.ticker());
    }

    @ModifyReturnValue(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"))
    private VoxelShape legacyconnector$swappedShape(VoxelShape vanilla, BlockGetter level, BlockPos pos, CollisionContext context) {
        var maker = SwappedTiles.of(asState());
        VoxelShape own = maker == null ? null : maker.shape(asState(), level, pos);
        return own != null ? own : vanilla;
    }

    @ModifyReturnValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"))
    private VoxelShape legacyconnector$swappedCollision(VoxelShape vanilla, BlockGetter level, BlockPos pos, CollisionContext context) {
        var maker = SwappedTiles.of(asState());
        VoxelShape own = maker == null ? null : maker.collision(asState(), level, pos, context);
        return own != null ? own : vanilla;
    }

    @ModifyReturnValue(method = "hasAnalogOutputSignal", at = @At("RETURN"))
    private boolean legacyconnector$swappedHasSignal(boolean has) {
        var maker = SwappedTiles.of(asState());
        return maker == null ? SwappedSignals.has(asState(), has) : maker.comparator(asState());
    }

    @Inject(method = "getAnalogOutputSignal", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$swappedSignal(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        var maker = SwappedTiles.of(asState());
        if (maker != null) cir.setReturnValue(maker.comparator(asState(), level, pos));
    }

    @ModifyReturnValue(method = "getAnalogOutputSignal", at = @At("RETURN"))
    private int legacyconnector$swappedBlockSignal(int game, Level level, BlockPos pos) {
        return SwappedTiles.of(asState()) != null ? game : SwappedSignals.value(asState(), level, pos, game);
    }
}
