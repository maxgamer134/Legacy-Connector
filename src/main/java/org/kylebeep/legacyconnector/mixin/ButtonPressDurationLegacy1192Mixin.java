package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ButtonPress1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mod button's own {@code getPressDuration()} is asked where the old game asked it: a press by hand and one by an arrow ({@link ButtonPress1192}). */
@Mixin(ButtonBlock.class)
public abstract class ButtonPressDurationLegacy1192Mixin {
    @ModifyExpressionValue(method = {"press", "checkPressed"}, require = 0,
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/ButtonBlock;ticksToStayPressed:I"))
    private int legacyconnector$pressDuration(int ticks, @Local(argsOnly = true) Level level) {
        return ButtonPress1192.ticks(this, level, ticks);
    }
}
