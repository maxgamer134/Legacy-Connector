package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyRecipeIds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Binds the id a legacy mod built a recipe with to the recipe, at the end of the vanilla base class constructor ({@link LegacyRecipeIds}). */
@Mixin({ShapedRecipe.class, ShapelessRecipe.class, CustomRecipe.class, AbstractCookingRecipe.class, SingleItemRecipe.class,
        SmithingTransformRecipe.class, SmithingTrimRecipe.class})
public abstract class LegacyRecipeIdBindMixin {
    @Inject(method = "<init>*", at = @At("RETURN"), require = 0)
    private void legacyconnector$bindLegacyId(CallbackInfo ci) {
        LegacyRecipeIds.bind(this);
    }
}
