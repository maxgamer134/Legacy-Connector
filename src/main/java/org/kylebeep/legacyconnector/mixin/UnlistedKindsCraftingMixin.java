package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.recipe.UnlistedKinds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated recipe does not take a kind its old one refuses ({@link UnlistedKinds}). */
@Mixin({ShapedRecipe.class, ShapelessRecipe.class})
public abstract class UnlistedKindsCraftingMixin {
    @ModifyReturnValue(method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z", at = @At("RETURN"))
    private boolean legacyconnector$oldKinds(boolean matches, CraftingInput input, Level level) {
        return matches && !UnlistedKinds.refused((Recipe<?>) (Object) this, input, level);
    }
}
