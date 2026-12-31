package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSites.Client.BLOCK_DESTRUCTION}): 1.7.10 coremods put a hook first in
 * {@code PlayerControllerMP.onPlayerDestroyBlock} that leaves the block alone (no creative instant breaking while a weapon is out). Without the hook list:
 * MOD-SPECIFIC COMPAT (Fisk's Superheroes): the same hook ({@code ASMHooksClient.disableBlockDestruction}), see {@code compat.fiskheroes.FiskHeroesClient};
 * a no-op without the mod.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$fiskNoBlockBreaking(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (CoremodSites.Client.BLOCK_DESTRUCTION.listed()) {
            Boolean ended = CoremodSites.Client.blockDestruction();
            if (ended != null) cir.setReturnValue(ended);
        } else if (player.getAbilities().instabuild
                && org.kylebeep.legacyconnector.v1_7_10.compat.fiskheroes.FiskHeroesClient.disableBlockDestruction()) {
            cir.setReturnValue(false);
        }
        // 1.12.2: Item.onBlockStartBreak of the held legacy item (true leaves the block alone, as PlayerControllerMP.onPlayerDestroyBlock did)
        if (!cir.isCancelled() && org.kylebeep.legacyconnector.v1_12_2.bridge.StartBreak1122.cancels(player, pos)) cir.setReturnValue(false);
        // 1.7.10 and older: the same
        if (!cir.isCancelled() && org.kylebeep.legacyconnector.v1_7_10.bridge.StartBreak1710.cancels(player, pos)) cir.setReturnValue(false);
        // 1.13.2 to 1.20.1: the same question to the held item, first of all as in Forge
        if (!cir.isCancelled() && org.kylebeep.legacyconnector.v1_20_1.migrate.StartBreak1201.cancels(player, pos)) cir.setReturnValue(false);
    }
}
