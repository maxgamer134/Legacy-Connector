package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.neoforged.neoforge.items.ComponentItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StackLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesGame1122b.LIMIT_HANDLER}): 1.12.2 coremods that raise the stack size answered the 64 of Forge's
 * {@code ItemStackHandler.getSlotLimit}. NeoForge's handlers say 99 there; a handler with a limit of its own overrides the method and keeps it.
 */
@CoremodHook
@Mixin({ItemStackHandler.class, ComponentItemHandler.class})
public abstract class ItemHandlerStackLimit1122Mixin {
    @ModifyReturnValue(method = "getSlotLimit(I)I", at = @At("RETURN"), require = 0)
    private int legacyconnector$coremodSlotLimit(int limit) {
        return StackLimits1122.ofHandler(limit);
    }
}
