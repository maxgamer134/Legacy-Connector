package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Replaces the player's food data (legacy {@code EntityPlayer.foodStats} set to a mod's own). */
@Mixin(Player.class)
public interface PlayerFoodDataAccess {
    @Accessor("foodData")
    void legacyconnector$setFoodData(FoodData data);
}
