package org.kylebeep.legacyconnector.compat.forestry.machines;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.forestry.api.fuels.FuelManager;
import legacyconnector.v1_7_10.forestry.api.fuels.GeneratorFuel;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The three machines against the numbers and the saved data of Forestry 4.2.16. */
class ForestryMachinesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void noFuel() {
        FuelManager.generatorFuel.remove(FluidRegistry.WATER);
    }

    /** IC2's buffer without IC2. */
    private static final class Store implements EuStore {
        double capacity;
        double eu;

        Store(double capacity, double eu) {
            this.capacity = capacity;
            this.eu = eu;
        }

        @Override public double stored() { return eu; }
        @Override public double free() { return capacity - eu; }
        @Override public void capacity(int most) { capacity = most; }
        @Override public boolean canUse(double wanted) { return eu >= wanted; }

        @Override
        public boolean use(double wanted) {
            if (eu < wanted) return false;
            eu -= wanted;
            return true;
        }

        @Override public void add(double more) { eu += more; }
        @Override public void discharge(ItemStack stack, int most) {}
        @Override public void tick() {}
        @Override public void invalidate() {}
        @Override public void unload() {}
        @Override public void read(NBTTagCompound tag) {}
        @Override public void write(NBTTagCompound tag) {}
        @Override public void show(double shown) { eu = shown; }
    }

    // ---- electrical engine ----

    @Test
    void fiveEuMakeTwentyRfWithASignalOnly() {
        Store store = new Store(1000, 12);
        ElectricCore engine = new ElectricCore(store);
        engine.tick(false, null);
        assertEquals(12, store.eu);
        assertEquals(0, engine.energy.getEnergyStored());
        engine.tick(true, null);
        engine.tick(true, null);
        assertEquals(2, store.eu);
        assertEquals(40, engine.energy.getEnergyStored());
        assertEquals(20, engine.output);
        engine.tick(true, null);
        assertEquals(2, store.eu);
        assertEquals(40, engine.energy.getEnergyStored());
        assertEquals(0, engine.output);
    }

    @Test
    void circuitsChangeWhatTheEngineUsesAndMakes() {
        assertArrayEquals(new int[] {-3, -10}, EngineCircuit.change(EngineCircuit.CHOKE, EngineCircuit.EFFICIENCY, null, null));
        assertArrayEquals(new int[] {-2, -10}, EngineCircuit.change(EngineCircuit.CHOKE, EngineCircuit.CHOKE, EngineCircuit.CHOKE, EngineCircuit.CHOKE), "one choke counts");
        assertArrayEquals(new int[] {30, 80}, EngineCircuit.change(EngineCircuit.BOOST_2, EngineCircuit.BOOST_2, EngineCircuit.BOOST_2, null), "two boosts count");
        Store store = new Store(10, 10);
        ElectricCore engine = new ElectricCore(store);
        engine.fit(7, 20);
        assertEquals(24, store.capacity);
        engine.tick(true, null);
        assertEquals(10, store.eu, "12 EU a tick are not there");
        store.eu = 24;
        engine.tick(true, null);
        assertEquals(12, store.eu);
        assertEquals(40, engine.output);
        engine.fit(0, 0);
        engine.tick(true, null);
        assertEquals(7, store.eu);
        assertEquals(20, engine.output);
        assertEquals("forestry.electric.boost.2", EngineCircuit.BOOST_2.getId(), "a saved board's name of it");
    }

    @Test
    void theStrokeOfAColdEngine() {
        ElectricCore engine = new ElectricCore(new Store(1000, 0));
        engine.energy.setEnergyStored(5000);
        int[] got = {0};
        EngineCore.Target target = (energy, simulate) -> {
            if (!simulate) got[0] += energy;
            return energy;
        };
        assertTrue(engine.tick(true, target), "players hear of the engine's start");
        assertEquals(1, engine.stage);
        assertEquals(0, got[0], "energy flows during the stroke");
        engine.tick(true, target);
        assertEquals(2000, got[0], "at most 2000 RF in a tick");
        for (int i = 0; i < 7; i++) engine.tick(true, target);
        assertEquals(1, engine.stage); // 8 steps of 0.03
        engine.tick(true, target);
        assertEquals(2, engine.stage);
        for (int i = 0; i < 8; i++) engine.tick(true, target);
        assertEquals(0, engine.stage); // 0.5 after 17 steps
        assertEquals(5000, got[0]);
        assertEquals(0, engine.energy.getEnergyStored());
    }

    @Test
    void anOverheatedEngineCoolsDownBeforeItBurnsAgain() {
        Store store = new Store(1.0e6, 1.0e6);
        ElectricCore engine = new ElectricCore(store);
        engine.heat = 3000;
        engine.energy.setEnergyStored(100);
        engine.tick(true, null);
        assertTrue(engine.forceCooldown);
        assertEquals(1.0e6, store.eu);
        assertEquals(80, engine.energy.getEnergyStored());
        int ticks = 1;
        while (engine.forceCooldown && ticks < 5000) {
            engine.tick(true, null);
            ticks++;
        }
        assertFalse(engine.forceCooldown);
        assertTrue(ticks > 1500, "cooled down in " + ticks);
        assertTrue(store.eu < 1.0e6);
    }

    @Test
    void theTemperaturesOfAnEngine() {
        assertSame(EngineCore.Temperature.COOL, EngineCore.Temperature.of(599, 3000));
        assertSame(EngineCore.Temperature.WARMED_UP, EngineCore.Temperature.of(600, 3000));
        assertSame(EngineCore.Temperature.OPERATING_TEMPERATURE, EngineCore.Temperature.of(1350, 3000));
        assertSame(EngineCore.Temperature.RUNNING_HOT, EngineCore.Temperature.of(1950, 3000));
        assertSame(EngineCore.Temperature.OVERHEATING, EngineCore.Temperature.of(2550, 3000));
        assertSame(EngineCore.Temperature.MELTING, EngineCore.Temperature.of(3000, 3000));
    }

    @Test
    void theEngineStandsOnTheSideBehindIt() {
        double[][] up = MachineBlock.engineBoxes(ForgeDirection.UP), west = MachineBlock.engineBoxes(ForgeDirection.WEST);
        assertArrayEquals(new double[] {0, 0, 0, 1, 0.5, 1}, up[0]);
        assertArrayEquals(new double[] {0.25, 0.5, 0.25, 0.75, 1, 0.75}, up[1]);
        assertArrayEquals(new double[] {0.5, 0, 0, 1, 1, 1}, west[0]);
        assertArrayEquals(new double[] {0, 0.25, 0.25, 0.5, 0.75, 0.75}, west[1]);
    }

    // ---- bio generator ----

    @Test
    void theGeneratorUsesOneUnitOfFuelInItsTime() {
        FuelManager.generatorFuel.put(FluidRegistry.WATER, new GeneratorFuel(new FluidStack(FluidRegistry.WATER, 1), 32, 4));
        GeneratorTile tile = new GeneratorTile();
        Store store = new Store(300, 0);
        GeneratorCore core = new GeneratorCore();
        assertFalse(core.tick(tile.tank, store));
        assertEquals(0, tile.tank.fill(new FluidStack(FluidRegistry.LAVA, 5), true), "only fuels");
        assertEquals(5, tile.tank.fill(new FluidStack(FluidRegistry.WATER, 5), true));
        for (int i = 0; i < 3; i++) assertTrue(core.tick(tile.tank, store));
        assertEquals(96, store.eu);
        assertEquals(5, tile.tank.getFluidAmount());
        core.tick(tile.tank, store);
        assertEquals(4, tile.tank.getFluidAmount());
        for (int i = 0; i < 20; i++) core.tick(tile.tank, store);
        assertEquals(288, store.eu, "no room for 32 more");
        assertEquals(3, tile.tank.getFluidAmount());
    }

    // ---- rain tank ----

    @Test
    void rainFillsTheTankAndTheTankABucket() {
        RainTankTile tile = new RainTankTile();
        RainCore core = new RainCore();
        for (int i = 0; i < 100; i++) core.step(tile.tank, tile, true);
        assertEquals(1000, tile.tank.getFluidAmount());
        core.step(tile.tank, tile, false);
        assertEquals(1000, tile.tank.getFluidAmount());
        tile.setInventorySlotContents(RainCore.IN, new ItemStack(Items.bucket, 2));
        for (int i = 0; i < 12; i++) core.step(tile.tank, tile, false);
        assertNull(tile.getStackInSlot(RainCore.OUT));
        assertEquals(1, core.filling);
        core.step(tile.tank, tile, false);
        assertNotNull(tile.getStackInSlot(RainCore.OUT));
        assertSame(Items.water_bucket, tile.getStackInSlot(RainCore.OUT).getItem());
        assertEquals(1, Containers.size(tile.getStackInSlot(RainCore.IN)));
        assertEquals(0, tile.tank.getFluidAmount());
        for (int i = 0; i < 40; i++) core.step(tile.tank, tile, false);
        assertEquals(1, Containers.size(tile.getStackInSlot(RainCore.OUT)), "nothing out of an empty tank");
    }

    @Test
    void aFullContainerInTheSlotIsEmptied() {
        RainTankTile tile = new RainTankTile();
        tile.setInventorySlotContents(0, new ItemStack(Items.water_bucket));
        assertTrue(Containers.drain(tile.tank, tile, 0));
        assertEquals(1000, tile.tank.getFluidAmount());
        assertSame(Items.bucket, tile.getStackInSlot(0).getItem());
        assertFalse(Containers.drain(tile.tank, tile, 0));
        tile.setInventorySlotContents(0, new ItemStack(Items.lava_bucket));
        assertFalse(Containers.drain(tile.tank, tile, 0), "water only");
        assertSame(Items.lava_bucket, tile.getStackInSlot(0).getItem());
    }

    // ---- worlds of Forestry 4 ----

    private static NBTTagCompound slot(ItemStack stack) {
        NBTTagCompound one = new NBTTagCompound();
        one.setByte("Slot", (byte) 0);
        stack.writeToNBT(one);
        return one;
    }

    private static NBTTagList list(NBTTagCompound one) {
        NBTTagList list = new NBTTagList();
        list.appendTag(one);
        return list;
    }

    private static NBTTagCompound old(String items, ItemStack stack) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(items, list(slot(stack)));
        tag.setInteger("Orientation", 3);
        tag.setInteger("Access", 2);
        NBTTagCompound owner = new NBTTagCompound();
        owner.setString("Name", "someone");
        tag.setTag("owner", owner);
        return tag;
    }

    private static void sameAgain(MachineTile tile, MachineTile again, NBTTagCompound saved) {
        tile.readFromNBT(saved);
        NBTTagCompound written = new NBTTagCompound();
        tile.writeToNBT(written);
        for (Object key : saved.getKeySet()) assertEquals(saved.getTag((String) key), written.getTag((String) key), (String) key);
        again.readFromNBT(written);
        assertSame(tile.getStackInSlot(0).getItem(), again.getStackInSlot(0).getItem());
        assertSame(ForgeDirection.SOUTH, again.getOrientation());
    }

    @Test
    void aSavedRainTankKeepsItsWaterAndItems() {
        NBTTagCompound tag = old("Items", new ItemStack(Items.bucket, 3));
        NBTTagCompound tank = new NBTTagCompound();
        tank.setByte("tank", (byte) 0);
        new FluidStack(FluidRegistry.WATER, 12340).writeToNBT(tank);
        tag.setTag("tanks", list(tank));
        RainTankTile tile = new RainTankTile(), again = new RainTankTile();
        sameAgain(tile, again, tag);
        assertEquals(12340, tile.tank.getFluidAmount());
        assertEquals(12340, again.tank.getFluidAmount());
        assertSame(FluidRegistry.WATER, again.tank.getFluid().getFluid());
        assertEquals(3, Containers.size(again.getStackInSlot(0)));
    }

    @Test
    void aSavedEngineKeepsItsEnergyHeatAndCircuits() {
        NBTTagCompound tag = old("electrical", new ItemStack(Items.redstone, 1));
        NBTTagCompound storage = new NBTTagCompound(), manager = new NBTTagCompound();
        storage.setInteger("Energy", 43210);
        manager.setTag("EnergyStorage", storage);
        tag.setTag("EnergyManager", manager);
        tag.setInteger("EngineHeat", 1234);
        tag.setFloat("EngineProgress", 0.25F);
        tag.setBoolean("ForceCooldown", true);
        tag.setTag("sockets", list(slot(new ItemStack(Items.iron_ingot, 1))));
        ElectricalEngineTile tile = new ElectricalEngineTile(), again = new ElectricalEngineTile();
        sameAgain(tile, again, tag);
        assertEquals(43210, again.core.energy.getEnergyStored());
        assertEquals(1234, again.core.heat);
        assertTrue(again.core.forceCooldown);
        assertEquals(2, again.contents().size(), "the circuit board comes out with the rest");
    }
}
