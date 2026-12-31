package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** {@code FluidUtil}'s stow form for a stack of containers, and placing a fluid from a container. */
class FluidUtilMoves1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static final class Cell extends Item {
        @Override
        public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
            return new FluidHandlerItemStack(stack, 2000);
        }
    }

    private static int held(ItemStack stack) {
        var fluid = FluidUtil.getFluidContained(stack);
        return fluid == null ? 0 : fluid.amount;
    }

    /** One of the stack is filled and put into the inventory; the answer is the rest of the stack. */
    @Test
    void oneContainerOfAStackIsFilledAndStowed() {
        var stack = new ItemStack(new Cell(), 4);
        var tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 3000), 8000);
        var inventory = new ItemStackHandler(4);

        var result = FluidUtil.tryFillContainerAndStow(stack, tank, inventory, Integer.MAX_VALUE, null);

        assertTrue(result.isSuccess());
        assertEquals(3, result.getResult().getCount());
        assertEquals(4, stack.getCount(), "the given stack is left alone");
        assertEquals(2000, held(inventory.getStackInSlot(0)));
        assertEquals(1000, tank.getFluidAmount());
    }

    private static class Plot extends World {
        IBlockState state;
        List<BlockPos> destroyed;
        IBlockState placed;

        Plot() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override public IBlockState getBlockState(BlockPos pos) { return state; }
        @Override public boolean isAirBlock(BlockPos pos) { return false; }
        @Override public boolean setBlockState(BlockPos pos, IBlockState newState, int flags) { placed = newState; state = newState; return true; }
        @Override public boolean destroyBlock(BlockPos pos, boolean dropBlock) { destroyed.add(pos); return true; }
        @Override public void playSound(EntityPlayer player, BlockPos pos, SoundEvent sound, SoundCategory category, float volume, float pitch) { }
    }

    /** Vanilla liquids are set over a plant directly: Forge's handler for them does not break it first, so nothing is dropped. */
    @Test
    void waterPlacedOnAPlantReplacesItWithoutBreakingIt() throws Exception {
        var world = Allocated.of(Plot.class);
        world.state = new Block(Material.PLANTS) { }.getDefaultState();
        world.destroyed = new ArrayList<>();
        var cell = new ItemStack(new Cell(), 1);
        FluidUtil.getFluidHandler(cell).fill(new FluidStack(FluidRegistry.WATER, 1000), true);

        var result = FluidUtil.tryPlaceFluid((EntityPlayer) null, world, BlockPos.ORIGIN, cell, new FluidStack(FluidRegistry.WATER, 1000));

        assertTrue(result.isSuccess());
        assertEquals(0, held(result.getResult()));
        assertEquals(Material.WATER, world.placed.getMaterial());
        assertEquals(List.of(), world.destroyed);
    }
}
