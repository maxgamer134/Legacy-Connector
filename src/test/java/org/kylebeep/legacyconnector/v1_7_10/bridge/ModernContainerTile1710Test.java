package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cofh.api.energy.IEnergyReceiver;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.IBlockCapabilityProvider;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A modern machine that is a container and takes power and fluid: old code finds all three in the one tile, as a 1.7.10 machine had them. */
class ModernContainerTile1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Map<BlockCapability<?, ?>, List<?>> BEFORE = new HashMap<>();
    private static Map<String, Object> fluids;
    private static boolean hadWater;

    /** Takes power and fluid from above only. */
    private static class Machine extends BarrelBlockEntity {
        final EnergyStorage power = new EnergyStorage(5000, 800, 0);
        final FluidTank tank = new FluidTank(4000);

        Machine() {
            super(AT, Blocks.BARREL.defaultBlockState());
        }

        @Override
        public void setChanged() {
            // there is no chunk to save
        }
    }

    /** Its first slot is open from above, the second from below. */
    private static final class Faced extends Machine implements WorldlyContainer {
        @Override
        public int[] getSlotsForFace(Direction side) {
            return side == Direction.UP ? new int[] {0} : side == Direction.DOWN ? new int[] {1} : new int[0];
        }

        @Override
        public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
            return side == Direction.UP && slot == 0;
        }

        @Override
        public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
            return side == Direction.DOWN && slot == 1;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Block, List<?>> providers(BlockCapability<?, ?> capability) throws ReflectiveOperationException {
        var field = BlockCapability.class.getDeclaredField("providers");
        field.setAccessible(true);
        return (Map<Block, List<?>>) field.get(capability);
    }

    private static <T> void offer(BlockCapability<T, Direction> capability, java.util.function.Function<Machine, T> what) throws ReflectiveOperationException {
        BEFORE.put(capability, providers(capability).get(Blocks.BARREL));
        IBlockCapabilityProvider<T, Direction> provider = (level, pos, state, be, side) -> be instanceof Machine m && side == Direction.UP ? what.apply(m) : null;
        providers(capability).put(Blocks.BARREL, List.of(provider));
    }

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        offer(Capabilities.EnergyStorage.BLOCK, m -> m.power);
        offer(Capabilities.FluidHandler.BLOCK, m -> m.tank);
        var modern = FluidBridge.class.getDeclaredField("MODERN"); // the game makes this entry when the fluids are registered
        modern.setAccessible(true);
        fluids = (Map<String, Object>) modern.get(null);
        hadWater = fluids.containsKey("water");
        fluids.putIfAbsent("water", net.minecraft.world.level.material.Fluids.WATER);
    }

    @AfterAll
    static void putBack() throws ReflectiveOperationException {
        for (var e : BEFORE.entrySet()) {
            if (e.getValue() == null) providers(e.getKey()).remove(Blocks.BARREL);
            else providers(e.getKey()).put(Blocks.BARREL, e.getValue());
        }
        if (!hadWater) fluids.remove("water");
    }

    private static TileEntity view(BlockEntity be) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(AT, be.getBlockState()));
        level.writes = true;
        level.tiles.put(AT, be);
        be.setLevel(level);
        return TileEntityBridge.viewOf(be);
    }

    @Test
    void aMachineWithSlotsTakesPowerAndFluid() throws ReflectiveOperationException {
        var machine = new Machine();
        TileEntity view = view(machine);

        var power = assertInstanceOf(IEnergyReceiver.class, view);
        assertTrue(power.canConnectEnergy(ForgeDirection.UP));
        assertFalse(power.canConnectEnergy(ForgeDirection.DOWN), "the side decides");
        assertEquals(800, power.receiveEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, power.receiveEnergy(ForgeDirection.NORTH, 1000, false));
        assertEquals(800, machine.power.getEnergyStored());
        assertEquals(5000, power.getMaxEnergyStored(ForgeDirection.UP));

        var tank = assertInstanceOf(IFluidHandler.class, view);
        assertEquals(4000, tank.fill(ForgeDirection.UP, new FluidStack(FluidRegistry.WATER, 6000), true));
        assertEquals(4000, machine.tank.getFluidAmount());
        tank.drain(ForgeDirection.UP, 1000, true);
        assertEquals(3000, machine.tank.getFluidAmount());
        assertEquals(4000, tank.getTankInfo(ForgeDirection.UP)[0].capacity);
        assertEquals(0, tank.getTankInfo(ForgeDirection.DOWN).length);

        var slots = assertInstanceOf(IInventory.class, view);
        machine.setItem(2, new ItemStack(Items.COAL, 7));
        assertEquals(27, slots.getSizeInventory());
        assertEquals(7, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(slots.getStackInSlot(2)));
        slots.decrStackSize(2, 3);
        assertEquals(4, machine.getItem(2).getCount());
        assertFalse(view instanceof ISidedInventory, "its slots do not depend on the face");
    }

    @Test
    void itsFacesKeepTheirSlots() throws ReflectiveOperationException {
        var machine = new Faced();
        TileEntity view = view(machine);
        assertEquals(500, assertInstanceOf(IEnergyReceiver.class, view).receiveEnergy(ForgeDirection.UP, 500, false));
        var sided = assertInstanceOf(ISidedInventory.class, view);
        assertArrayEquals(new int[] {0}, sided.getAccessibleSlotsFromSide(1));
        assertArrayEquals(new int[] {1}, sided.getAccessibleSlotsFromSide(0));
        assertTrue(sided.canInsertItem(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.coal), 1));
        assertFalse(sided.canExtractItem(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.coal), 1));

        // another machine is put where the first stood: the tile is that one's in every part
        var next = new Faced();
        view(next);
        view.mcc$show(next);
        next.setItem(1, new ItemStack(Items.COAL, 9));
        assertEquals(100, ((IEnergyReceiver) view).receiveEnergy(ForgeDirection.UP, 100, false));
        assertEquals(100, next.power.getEnergyStored());
        assertEquals(500, machine.power.getEnergyStored());
        assertEquals(9, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(sided.getStackInSlot(1)));
    }

    /** A cable or a pipe must not take a chest for a machine. */
    @Test
    void aContainerWithoutPowerIsOnlySlots() throws ReflectiveOperationException {
        TileEntity view = view(new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState()));
        assertInstanceOf(IInventory.class, view);
        assertFalse(view instanceof IEnergyReceiver);
        assertFalse(view instanceof IFluidHandler);
    }

    /** A bridge's own view comes before the container's. */
    @Test
    void aBridgeShowsItsTile() throws ReflectiveOperationException {
        var own = new TileEntity();
        java.util.function.Function<BlockEntity, TileEntity> bridge = be -> be instanceof Faced ? own : null;
        TileEntityBridge.BRIDGED.add(bridge);
        try {
            assertSame(own, view(new Faced()));
            assertInstanceOf(ModernContainerTile.class, view(new Machine()));
        } finally {
            TileEntityBridge.BRIDGED.remove(bridge);
        }
    }

    /** As an engine, which turns toward the neighbour that takes its power. */
    private static final class TurnsToGold extends Block {
        static final BooleanProperty FOUND = BooleanProperty.create("found");

        TurnsToGold() {
            super(BlockBehaviour.Properties.of());
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FOUND);
        }

        @Override
        public BlockState rotate(BlockState state, LevelAccessor level, BlockPos pos, Rotation rotation) {
            return state.setValue(FOUND, level.getBlockState(pos.east()).is(Blocks.GOLD_BLOCK));
        }
    }

    @Test
    void aBlockThatTurnsByItsPlaceIsAskedThere() throws ReflectiveOperationException {
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze(); // a block is made; left open, as the other tests that make blocks do
        BlockState state = new TurnsToGold().defaultBlockState().setValue(TurnsToGold.FOUND, false);
        var level = BlocksLevel.of(Map.of(AT, state, AT.east(), Blocks.GOLD_BLOCK.defaultBlockState())).writable().withServer();
        assertTrue(BlockBridge.rotateVanilla(BlockBridge.legacyBlock(state), World.mcc$wrap(level), 3, 70, 5, ForgeDirection.UP));
        assertTrue(level.getBlockState(AT).getValue(TurnsToGold.FOUND));
    }
}
