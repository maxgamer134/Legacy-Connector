package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.forestry.api.core.Tabs;
import legacyconnector.v1_7_10.forestry.api.fuels.FuelManager;
import legacyconnector.v1_7_10.forestry.api.fuels.GeneratorFuel;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Compat label, keyed by mod id {@code forestry}: the three machines of Forestry 4 that Forestry CE dropped (rain tank, electrical engine, bio generator). They
 * are blocks of this mod, work, look and save as Forestry 4's did, and are what its names {@code Forestry:factory2} 1 and {@code Forestry:engine} 0 and 3
 * place. As in Forestry 4, the two EU machines are only there with IndustrialCraft 2 (the 1.7.10 one).
 */
public final class ForestryMachines {
    private static final String OWNER = "legacyconnector";
    public static final String RAIN_TANK = "forestry_raintank", ELECTRICAL_ENGINE = "forestry_engine_electrical", BIO_GENERATOR = "forestry_generator";

    private static boolean generator;

    private ForestryMachines() {}

    /** Whether the bio generator exists. */
    public static boolean hasGenerator() {
        return generator;
    }

    /** Before the old mods' preInit, which may look for them. */
    public static void register() {
        MachineWindows.register();
        if (FMLEnvironment.dist.isClient()) MachineLooks.windows();
        MachineBlock rain = new MachineBlock("legacyconnector.forestry_raintank", RainTankTile.TITLE, RainTankTile::new, "legacyconnector:forestry_raintank");
        add(rain, RAIN_TANK, RainTankTile.class, "forestry.Raintank");
        machine(rain, "ingotIron");
        if (!Ic2Energy.present()) return;
        fuel("bioethanol", 32, 4); // Forestry 4's own fuels
        fuel("biomass", 8, 1);
        MachineBlock engine = new MachineBlock("legacyconnector.forestry_engine_electrical", ElectricalEngineTile.TITLE, ElectricalEngineTile::new, null);
        MachineBlock generator = new MachineBlock("legacyconnector.forestry_generator", GeneratorTile.TITLE, GeneratorTile::new, null);
        add(engine, ELECTRICAL_ENGINE, ElectricalEngineTile.class, "forestry.EngineTin");
        add(generator, BIO_GENERATOR, GeneratorTile.class, "forestry.Generator");
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(engine), "###", " X ", "YVY", '#', "ingotTin", 'X', "blockGlass", 'Y', "gearTin", 'V', Blocks.piston));
        machine(generator, "ingotGold");
        ForestryMachines.generator = true;
        if (FMLEnvironment.dist.isClient()) MachineLooks.register(ItemBridge.fromBlock(engine), ItemBridge.fromBlock(generator));
    }

    /** The circuits of the electrical engine. */
    public static void circuits(forestry.api.plugin.ICircuitRegistration circuits) {
        if (generator) EngineCircuit.register(circuits);
    }

    private static void add(MachineBlock block, String name, Class<? extends TileEntity> tile, String id) {
        block.setCreativeTab(Tabs.tabApiculture);
        BlockBridge.register(block, MachineBlock.ItemMachine.class, name, OWNER, new Object[0]);
        GameRegistry.registerTileEntity(tile, id);
    }

    /** The recipe Forestry 4's machines share. */
    private static void machine(MachineBlock block, String metal) {
        Item casing = GameRegistry.findItem("Forestry", "sturdyMachine");
        if (casing != null) GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(block), "X#X", "XYX", "X#X", '#', "blockGlass", 'X', metal, 'Y', casing));
    }

    private static void fuel(String name, int eu, int rate) {
        Fluid fluid = FluidRegistry.getFluid(name);
        if (fluid != null) FuelManager.generatorFuel.putIfAbsent(fluid, new GeneratorFuel(new FluidStack(fluid, 1), eu, rate));
    }
}
