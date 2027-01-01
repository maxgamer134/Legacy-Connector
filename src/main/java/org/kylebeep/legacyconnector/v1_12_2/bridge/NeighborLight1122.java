package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * {@code Block.useNeighborBrightness}: such a block has no light of its own to show, it is as bright as the brightest of the places above and beside it
 * ({@code World.getLightFromNeighborsFor}; the place below is only asked while a chunk is built, {@code ChunkCache.getLightForExt}). A thin gauge that
 * lets no light through is black without it.
 */
public final class NeighborLight1122 {
    private static final Direction[] ASKED = {Direction.UP, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    private NeighborLight1122() {}

    /** Whether a hosted block's state asks for its neighbours' light. The game's own blocks are lit the game's way, unless a coremod made them ask. */
    public static boolean asks(BlockState state) {
        return state.getBlock() instanceof Legacy1122Block host && host.mcc$usesNeighborBrightness(state) || StateEdits1122.takesNeighborLight(state);
    }

    /** The brightest of the five places, by {@code light}. */
    public static int brightest(BlockPos pos, ToIntFunction<BlockPos> light) {
        int best = 0;
        for (Direction side : ASKED) best = Math.max(best, light.applyAsInt(pos.relative(side)));
        return best;
    }

    /**
     * The packed light ({@code getCombinedLight}): the neighbours', and at least {@code own}. A chunk being built asked the place below too
     * ({@code ChunkCache}), the world did not.
     */
    public static int packed(BlockAndTintGetter level, int own, BlockPos pos, boolean below) {
        int sky = brightest(pos, p -> level.getBrightness(LightLayer.SKY, p));
        int block = Math.max(own, brightest(pos, p -> level.getBrightness(LightLayer.BLOCK, p)));
        if (below) {
            sky = Math.max(sky, level.getBrightness(LightLayer.SKY, pos.below()));
            block = Math.max(block, level.getBrightness(LightLayer.BLOCK, pos.below()));
        }
        return sky << 20 | block << 4;
    }

    /**
     * For a renderer that takes the light of a block it cannot see through as 0 without asking the game: the packed light the block is drawn in while a chunk
     * is built, or -1 where 0 is right. A block that shines was asked for its light, and one drawn at full light keeps it.
     */
    public static int whereSolid(BlockAndTintGetter level, BlockState state, BlockPos pos) {
        if (!asks(state) || !state.isSolidRender(level, pos) || state.getLightEmission(level, pos) != 0 || state.emissiveRendering(level, pos)) return -1;
        return packed(level, 0, pos, true);
    }
}
