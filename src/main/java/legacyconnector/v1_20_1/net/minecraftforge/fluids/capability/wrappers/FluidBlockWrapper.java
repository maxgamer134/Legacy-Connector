package legacyconnector.v1_20_1.net.minecraftforge.fluids.capability.wrappers;

import legacyconnector.v1_20_1.net.minecraftforge.fluids.IFluidBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Forge 1.20.1's {@code FluidBlockWrapper}: a placed fluid block as a one-tank handler. The tank holds what a simulated drain of the block answers, the
 * capacity follows from how full the block says it is, and a drain takes the whole content or nothing. 1.21.1 builds these through {@code FluidUtil} and
 * no longer ships the class.
 */
public class FluidBlockWrapper implements IFluidHandler {
    protected final IFluidBlock fluidBlock;
    protected final Level world;
    protected final BlockPos blockPos;

    /** {@code new FluidBlockWrapper(IFluidBlock, level, pos)} of 1.20.1. */
    public FluidBlockWrapper(IFluidBlock fluidBlock, Level world, BlockPos blockPos) {
        this.fluidBlock = fluidBlock;
        this.world = world;
        this.blockPos = blockPos;
    }

    /** One of the game's own liquid blocks: a source block drains as one bucket, a bucket of its fluid places the source block. */
    public FluidBlockWrapper(LiquidBlock fluidBlock, Level world, BlockPos blockPos) {
        this(fluidBlock instanceof IFluidBlock own ? own : new Liquid(fluidBlock), world, blockPos);
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return tank == 0 ? fluidBlock.drain(world, blockPos, FluidAction.SIMULATE) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        FluidStack stored = getFluidInTank(tank);
        if (!stored.isEmpty()) {
            float filledPercentage = fluidBlock.getFilledPercentage(world, blockPos);
            if (filledPercentage > 0) return (int) (stored.getAmount() / filledPercentage);
        }
        return FluidType.BUCKET_VOLUME;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack.getFluid() == fluidBlock.getFluid();
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return fluidBlock.place(world, blockPos, resource, action);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !fluidBlock.canDrain(world, blockPos) || resource.getFluid() != fluidBlock.getFluid()) return FluidStack.EMPTY;
        FluidStack simulated = fluidBlock.drain(world, blockPos, FluidAction.SIMULATE);
        if (simulated.getAmount() > resource.getAmount() || !FluidStack.isSameFluidSameComponents(resource, simulated)) return FluidStack.EMPTY;
        return (action.execute() ? fluidBlock.drain(world, blockPos, FluidAction.EXECUTE) : simulated).copy();
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0 || !fluidBlock.canDrain(world, blockPos)) return FluidStack.EMPTY;
        FluidStack simulated = fluidBlock.drain(world, blockPos, FluidAction.SIMULATE);
        if (simulated.getAmount() > maxDrain) return FluidStack.EMPTY;
        return (action.execute() ? fluidBlock.drain(world, blockPos, FluidAction.EXECUTE) : simulated).copy();
    }

    /** A liquid block of the game as Forge's fluid block. */
    private record Liquid(LiquidBlock block) implements IFluidBlock {
        /** The source fluid of the block (its default state is the source level). */
        @Override
        public Fluid getFluid() {
            return block.defaultBlockState().getFluidState().getType();
        }

        @Override
        public int place(Level level, BlockPos pos, FluidStack stack, FluidAction action) {
            if (stack.getAmount() < FluidType.BUCKET_VOLUME || stack.getFluid() != getFluid()) return 0;
            if (action.execute()) level.setBlock(pos, block.defaultBlockState(), 11);
            return FluidType.BUCKET_VOLUME;
        }

        @Override
        public FluidStack drain(Level level, BlockPos pos, FluidAction action) {
            if (!canDrain(level, pos)) return FluidStack.EMPTY;
            if (action.execute()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 11);
            return new FluidStack(getFluid(), FluidType.BUCKET_VOLUME);
        }

        @Override
        public boolean canDrain(Level level, BlockPos pos) {
            FluidState state = level.getFluidState(pos);
            return state.isSource() && state.getType() == getFluid();
        }

        @Override
        public float getFilledPercentage(Level level, BlockPos pos) {
            return canDrain(level, pos) ? 1 : 0;
        }
    }
}
