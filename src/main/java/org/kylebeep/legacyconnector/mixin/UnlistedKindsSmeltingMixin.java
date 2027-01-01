package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.recipe.UnlistedKinds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated furnace recipe does not take a kind its old entry refuses ({@link UnlistedKinds}). */
@Mixin(AbstractCookingRecipe.class)
public abstract class UnlistedKindsSmeltingMixin {
    @ModifyReturnValue(method = "matches(Lnet/minecraft/world/item/crafting/SingleRecipeInput;Lnet/minecraft/world/level/Level;)Z", at = @At("RETURN"))
    private boolean legacyconnector$oldKinds(boolean matches, SingleRecipeInput input, Level level) {
        return matches && !UnlistedKinds.refused((Recipe<?>) (Object) this, input, level);
    }
}
