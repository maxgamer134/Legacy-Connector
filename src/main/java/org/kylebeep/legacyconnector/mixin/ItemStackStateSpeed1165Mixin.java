package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A block of a 1.14 to 1.16.5 mod that names its tool by state is dug at that state's speed ({@link Harvest1165#stateSpeed}). */
@Mixin(ItemStack.class)
public abstract class ItemStackStateSpeed1165Mixin {
    @ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"), require = 0)
    private float legacyconnector$byState(float speed, BlockState state) {
        return Harvest1165.answersByState(state.getBlock()) ? Harvest1165.stateSpeed((ItemStack) (Object) this, state, speed) : speed;
    }
}
