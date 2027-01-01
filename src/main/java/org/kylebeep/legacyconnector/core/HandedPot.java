package org.kylebeep.legacyconnector.core;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A mod's flower pot registered over the game's (one that takes more plants). The game's pots are a block for each plant today and hold no data, so the
 * mod's keeps a block of its own; a plant the game's empty pot does not take is offered to that one, which then stands there with the plant.
 */
public final class HandedPot {
    private HandedPot() {}

    private static volatile Supplier<BlockState> pot;

    /** The mod's pot, or null for none. */
    public static void set(Supplier<BlockState> state) {
        pot = state;
    }

    /** What a click on the game's pot answers, given what the game answered: the mod's pot takes the plant, or everything is as before. */
    public static ItemInteractionResult use(ItemInteractionResult game, ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return use(game, stack, state, level, pos, mods -> {
            ItemInteractionResult taken = mods.useItemOn(stack, level, player, hand, hit);
            return taken == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND
                    && mods.useWithoutItem(level, player, hit).consumesAction() ? ItemInteractionResult.sidedSuccess(level.isClientSide) : taken;
        });
    }

    /** {@code click}: the click on the mod's pot, which stands at the place by then. */
    static ItemInteractionResult use(ItemInteractionResult game, ItemStack stack, BlockState state, Level level, BlockPos pos, Function<BlockState, ItemInteractionResult> click) {
        var own = pot;
        if (own == null || game != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION || stack.isEmpty() || !state.is(Blocks.FLOWER_POT)) return game;
        BlockState mods = own.get();
        if (mods == null || mods.isAir() || mods.is(Blocks.FLOWER_POT)) return game;
        int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (!level.setBlock(pos, mods, quietly)) return game;
        boolean kept = false;
        try {
            ItemInteractionResult taken = click.apply(mods);
            kept = taken.consumesAction();
            return kept ? taken : game;
        } finally {
            if (!kept && level.getBlockState(pos).is(mods.getBlock())) level.setBlock(pos, state, quietly);
        }
    }
}
