package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.InteractionHand;
import legacyconnector.v1_21_1.net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesModern1122b.ELYTRA_CHEST_TAKEN}): 1.12.2 coremods put an elytra somewhere else when its use finds the
 * chest slot taken ({@code ItemElytra.onItemRightClick}, 1.21's {@code ElytraItem.use}, first thing; a hook's SUCCESS stands for the use, anything else
 * leaves the game's swap). A no-op without such a hook.
 */
@CoremodHook
@Mixin(ElytraItem.class)
public abstract class ElytraItemHookModern1122bMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodModernElytraChestTaken(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!CoremodSitesModern1122b.ELYTRA_CHEST_TAKEN.listed() || !CoremodSitesModern1122b.elytraChestTaken(player, hand)) return;
        cir.setReturnValue(InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide()));
    }
}
