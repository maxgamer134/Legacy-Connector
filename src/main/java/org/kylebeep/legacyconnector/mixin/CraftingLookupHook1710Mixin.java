package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.CRAFTING}): the head of 1.7.10's {@code CraftingManager.findMatchingRecipe}, for the crafting table and
 * the player's own grid. A stack a hook answers goes the way of a recipe's result.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(CraftingMenu.class)
public abstract class CraftingLookupHook1710Mixin {
    @Inject(method = "slotChangedCraftingGrid", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$coremodLookup(AbstractContainerMenu menu, Level level, Player player, CraftingContainer grid, ResultContainer result,
            RecipeHolder<CraftingRecipe> recipe, CallbackInfo ci) {
        ItemStack made = CoremodSitesEdits.crafting(grid, level);
        if (made == null) return;
        result.setRecipeUsed((RecipeHolder<?>) null);
        result.setItem(0, made);
        menu.setRemoteSlot(0, made);
        if (player instanceof ServerPlayer server) server.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), 0, made));
        ci.cancel();
    }
}
