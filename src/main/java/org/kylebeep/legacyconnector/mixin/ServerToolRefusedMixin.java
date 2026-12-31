package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.core.LeftClicks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A handler of an old mod that refused the tool on a left click: the click ends once the block has heard of it ({@link LeftClicks#refuseTool}). */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerToolRefusedMixin {
    @Shadow
    @Final
    protected ServerPlayer player;
    @Shadow
    protected ServerLevel level;

    /** Before the game asks a second time whether there is a block: whether it breaks at once. */
    @Inject(method = "handleBlockBreakAction", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z", ordinal = 1))
    private void legacyconnector$noTool(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face, int maxBuildHeight, int sequence, CallbackInfo ci,
            @Local PlayerInteractEvent.LeftClickBlock click) {
        if (!LeftClicks.toolRefused(click)) return;
        player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        ci.cancel();
    }
}
