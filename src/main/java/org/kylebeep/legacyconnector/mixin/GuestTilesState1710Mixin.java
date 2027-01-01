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
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A block of the game that holds a 1.7.10 mod's tile entity ticks, opens, reads and spills that one ({@link GuestTiles1710}). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class GuestTilesState1710Mixin {
    @Shadow
    protected abstract BlockState asState();

    @Inject(method = "getTicker", at = @At("HEAD"), cancellable = true)
    private <T extends BlockEntity> void legacyconnector$guestTicks1710(Level level, BlockEntityType<T> type, CallbackInfoReturnable<BlockEntityTicker<T>> cir) {
        if (type == null || type != TileEntityBridge.type() || asState().getBlock() instanceof LegacyEntityHost || SwappedTiles.in(asState().getBlock()) != null) return;
        cir.setReturnValue((lvl, pos, state, host) -> ((LegacyBlockEntity) host).tick());
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$guestOpens1710(Level level, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide && asState().hasBlockEntity() && GuestTiles1710.opened(asState(), level, hit.getBlockPos(), player)) cir.setReturnValue(InteractionResult.CONSUME);
    }

    @Inject(method = "onRemove", at = @At("HEAD"))
    private void legacyconnector$guestSpills1710(Level level, BlockPos pos, BlockState next, boolean moving, CallbackInfo ci) {
        if (moving || level.isClientSide || next.is(asState().getBlock())) return;
        var tile = GuestTiles1710.in(asState(), level, pos);
        if (tile != null) GuestTiles1710.broken(asState(), level, pos, tile);
    }

    @Inject(method = "getAnalogOutputSignal", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$guestSignal1710(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!asState().hasBlockEntity()) return;
        int signal = GuestTiles1710.signal(asState(), level, pos);
        if (signal >= 0) cir.setReturnValue(signal);
    }
}
