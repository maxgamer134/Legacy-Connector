package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.Container;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StackLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122b.LIMIT_*}): 1.12.2 coremods that raise the stack size answered the 64 each inventory of the game gave
 * as its limit. Today those inventories take this default (99); with such a hook it is the hook's number ({@link StackLimits1122}).
 */
@CoremodHook
@Mixin(Container.class)
public interface ContainerStackLimit1122Mixin {
    @ModifyReturnValue(method = "getMaxStackSize()I", at = @At("RETURN"), require = 0)
    private int legacyconnector$coremodStackLimit(int limit) {
        return StackLimits1122.ofContainer((Container) this, limit);
    }
}
