package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.BlockBreaking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes whether the block a player broke went ({@link BlockBreaking}). It changes nothing. Breaking a block may break others: each call notes its own last. */
@Mixin(ServerPlayerGameMode.class)
public abstract class BlockWentMixin implements BlockBreaking.Noted {
    @Unique private Boolean legacyconnector$blockWent;

    @Override
    public Boolean legacyconnector$blockWent() {
        return legacyconnector$blockWent;
    }

    @Override
    public void legacyconnector$blockWent(Boolean went) {
        legacyconnector$blockWent = went;
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;removeBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z"), require = 0)
    private boolean legacyconnector$remove(ServerPlayerGameMode mode, BlockPos pos, BlockState state, boolean harvest, Operation<Boolean> original,
            @Share("went") LocalRef<Boolean> went) {
        boolean gone = original.call(mode, pos, state, harvest);
        went.set(gone);
        return gone;
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"), require = 0)
    private void legacyconnector$note(BlockPos pos, CallbackInfoReturnable<Boolean> cir, @Share("went") LocalRef<Boolean> went) {
        legacyconnector$blockWent = went.get();
    }
}
