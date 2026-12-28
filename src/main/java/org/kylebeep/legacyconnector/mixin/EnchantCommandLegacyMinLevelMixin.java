package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.server.commands.EnchantCommand;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@code /enchant} refuses a level below the lowest one of a 1.4.7 to 1.12.2 mod's enchantment, as those versions did (#717). They checked a level that
 * was typed and gave level 1 without one, so this looks at the argument only. 1.13 dropped the check: enchantments of newer mods stay as they are.
 */
@Mixin(EnchantCommand.class)
public abstract class EnchantCommandLegacyMinLevelMixin {
    @ModifyExpressionValue(method = {"lambda$register$5", "lambda$register$6"}, at = @At(value = "INVOKE",
            target = "Lcom/mojang/brigadier/arguments/IntegerArgumentType;getInteger(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)I", remap = false), require = 0)
    private static int legacyconnector$minLevel(int level, @Local(argsOnly = true) CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var enchantment = ResourceArgument.getEnchantment(context, "enchantment");
        int min = enchantment.value().getMinLevel();
        if (level < min && !LegacyEnchantments.REGISTRY.containsKey(enchantment.key().identifier())) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.integerTooLow().create(level, min);
        }
        return level;
    }
}
