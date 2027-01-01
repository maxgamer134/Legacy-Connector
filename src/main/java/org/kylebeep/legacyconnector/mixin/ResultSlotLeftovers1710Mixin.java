package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.adapter.CraftedLeftovers1710;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The container items of 1.7.10 mods' ingredients go to the player who takes the result ({@link CraftedLeftovers1710}). */
@Mixin(ResultSlot.class)
public abstract class ResultSlotLeftovers1710Mixin {
    @Shadow @Final private Player player;

    @WrapOperation(method = "onTake", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/RecipeManager;getRemainingItemsFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<ItemStack> legacyconnector$toThePlayer(RecipeManager recipes, RecipeType<?> type, RecipeInput input, Level level,
            Operation<NonNullList<ItemStack>> original) {
        NonNullList<ItemStack> left = original.call(recipes, type, input, level);
        return input instanceof CraftingInput grid ? CraftedLeftovers1710.give(player, grid, left) : left;
    }
}
