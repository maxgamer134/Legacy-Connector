package org.kylebeep.legacyconnector.core;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * What a door of the game did up to 1.12 when a block beside it changed: an upper half without its lower one went, a lower half went without its upper one
 * or without a floor, and took the upper one along. Today's door does that in its shape update alone, which a half that is written beside the wrong block
 * never gets: where two parts of a building cut a door in two, half a door stayed.
 */
public final class DoorHalves {
    private DoorHalves() {}

    /**
     * The door at {@code p}, if there is one, hears that something beside it changed.
     *
     * @param at the block at a position, null where it can't be read: the door stays then
     * @param floor whether the block at a position carries a door
     * @param clear puts air in the place of the block
     * @param drop the door is lost as an item (its lower half, the state given)
     */
    public static void neighbourChanged(BlockPos p, Function<BlockPos, BlockState> at, Predicate<BlockPos> floor, java.util.function.Consumer<BlockPos> clear,
            BiConsumer<BlockPos, BlockState> drop) {
        BlockState state = at.apply(p);
        if (state == null || !(state.getBlock() instanceof DoorBlock) || !state.hasProperty(DoorBlock.HALF)) return;
        if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = at.apply(p.below());
            if (below != null && !below.is(state.getBlock())) clear.accept(p);
            return;
        }
        BlockState above = at.apply(p.above());
        if (above == null || at.apply(p.below()) == null) return;
        boolean whole = above.is(state.getBlock());
        boolean stands = floor.test(p.below());
        if (whole && stands) return;
        clear.accept(p);
        if (whole) clear.accept(p.above());
        drop.accept(p, state);
    }

    /** The air a removed half leaves. */
    public static BlockState gone() {
        return Blocks.AIR.defaultBlockState();
    }
}
