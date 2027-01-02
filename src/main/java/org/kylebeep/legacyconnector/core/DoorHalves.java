package org.kylebeep.legacyconnector.core;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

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

    /**
     * Today's door keeps facing, open, hinge and powered in both halves; up to 1.12 the lower half held facing and open, the upper one hinge and power, and
     * each was read together with the other. Code that writes the blocks of a chunk itself writes the halves one by one, each with defaults for what it does
     * not hold, so once both are there they are put together; the halves of a double plant the same way ({@link PlantHalves}).
     *
     * @param at the block at a position, null where it can't be read
     * @param partner writes the other half, asking no block about it
     * @return what to have at {@code p}
     */
    public static BlockState paired(BlockPos p, BlockState state, Function<BlockPos, BlockState> at, BiConsumer<BlockPos, BlockState> partner) {
        if (state.getBlock() instanceof DoublePlantBlock) return PlantHalves.join(p, state, at, partner);
        if (!(state.getBlock() instanceof DoorBlock) || !state.hasProperty(DoorBlock.HALF)) return state;
        boolean upper = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
        BlockPos otherPos = upper ? p.below() : p.above();
        BlockState other = at.apply(otherPos);
        if (other == null || other.getBlock() != state.getBlock() || other.getValue(DoorBlock.HALF) == state.getValue(DoorBlock.HALF)) return state;
        BlockState lower = upper ? other : state, top = upper ? state : other;
        BlockState low = lower.setValue(DoorBlock.HINGE, top.getValue(DoorBlock.HINGE)).setValue(DoorBlock.POWERED, top.getValue(DoorBlock.POWERED));
        BlockState high = low.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        BlockState otherPaired = upper ? low : high;
        if (otherPaired != other) partner.accept(otherPos, otherPaired);
        return upper ? high : low;
    }

    /**
     * A chunk filled block by block from a legacy generator's primer or block arrays: each half of a door and of a double plant was written with defaults for
     * what it does not hold, so every pair is put together.
     */
    public static void pairAll(ChunkAccess chunk) {
        var sections = chunk.getSections();
        var pos = new BlockPos.MutableBlockPos();
        for (int s = 0; s < sections.length; s++) {
            if (!sections[s].maybeHas(DoorHalves::halved)) continue;
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(s));
            for (int i = 0; i < 4096; i++) {
                BlockState state = sections[s].getBlockState(i & 15, i >> 8, i >> 4 & 15);
                if (!halved(state)) continue;
                pos.set(chunk.getPos().getMinBlockX() + (i & 15), bottom + (i >> 8), chunk.getPos().getMinBlockZ() + (i >> 4 & 15));
                BlockState made = paired(pos, state, q -> chunk.isOutsideBuildHeight(q) ? null : chunk.getBlockState(q), (q, half) -> chunk.setBlockState(q, half, false));
                if (made != state) chunk.setBlockState(pos, made, false);
            }
        }
    }

    /** Whether {@link #paired} has anything to do for this block. */
    public static boolean halved(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof DoublePlantBlock;
    }

    /** The air a removed half leaves. */
    public static BlockState gone() {
        return Blocks.AIR.defaultBlockState();
    }
}
