package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.MinedOnClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The client's player broke a block: legacy items with an {@code onBlockDestroyed} of their own are told on the client too ({@link MinedOnClient}). */
@Mixin(MultiPlayerGameMode.class)
public abstract class ClientItemMinedMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    private GameType localPlayerMode;
    @Unique
    private BlockState legacyconnector$mined;

    @Inject(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private void legacyconnector$beforeRemoval(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState state = minecraft.level.getBlockState(pos);
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, minecraft.player, localPlayerMode.isCreative(), minecraft.level, pos, state);
        legacyconnector$mined = state;
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"), require = 0)
    private void legacyconnector$afterRemoval(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState state = legacyconnector$mined;
        if (state == null) return;
        legacyconnector$mined = null;
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, minecraft.player, localPlayerMode.isCreative(), minecraft.level, pos, state);
    }
}
