package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.fluids.IFluidBlock;
import legacyconnector.v1_20_1.net.minecraftforge.fluids.capability.wrappers.FluidBlockWrapper;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's FluidBlockWrapper over a mod's fluid block: contents, capacity and drains as its bytecode answers them. */
class FluidBlockWrapper1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A finite fluid block: {@code amount} of water at {@code filled}; a drain empties it. */
    private static final class Pool implements IFluidBlock {
        int amount;
        final float filled;
        boolean open = true;

        Pool(int amount, float filled) {
            this.amount = amount;
            this.filled = filled;
        }

        @Override
        public Fluid getFluid() {
            return Fluids.WATER;
        }

        @Override
        public int place(Level level, BlockPos pos, FluidStack stack, FluidAction action) {
            return stack.isEmpty() ? -1 : stack.getAmount();
        }

        @Override
        public FluidStack drain(Level level, BlockPos pos, FluidAction action) {
            FluidStack out = new FluidStack(Fluids.WATER, amount);
            if (action.execute()) amount = 0;
            return out;
        }

        @Override
        public boolean canDrain(Level level, BlockPos pos) {
            return open;
        }

        @Override
        public float getFilledPercentage(Level level, BlockPos pos) {
            return filled;
        }
    }

    private static IFluidHandler over(Pool pool) {
        return new FluidBlockWrapper(pool, null, BlockPos.ZERO);
    }

    @Test
    void theTankHoldsWhatASimulatedDrainAnswers() {
        Pool pool = new Pool(500, 0.5F);
        IFluidHandler h = over(pool);
        assertEquals(1, h.getTanks());
        assertEquals(500, h.getFluidInTank(0).getAmount());
        assertEquals(Fluids.WATER, h.getFluidInTank(0).getFluid());
        assertEquals(500, pool.amount, "looking does not drain");
        assertTrue(h.getFluidInTank(1).isEmpty());
        pool.open = false;
        assertEquals(500, h.getFluidInTank(0).getAmount(), "the contents do not ask canDrain");
    }

    @Test
    void theCapacityFollowsFromHowFullTheBlockIs() {
        assertEquals(1000, over(new Pool(500, 0.5F)).getTankCapacity(0));
        assertEquals(4000, over(new Pool(1000, 0.25F)).getTankCapacity(0));
        assertEquals(1000, over(new Pool(500, 0)).getTankCapacity(0), "no percentage: a bucket");
        assertEquals(1000, over(new Pool(0, 0.25F)).getTankCapacity(0), "nothing stored: a bucket");
    }

    @Test
    void onlyTheBlocksOwnFluidIsValid() {
        IFluidHandler h = over(new Pool(1000, 1));
        assertTrue(h.isFluidValid(0, new FluidStack(Fluids.WATER, 1)));
        assertFalse(h.isFluidValid(0, new FluidStack(Fluids.LAVA, 1)));
    }

    @Test
    void aDrainTakesAllOrNothing() {
        Pool pool = new Pool(750, 0.75F);
        IFluidHandler h = over(pool);
        assertTrue(h.drain(749, FluidAction.EXECUTE).isEmpty(), "less than the block holds");
        assertTrue(h.drain(new FluidStack(Fluids.WATER, 749), FluidAction.EXECUTE).isEmpty());
        assertTrue(h.drain(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE).isEmpty(), "another fluid");
        assertEquals(750, pool.amount);
        pool.open = false;
        assertTrue(h.drain(1000, FluidAction.SIMULATE).isEmpty(), "a block that cannot be drained");
        pool.open = true;
        assertEquals(750, h.drain(1000, FluidAction.SIMULATE).getAmount());
        assertEquals(750, pool.amount);
        assertEquals(750, h.drain(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE).getAmount());
        assertEquals(0, pool.amount);
    }

    @Test
    void fillingAsksTheBlock() {
        IFluidHandler h = over(new Pool(0, 0));
        assertEquals(20, h.fill(new FluidStack(Fluids.WATER, 20), FluidAction.SIMULATE));
        assertEquals(-1, h.fill(FluidStack.EMPTY, FluidAction.SIMULATE), "an empty stack too: the block decides");
    }
}
