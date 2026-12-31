package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * What 1.7.10's two height maps counted. {@code Chunk.heightMap} (getHeightValue, canBlockSeeTheSky) stood above the topmost block with a light
 * opacity; {@code precipitationHeightMap} and getTopSolidOrLiquidBlock went by {@code Material.blocksMovement}. The modern maps go by the modern
 * block's motion flag, which a hosted block also gets for a collision box of its own: a block of a passable, clear material that things can stand on
 * (a cloud) counted as ground, and structures that ask for the ground were built in the sky.
 */
public final class SurfaceBlocks {
    private SurfaceBlocks() {
    }

    /** {@code Material.blocksMovement} of a hosted 1.7.10 block; the modern flag of any other block. */
    public static boolean blocksMovement(BlockState state) {
        if (state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block legacy && legacy.getMaterial() != null) {
            return legacy.getMaterial().blocksMovement();
        }
        return state.blocksMotion();
    }

    /**
     * What 1.7.10's getTopSolidOrLiquidBlock stops at: a material that blocks movement and is not that of leaves, of a block that does not call itself
     * foliage there.
     *
     * @param legacyY the height as the mod sees it
     */
    public static boolean ground(World world, BlockState state, int x, int legacyY, int z) {
        if (!blocksMovement(state)) return false;
        if (!(state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block legacy && legacy.getMaterial() != null)) return !leaves(state);
        if (legacy.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves) return false;
        try {
            return !legacy.isFoliage(world, x, legacyY, z);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFoliage", legacy, e, null);
            return true;
        }
    }

    /** Leaves, a mod's own too, as the modern game tells them. */
    public static boolean leaves(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock || state.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    /**
     * Whether the block counts in 1.7.10's {@code Chunk.heightMap}: its 1.7.10 light opacity there, or the modern one of a block 1.7.10 never had.
     *
     * @param legacyY the height as the mod sees it, {@code p} being the modern position
     */
    public static boolean dimsLight(World world, BlockGetter blocks, BlockState state, BlockPos p, int legacyY) {
        if (state.isAir()) return false;
        Block legacy = BlockBridge.legacyBlock(state);
        if (legacy == null || legacy.mcc$modernOnly()) return state.getLightBlock(blocks, p) != 0;
        try {
            return (world == null ? legacy.getLightOpacity() : legacy.getLightOpacity(world, p.getX(), legacyY, p.getZ())) != 0;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getLightOpacity", legacy, e, null);
            return legacy.getLightOpacity() != 0;
        }
    }
}
