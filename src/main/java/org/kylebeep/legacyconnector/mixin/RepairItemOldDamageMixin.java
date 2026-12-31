package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.kylebeep.legacyconnector.core.LegacyDurability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Two worn tools of an old mod in the crafting grid: the durability of the result is counted with the maximum the mod states (see {@link LegacyDurability}). */
@Mixin(RepairItemRecipe.class)
public abstract class RepairItemOldDamageMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"), require = 0)
    private void legacyconnector$oldDamage(CraftingInput input, HolderLookup.Provider registries, CallbackInfoReturnable<ItemStack> cir) {
        LegacyDurability.combinedInGrid(input.items(), cir.getReturnValue());
    }
}
