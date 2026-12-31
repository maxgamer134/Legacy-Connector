package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.MouseHandler;
import org.kylebeep.legacyconnector.core.input.WheelTurns;
import org.spongepowered.asm.mixin.Mixin;

/** Old mods hear of a turn of the wheel after the hotbar has turned. */
@Mixin(MouseHandler.class)
public abstract class WheelTurnsMixin {
    @WrapMethod(method = "onScroll", require = 0)
    private void legacyconnector$wheelTurns(long window, double sideways, double turned, Operation<Void> original) {
        WheelTurns.around(() -> original.call(window, sideways, turned));
    }
}
