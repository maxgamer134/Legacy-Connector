package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.OwnToolRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's tools dig a 1.7.10 or 1.12.2 mod's block at full speed where the block itself says they are right for it ({@link OwnToolRule}). */
@Mixin(ItemStack.class)
public abstract class ItemStackOwnToolRuleMixin {
    @ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"), require = 0)
    private float legacyconnector$byTheBlock(float speed, BlockState state) {
        return state.getBlock() instanceof OwnToolRule ? OwnToolRule.speed((ItemStack) (Object) this, state, speed) : speed;
    }
}
