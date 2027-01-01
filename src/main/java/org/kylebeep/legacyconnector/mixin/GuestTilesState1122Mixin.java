package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityHost;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A block of the game that holds a 1.12.2 mod's tile entity ticks, opens, reads and spills that one ({@link GuestTiles1122}). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class GuestTilesState1122Mixin {
    @Shadow
    protected abstract BlockState asState();

    @Inject(method = "getTicker", at = @At("HEAD"), cancellable = true)
    private <T extends BlockEntity> void legacyconnector$guestTicks(Level level, BlockEntityType<T> type, CallbackInfoReturnable<BlockEntityTicker<T>> cir) {
        if (type == TileEntityBridge1122.type() && type != null && !(asState().getBlock() instanceof Legacy1122EntityHost)) {
            cir.setReturnValue((lvl, pos, state, host) -> ((Legacy1122BlockEntity) host).tick());
        }
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$guestOpens(Level level, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide) return;
        var tile = GuestTiles1122.in(asState(), level, hit.getBlockPos());
        if (tile == null) return;
        GuestTiles1122.opened(asState(), tile, player);
        cir.setReturnValue(InteractionResult.CONSUME);
    }

    @Inject(method = "onRemove", at = @At("HEAD"))
    private void legacyconnector$guestSpills(Level level, BlockPos pos, BlockState next, boolean moving, CallbackInfo ci) {
        if (moving || next.is(asState().getBlock())) return;
        var tile = GuestTiles1122.in(asState(), level, pos);
        if (tile != null) GuestTiles1122.broken(level, pos, tile);
    }

    @Inject(method = "getAnalogOutputSignal", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$guestSignal(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        var tile = GuestTiles1122.in(asState(), level, pos);
        if (tile != null) cir.setReturnValue(GuestTiles1122.signal(tile));
    }
}
