package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1's {@code ArmorTrim.appendUpgradeHoverText(stack, registryAccess, lines)}, put back so that 1.20.1 mods' injections into it have a target
 * ({@code E} row of {@code mixin-targets.tsv}). 1.20.1's {@code ItemStack.getTooltipLines} called it for every stack with a tag, with a player, where
 * the upgrade lines go: it added the trim's title and lines, and mods add their own lines after them (a rune's colour on any item). 1.21.1 adds the trim's
 * lines through the component's {@code addToTooltip}, so this body adds nothing; {@code ItemStackUpgradeHoverLegacy1201Mixin} calls it right after
 * that, as 1.20.1 did.
 */
@Mixin(value = ArmorTrim.class, priority = 100)
public abstract class ArmorTrimUpgradeHoverLegacy1201Mixin {
    private static void appendUpgradeHoverText(ItemStack stack, RegistryAccess registryAccess, List<Component> lines) {
    }
}
