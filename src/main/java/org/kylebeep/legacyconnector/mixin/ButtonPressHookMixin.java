package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGen.BUTTON_PRESS_CLASS} and {@code BUTTON_PRESSED}): 1.7.10 coremods changed which entities press a
 * wooden button (the class BlockButton searches its box for, then whether it counts as pressed when none was found). 1.21's {@code checkPressed} keeps
 * the same check (buttons arrows can press search their box for arrows); its result is decided here. A no-op without such hooks.
 */
@CoremodHook
@Mixin(ButtonBlock.class)
public abstract class ButtonPressHookMixin {
    @Shadow @Final private BlockSetType type;

    @ModifyVariable(method = "checkPressed", at = @At(value = "STORE", ordinal = 0), ordinal = 0, require = 0)
    private boolean legacyconnector$coremodButtonPressed(boolean pressed, BlockState state, Level level, BlockPos pos) {
        if (!CoremodSitesGen.BUTTON_PRESS_CLASS.listed() && !CoremodSitesGen.BUTTON_PRESSED.listed()) return pressed;
        if (!type.canButtonBeActivatedByArrows()) return pressed;
        return CoremodSitesGen.buttonPressed(state, level, pos, pressed);
    }
}
