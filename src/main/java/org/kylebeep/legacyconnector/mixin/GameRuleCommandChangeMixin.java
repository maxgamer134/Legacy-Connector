package org.kylebeep.legacyconnector.mixin;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.GameRuleCommand;
import net.minecraft.world.level.gamerules.GameRules;
import org.kylebeep.legacyconnector.core.GameRuleChanges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 1.12.2 posted {@code GameRuleChangeEvent} once {@code /gamerule} had set a rule, and only then: see {@link GameRuleChanges}. */
@Mixin(GameRuleCommand.class)
public abstract class GameRuleCommandChangeMixin {
    @Inject(method = "setRule", at = @At("RETURN"))
    private static void legacyconnector$ruleChanged(CommandContext<CommandSourceStack> source, GameRules.Key<?> rule, CallbackInfoReturnable<Integer> cir) {
        GameRuleChanges.changed(source.getSource().getServer(), rule.getId());
    }
}
