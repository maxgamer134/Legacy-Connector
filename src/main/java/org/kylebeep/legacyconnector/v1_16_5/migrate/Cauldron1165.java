package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 1.16's {@code CauldronBlock} as the super class of a mod's block: 1.16's cauldron held its water level as {@code level} 0 to 3 in its own states;
 * 1.17 split it into the empty cauldron (no level) and the water cauldron ({@code level} 1 to 3). A 1.16 mod block that extends the cauldron and sets
 * its level to 0 in its constructor (Potions Master's cauldron) threw, and its whole registration handler with it. {@code SuperStandIn1165Pass} moves
 * only such a subclass here (other uses of {@code CauldronBlock} stay the game's, so vanilla cauldrons are still cauldrons); this class adds 1.16's
 * level property ({@link #LEVEL}, the one a 1.16 jar's {@code BlockStateProperties.LEVEL_CAULDRON} reads) to the block's states.
 */
public class Cauldron1165 extends CauldronBlock {
    /** 1.16's {@code BlockStateProperties.LEVEL_CAULDRON}: {@code level}, 0 to 3. */
    public static final IntegerProperty LEVEL = CauldronLevel1165.LEVEL;

    public Cauldron1165(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LEVEL, 0));
    }

    /** What a 1.16 jar's read of {@code BlockStateProperties.LEVEL_CAULDRON} answers (forward/1.16.5/mc-fields.tsv). */
    public static IntegerProperty level() {
        return LEVEL;
    }

    /** 1.16's method, which a mod's cauldron may override or call. */
    public void setWaterLevel(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState state, int water) {
        CauldronLevel1165.set(level, pos, state, water);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEVEL);
    }
}
