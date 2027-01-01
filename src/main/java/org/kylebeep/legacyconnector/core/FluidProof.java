package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * A legacy block that says itself which fluid does not flow into it, by its material as {@code BlockDynamicLiquid} of 1.7.10 and 1.12.2 asked it each time:
 * not into one that blocks movement, nor into a portal's (1.12.2 the structure void's too), nor into lava's or the flowing liquid's own. 1.21.1 names
 * the game's own portals, goes by what the block state was given when it was made, and stops at a side the collision box closes, which neither asked about.
 * A block of a kind today's game has stays where today's stays ({@link WaterKinds}); the material alone decides for every other.
 */
public interface FluidProof {
    /** Whether the fluid stays out; null when the block could not be asked. */
    Boolean mcc$fluidProof(BlockState state, Fluid fluid);

    /** Whether the block is of the water material, which lava turns to stone, or is turned to stone by ({@link LavaOnOldWater}). */
    boolean mcc$waterMaterial(BlockState state);

    /** Whether the block is of the lava material ({@link MaterialLava}). */
    boolean mcc$lavaMaterial(BlockState state);

    static boolean lava(BlockState state) {
        return state.getBlock() instanceof FluidProof block && block.mcc$lavaMaterial(state);
    }

    static boolean water(BlockState state) {
        return state.getBlock() instanceof FluidProof block && block.mcc$waterMaterial(state);
    }

    /** What tells which of today's blocks it is a kind of. */
    WaterKinds.Known mcc$waterKind();

    /** Whether the old game kept the fluid out. */
    static boolean refuses(BlockState state, Fluid fluid) {
        return Boolean.TRUE.equals(original(state, fluid));
    }

    /** The old game's answer for a legacy block; null for every other block, for one that could not be asked and for one that holds fluids, which the game asks itself. */
    private static Boolean original(BlockState state, Fluid fluid) {
        return state.getBlock() instanceof FluidProof block && !(block instanceof LiquidBlockContainer) ? block.mcc$fluidProof(state, fluid) : null;
    }

    /** The original's answer, but a block the fluid could wash away stays when today's of its kind does; a data pack's tags come first. */
    private static Boolean answer(BlockState state, Fluid fluid, Predicate<BlockState> asks) {
        Boolean original = original(state, fluid);
        if (original == null) return null;
        if (state.is(WaterKinds.STAYS)) return true;
        if (state.is(WaterKinds.WASHED_AWAY)) return false;
        return original || WaterKinds.stays((FluidProof) state.getBlock(), asks);
    }

    /** {@code FlowingFluid.canHoldFluid}: a legacy block's answer in place of {@code game}, the game's. {@code asks} is the game's question for a block of its own. */
    static boolean holds(boolean game, BlockState state, Fluid fluid, Predicate<BlockState> asks) {
        Boolean proof = answer(state, fluid, asks);
        return proof == null ? game : !proof;
    }

    /** {@code FlowingFluid.canPassThroughWall}: the collision box of a legacy block the fluid flows into closes no side. */
    static boolean passes(boolean game, Direction direction, BlockGetter level, BlockPos pos, BlockState state, BlockPos toPos, BlockState to, Fluid fluid,
            Predicate<BlockState> asks) {
        if (game) return true;
        boolean here = Boolean.FALSE.equals(answer(state, fluid, asks)), there = Boolean.FALSE.equals(answer(to, fluid, asks));
        return (here || there) && !Shapes.mergedFaceOccludes(here ? Shapes.empty() : state.getCollisionShape(level, pos),
                there ? Shapes.empty() : to.getCollisionShape(level, toPos), direction);
    }
}
