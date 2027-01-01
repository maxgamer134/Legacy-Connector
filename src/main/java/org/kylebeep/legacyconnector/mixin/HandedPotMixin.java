package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.core.HandedPot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A plant the game's pot does not take goes to the pot a legacy mod registered over it ({@link HandedPot}). */
@Mixin(FlowerPotBlock.class)
public abstract class HandedPotMixin {
    @ModifyReturnValue(method = "useItemOn", at = @At("RETURN"))
    private ItemInteractionResult legacyconnector$modsPot(ItemInteractionResult game, ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return HandedPot.use(game, stack, state, level, pos, player, hand, hit);
    }
}
