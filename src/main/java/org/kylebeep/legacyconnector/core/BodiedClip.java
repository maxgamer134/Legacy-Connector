package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The line of an old {@code World.rayTraceBlocks} that passes blocks without a collision box: a block that has one is hit at the box it is selected by, not at the
 * collision box (a fence is one block high to an arrow, soul sand a full one).
 */
public final class BodiedClip extends ClipContext {
    private final CollisionContext context;

    public BodiedClip(Vec3 from, Vec3 to, Fluid fluid, CollisionContext context) {
        super(from, to, Block.OUTLINE, fluid, context);
        this.context = context;
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        // one layer of snow had a flat box, not none
        VoxelShape body = state.getCollisionShape(level, pos, context);
        // a block with a trace of its own has been asked for it above (TraceContext): not a second time
        if (context instanceof TraceContext<?> trace && trace.at(pos) != null) return body;
        boolean passed = !state.is(net.minecraft.world.level.block.Blocks.SNOW) && body.isEmpty();
        return passed ? Shapes.empty() : super.getBlockShape(state, level, pos);
    }
}
