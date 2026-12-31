package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.flatten.ToldByTile;
import org.kylebeep.legacyconnector.core.worldgen.KeptLand;

/**
 * The note and the last redstone state of the game's note block, for the tile entity legacy mods get for it. They were fields of one tile entity that
 * stayed with the block; today they are the block's state, so each read and write of the fields goes there, whichever view it is made through. As with the
 * field, a write tells no neighbour. A block in a chunk that is not loaded is left alone: the view keeps what it last saw.
 */
public final class NoteState {
    private NoteState() {}

    private static BlockState at(LevelAccessor level, BlockPos pos) {
        BlockState state = KeptLand.state(level, pos);
        return state != null && notes(state) ? state : null;
    }

    private static boolean notes(BlockState state) {
        return state.hasProperty(NoteBlock.NOTE) && state.hasProperty(NoteBlock.POWERED);
    }

    public static byte note(LevelAccessor level, BlockPos pos, byte seen) {
        BlockState state = at(level, pos);
        return state == null ? seen : state.getValue(NoteBlock.NOTE).byteValue();
    }

    public static void setNote(LevelAccessor level, BlockPos pos, byte note) {
        ToldByTile.change(level, pos, state -> notes(state) ? ToldByTile.note(state, note) : state);
    }

    public static boolean powered(LevelAccessor level, BlockPos pos, boolean seen) {
        BlockState state = at(level, pos);
        return state == null ? seen : state.getValue(NoteBlock.POWERED);
    }

    public static void setPowered(LevelAccessor level, BlockPos pos, boolean powered) {
        ToldByTile.change(level, pos, state -> notes(state) ? state.setValue(NoteBlock.POWERED, powered) : state);
    }
}
