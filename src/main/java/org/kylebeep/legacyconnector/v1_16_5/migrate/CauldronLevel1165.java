package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The cauldron of 1.16.5 and older: one block with a water level from 0 to 3. 1.17 made the filled one a block of its own ({@code water_cauldron}, level 1 to
 * 3) and left the empty one without a level, so a mod that read or set the level of an empty cauldron failed, and one that asked whether a block is the
 * cauldron did not know a filled one. {@link #LEVEL} is the property those mods have; the states of both blocks answer it ({@code StateHolderPropertyEqualsMixin}).
 */
public final class CauldronLevel1165 {
    private CauldronLevel1165() {}

    /** {@code CauldronBlock.LEVEL}. Here and not in {@link Cauldron1165}: states are asked for it while the game's blocks are still being made. */
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 3);

    /** The level of an empty or filled cauldron; null for another property or block. */
    public static Integer of(Object state, Property<?> property) {
        if (property != LEVEL || !(state instanceof BlockState s)) return null;
        if (s.is(Blocks.CAULDRON)) return 0;
        return s.is(Blocks.WATER_CAULDRON) ? s.getValue(LayeredCauldronBlock.LEVEL) : null;
    }

    /** The cauldron with that level: the empty block for 0; null for another property or block, or a level there never was. */
    public static BlockState with(Object state, Property<?> property, Comparable<?> level) {
        if (of(state, property) == null || !(level instanceof Integer n) || n < 0 || n > 3) return null;
        return n == 0 ? Blocks.CAULDRON.defaultBlockState() : Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, n);
    }

    /** {@code a == b} where one may be {@code Blocks.CAULDRON}: the filled cauldron was the same block. */
    public static boolean sameBlock(Object a, Object b) {
        return a == b || isCauldron(a) && isCauldron(b);
    }

    /** {@code a.equals(b)} there. */
    public static boolean equalBlocks(Object a, Object b) {
        return a.equals(b) || isCauldron(a) && isCauldron(b);
    }

    /** {@code block == Blocks.CAULDRON}. */
    public static boolean isCauldron(Object block) {
        return block == Blocks.CAULDRON || block == Blocks.WATER_CAULDRON;
    }

    /** {@code state.is(Blocks.CAULDRON)}. */
    public static boolean isCauldronState(BlockState state) {
        return isCauldron(state.getBlock());
    }

    /** {@code block instanceof CauldronBlock}. */
    public static boolean isCauldronBlock(Object block) {
        return block instanceof CauldronBlock || block == Blocks.WATER_CAULDRON;
    }

    /** {@code (CauldronBlock) block}: both cauldrons were the same object. */
    public static CauldronBlock asCauldron(Object block) {
        return block == Blocks.WATER_CAULDRON ? (CauldronBlock) Blocks.CAULDRON : (CauldronBlock) block;
    }

    /** What {@code CauldronBlock.setWaterLevel} did, for the game's cauldrons and a mod's own. */
    static void set(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState state, int n) {
        int water = Mth.clamp(n, 0, 3);
        BlockState next = with(state, LEVEL, water);
        if (next == null) next = state.setValue(LEVEL, water);
        level.setBlock(pos, next, 2);
        level.updateNeighbourForOutputSignal(pos, next.getBlock());
    }
}
