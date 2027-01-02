package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.inventory.BigStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.20.1 a stack was saved with whatever count it had (as a byte, or as an integer by mods that raise the stack size); 1.21.1's stack codec refuses a
 * count above 99, so saving a larger stack of a legacy mod throws, reading it loses the item, and the creative inventory cannot send it. With a legacy mod
 * installed, or legacy scripts, which set stack sizes too, the codec has no upper limit. The network form never had one, and a count up to 99 is written as before.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackSavedCountsMixin {
    @ModifyExpressionValue(method = "lambda$static$3", at = @At(value = "CONSTANT", args = "intValue=99"), require = 0)
    private static int legacyconnector$largestSavedCount(int most) {
        return BigStacks.saved() ? Integer.MAX_VALUE : most;
    }
}
