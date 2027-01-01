package legacyconnector.v1_7_10.net.minecraftforge.fluids;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;

/** Forge 1.7.10 fluid registry: names and numeric ids (water 1, lava 2, then registration order). */
public abstract class FluidRegistry {
    private static final Map<String, Fluid> FLUIDS = new LinkedHashMap<>();
    private static final Map<String, Integer> IDS = new LinkedHashMap<>();
    private static final Map<Integer, Fluid> BY_ID = new HashMap<>();
    private static final Map<Block, Fluid> BY_BLOCK = new HashMap<>();
    private static int maxID = 0;
    /** Forge's name to fluid table (kept with every registration; mods read it to look fluids up in both directions). */
    public static final com.google.common.collect.BiMap<String, Fluid> masterFluidReference = com.google.common.collect.HashBiMap.create();

    // Forge named the two after their blocks ("fluid.tile.water") and showed the blocks' names
    public static final Fluid WATER = new Fluid("water") {
        @Override
        public String getLocalizedName() {
            return legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("tile.water.name");
        }
    }.setUnlocalizedName("tile.water");
    public static final Fluid LAVA = new Fluid("lava") {
        @Override
        public String getLocalizedName() {
            return legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("tile.lava.name");
        }
    }.setUnlocalizedName("tile.lava").setLuminosity(15).setDensity(3000).setViscosity(6000).setTemperature(1300);
    /** The render id of fluid blocks (Forge assigned it at client start; the handler is {@link RenderBlockFluid}). */
    public static int renderIdFluid = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.getNextAvailableRenderId();

    static {
        legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.registerBlockHandler(RenderBlockFluid.instance);
        registerFluid(WATER);
        registerFluid(LAVA);
    }

    private FluidRegistry() {}

    /**
     * Forge gave water and lava their own icons again after every stitch, behind the mods' handlers: a mod that puts an icon on every fluid named like one of
     * its gases (steam on "water") changed them until then only. Without an icon of their own they show the game's.
     */
    public static void mcc$stitched() {
        WATER.setIcons(null, null);
        LAVA.setIcons(null, null);
    }

    public static synchronized boolean registerFluid(Fluid fluid) {
        if (fluid == null || IDS.containsKey(fluid.getName())) return false;
        int id = ++maxID;
        var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        if (active != null) fluid.mcc$owner = active.record().modernId;
        FLUIDS.put(fluid.getName(), fluid);
        if (!masterFluidReference.containsValue(fluid)) masterFluidReference.put(fluid.getName(), fluid);
        IDS.put(fluid.getName(), id);
        BY_ID.put(id, fluid);
        if (fluid.getBlock() != null) BY_BLOCK.put(fluid.getBlock(), fluid);
        if (fluid != WATER && fluid != LAVA) MinecraftForge.EVENT_BUS.post(new FluidRegisterEvent(fluid.getName(), id));
        return true;
    }

    /** Fluid.setBlock after registration still links the block. */
    public static synchronized void mcc$blockSet(Fluid fluid, Block block) {
        if (block != null && IDS.containsKey(fluid.getName())) BY_BLOCK.put(block, fluid);
    }

    public static boolean isFluidDefault(Fluid fluid) {
        return true;
    }

    public static synchronized boolean isFluidRegistered(Fluid fluid) {
        return fluid != null && IDS.containsKey(fluid.getName());
    }

    public static synchronized boolean isFluidRegistered(String fluidName) {
        return fluidName != null && IDS.containsKey(fluidName);
    }

    public static Fluid getFluid(String fluidName) {
        if (fluidName == null) return null;
        Fluid f = registered(fluidName);
        // a fluid only a modern mod has: its legacy mirror is made on demand (outside the lock: the bridge takes its own)
        return f != null ? f : org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.mirrorNamed(fluidName);
    }

    private static synchronized Fluid registered(String fluidName) {
        return FLUIDS.get(fluidName);
    }

    public static synchronized Fluid getFluid(int fluidID) {
        return BY_ID.get(fluidID);
    }

    public static synchronized int getFluidID(Fluid fluid) {
        return fluid == null ? -1 : getFluidID(fluid.getName());
    }

    public static synchronized int getFluidID(String fluidName) {
        Integer id = IDS.get(fluidName);
        return id == null ? -1 : id;
    }

    public static synchronized String getFluidName(int fluidID) {
        Fluid f = BY_ID.get(fluidID);
        return f == null ? null : f.getName();
    }

    /** Null for a fluid that is not the registered one of its name (never registered, or another mod was first). */
    public static String getFluidName(Fluid fluid) {
        return fluid != null && registered(fluid.getName()) == fluid ? fluid.getName() : null;
    }

    public static String getFluidName(FluidStack stack) {
        return stack == null || stack.getFluid() == null ? null : stack.getFluid().getName();
    }

    public static FluidStack getFluidStack(String fluidName, int amount) {
        Fluid f = getFluid(fluidName);
        return f == null ? null : new FluidStack(f, amount);
    }

    public static synchronized Map<String, Fluid> getRegisteredFluids() {
        return new LinkedHashMap<>(FLUIDS);
    }

    public static synchronized Map<String, Integer> getRegisteredFluidIDs() {
        return new LinkedHashMap<>(IDS);
    }

    public static synchronized Map<Fluid, Integer> getRegisteredFluidIDsByFluid() {
        Map<Fluid, Integer> out = new LinkedHashMap<>();
        FLUIDS.forEach((n, f) -> out.put(f, IDS.get(n)));
        return out;
    }

    public static synchronized Fluid lookupFluidForBlock(Block block) {
        if (block == null) return null;
        if (block == Blocks.water) return WATER;
        if (block == Blocks.lava) return LAVA; // not the flowing ones, which 1.12's Forge was the first to take for these
        return BY_BLOCK.get(block);
    }

    public static int getMaxID() {
        return maxID;
    }

    public static String getDefaultFluidName(Fluid key) {
        return key == null ? null : key.getName();
    }

    public static class FluidRegisterEvent extends Event {
        public final String fluidName;
        public final int fluidID;

        public FluidRegisterEvent(String fluidName, int fluidID) {
            this.fluidName = fluidName;
            this.fluidID = fluidID;
        }
    }
}
