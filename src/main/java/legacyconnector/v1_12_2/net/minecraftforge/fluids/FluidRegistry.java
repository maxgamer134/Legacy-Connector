package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** Fluids by name. Water and lava are the vanilla ones. */
public abstract class FluidRegistry {
    private static final Map<String, Fluid> FLUIDS = new LinkedHashMap<>();
    private static final Map<Fluid, Integer> IDS = new HashMap<>();
    /** The mod that registered each fluid (the active mod during loading; minecraft for water and lava). */
    private static final Map<String, String> OWNERS = new HashMap<>();
    private static boolean universalBucket;
    private static final java.util.Set<Fluid> BUCKET_FLUIDS = new java.util.LinkedHashSet<>();
    /** Their names, which is what Forge kept here (Fluid Cows walks it by reflection for the fluids that have a bucket). */
    @SuppressWarnings("unused")
    static java.util.Set<String> bucketFluids = new java.util.LinkedHashSet<>();
    // Keep the snapshot stable for callers while avoiding a full copy for every membership check.
    private static java.util.Set<Fluid> bucketSnapshot = java.util.Set.of();

    // Forge named the two after their blocks ("fluid.tile.water") and showed the blocks' names
    public static final Fluid WATER = new Fluid("water", new ResourceLocation("blocks/water_still"), new ResourceLocation("blocks/water_flow"),
            new ResourceLocation("blocks/water_overlay")) {
        @Override
        public String getLocalizedName(FluidStack stack) {
            return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("tile.water.name");
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.block.Block vanillaBlock() {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER;
        }
    }.setUnlocalizedName("tile.water");
    public static final Fluid LAVA = new Fluid("lava", new ResourceLocation("blocks/lava_still"), new ResourceLocation("blocks/lava_flow")) {
        @Override
        public String getLocalizedName(FluidStack stack) {
            return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("tile.lava.name");
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.block.Block vanillaBlock() {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAVA;
        }
    }
            .setUnlocalizedName("tile.lava").setLuminosity(15).setDensity(3000).setViscosity(6000).setTemperature(1300);

    static {
        registerFluid(WATER);
        registerFluid(LAVA);
    }

    public static synchronized boolean registerFluid(Fluid fluid) {
        if (FLUIDS.containsKey(fluid.getName())) return false;
        FLUIDS.put(fluid.getName(), fluid);
        var active = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().activeModContainer();
        OWNERS.put(fluid.getName(), active == null || active.getModId() == null ? "minecraft" : active.getModId().toLowerCase(java.util.Locale.ROOT));
        IDS.put(fluid, IDS.size());
        if (fluid != WATER && fluid != LAVA) {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new FluidRegisterEvent(fluid.getName()));
        }
        return true;
    }

    public static synchronized boolean isFluidRegistered(Fluid fluid) {
        return fluid != null && FLUIDS.containsKey(fluid.getName());
    }

    public static synchronized boolean isFluidRegistered(String fluidName) {
        return FLUIDS.containsKey(fluidName);
    }

    public static synchronized Fluid getFluid(String fluidName) {
        return fluidName == null ? null : FLUIDS.get(fluidName);
    }

    /** Null for a fluid that is not the registered one of its name (never registered, or another mod was first). */
    public static synchronized String getFluidName(Fluid fluid) {
        return fluid != null && FLUIDS.get(fluid.getName()) == fluid ? fluid.getName() : null;
    }

    public static synchronized String getFluidName(FluidStack stack) {
        return stack == null ? null : stack.getFluid().getName();
    }

    public static FluidStack getFluidStack(String fluidName, int amount) {
        Fluid fluid = getFluid(fluidName);
        return fluid == null ? null : new FluidStack(fluid, amount);
    }

    public static synchronized Map<String, Fluid> getRegisteredFluids() {
        // read-only and live, as Forge's ({@code Maps.unmodifiableBiMap(fluids)})
        return java.util.Collections.unmodifiableMap(FLUIDS);
    }

    /** Fluid to numeric id (assigned in registration order). */
    public static synchronized Map<Fluid, Integer> getRegisteredFluidIDs() {
        return java.util.Collections.unmodifiableMap(IDS);
    }

    /** The fluid whose block this is (vanilla water and lava, flowing or still, included); null for other blocks. */
    public static synchronized Fluid lookupFluidForBlock(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (block == null) return null;
        var name = block.getRegistryName();
        if (name != null && "minecraft".equals(name.getNamespace())) {
            String path = name.getPath();
            if (path.equals("water") || path.equals("flowing_water")) return WATER;
            if (path.equals("lava") || path.equals("flowing_lava")) return LAVA;
        }
        for (Fluid f : FLUIDS.values()) if (f.getBlock() == block) return f;
        return null;
    }

    /** The registered name of the fluid in Forge's default-fluid table: "modid:name" (the mod that registered it). */
    /** Phantom: every fluid by its "modid:name" (Forge's master table). */
    @Deprecated private static com.google.common.collect.BiMap<String, Fluid> masterFluidReference;
    /** Phantom: the default fluid of each plain name, by "modid:name". */
    @Deprecated private static com.google.common.collect.BiMap<String, String> defaultFluidName;

    private static synchronized com.google.common.collect.BiMap<String, Fluid> mcc$masterTable() {
        com.google.common.collect.BiMap<String, Fluid> out = com.google.common.collect.HashBiMap.create();
        for (Fluid f : FLUIDS.values()) if (!out.containsValue(f)) out.forcePut(getDefaultFluidName(f), f);
        return out;
    }

    private static synchronized com.google.common.collect.BiMap<String, String> mcc$defaultTable() {
        com.google.common.collect.BiMap<String, String> out = com.google.common.collect.HashBiMap.create();
        for (Fluid f : FLUIDS.values()) out.forcePut(f.getName(), getDefaultFluidName(f));
        return out;
    }

    /** "modid:name" to its parts; a plain name belongs to minecraft. */
    private static String[] mcc$split(String uniqueName) {
        int at = uniqueName == null ? -1 : uniqueName.indexOf(':');
        return at < 0 ? new String[] {"minecraft", uniqueName} : new String[] {uniqueName.substring(0, at), uniqueName.substring(at + 1)};
    }

    /** Phantom, 1.8: the numeric id of each fluid; a live view. */
    @Deprecated private static com.google.common.collect.BiMap<Fluid, Integer> fluidIDs;
    /** Phantom, 1.8: the name of each numeric id. Forge only wrote it; a live view of the names, writes are not kept. */
    @Deprecated private static com.google.common.collect.BiMap<Integer, String> fluidNames;

    private static synchronized com.google.common.collect.BiMap<Fluid, Integer> mcc$idTable() {
        com.google.common.collect.BiMap<Fluid, Integer> out = com.google.common.collect.HashBiMap.create();
        IDS.forEach(out::forcePut);
        return out;
    }

    private static synchronized com.google.common.collect.BiMap<Integer, String> mcc$nameTable() {
        com.google.common.collect.BiMap<Integer, String> out = com.google.common.collect.HashBiMap.create();
        IDS.forEach((fluid, id) -> out.forcePut(id, fluid.getName()));
        return out;
    }

    public static com.google.common.collect.BiMap<Fluid, Integer> mcc$get$fluidIDs() {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(FluidRegistry::mcc$idTable, (fluid, id) -> {
            synchronized (FluidRegistry.class) {
                IDS.put(fluid, id);
            }
        }, fluid -> {
            synchronized (FluidRegistry.class) {
                IDS.remove(fluid);
            }
        });
    }

    public static com.google.common.collect.BiMap<Integer, String> mcc$get$fluidNames() {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(FluidRegistry::mcc$nameTable, (id, name) -> {}, id -> {});
    }

    // Live views: putting "modid:name" -> fluid registers the fluid and makes that mod its default; putting name -> "modid:name" makes that
    // mod's fluid the default; removing takes the fluid out of the tables (Forge's own tables, which mods edit by reflection)
    public static com.google.common.collect.BiMap<String, Fluid> mcc$get$masterFluidReference() {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(FluidRegistry::mcc$masterTable, (unique, fluid) -> {
            if (unique == null || fluid == null) return;
            String[] parts = mcc$split(unique);
            synchronized (FluidRegistry.class) {
                FLUIDS.putIfAbsent(fluid.getName(), fluid);
                OWNERS.put(fluid.getName(), parts[0]);
            }
        }, unique -> {
            String[] parts = mcc$split(unique);
            synchronized (FluidRegistry.class) {
                if (parts[0].equals(OWNERS.getOrDefault(parts[1], "minecraft"))) {
                    FLUIDS.remove(parts[1]);
                    OWNERS.remove(parts[1]);
                }
            }
        });
    }

    public static com.google.common.collect.BiMap<String, String> mcc$get$defaultFluidName() {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(FluidRegistry::mcc$defaultTable, (name, unique) -> {
            if (name == null || unique == null) return;
            synchronized (FluidRegistry.class) {
                if (FLUIDS.containsKey(name)) OWNERS.put(name, mcc$split(unique)[0]);
            }
        }, name -> {
            synchronized (FluidRegistry.class) {
                OWNERS.remove(name);
            }
        });
    }

    public static synchronized String getDefaultFluidName(Fluid fluid) {
        if (fluid == null) return null;
        String owner = OWNERS.get(fluid.getName());
        return (owner == null ? "minecraft" : owner) + ":" + fluid.getName();
    }

    /** The mod that registered the fluid of a stack (minecraft for water, lava and one registered outside of any mod), or null without a fluid. */
    public static synchronized String getModId(FluidStack stack) {
        if (stack == null || stack.getFluid() == null) return null;
        String name = getDefaultFluidName(stack.getFluid());
        return name.substring(0, name.indexOf(':'));
    }

    /** The highest numeric fluid id handed out so far (mods size per-fluid arrays with it). */
    public static synchronized int getMaxID() {
        int max = 0;
        for (Integer id : IDS.values()) if (id != null && id > max) max = id;
        return max;
    }

    /** 1.8: the fluid of a numeric id, or null. */
    public static synchronized Fluid getFluid(int id) {
        for (var entry : IDS.entrySet()) if (entry.getValue() != null && entry.getValue() == id) return entry.getKey();
        return null;
    }

    public static synchronized int getFluidID(Fluid fluid) {
        Integer id = IDS.get(fluid);
        return id == null ? -1 : id;
    }

    public static void enableUniversalBucket() {
        universalBucket = true;
    }

    public static boolean isUniversalBucketEnabled() {
        return universalBucket;
    }

    /** Gives the fluid a universal bucket variant (registering the fluid if needed). */
    public static synchronized boolean addBucketForFluid(Fluid fluid) {
        if (fluid == null) return false;
        if (!isFluidRegistered(fluid.getName())) registerFluid(fluid);
        boolean added = BUCKET_FLUIDS.add(fluid);
        if (added) {
            bucketSnapshot = null;
            bucketFluids.add(fluid.getName());
        }
        return added;
    }

    public static synchronized boolean hasBucket(Fluid fluid) {
        return fluid != null && BUCKET_FLUIDS.contains(fluid);
    }

    /** The fluids that have a universal bucket. */
    public static synchronized java.util.Set<Fluid> getBucketFluids() {
        if (bucketSnapshot == null) {
            bucketSnapshot = java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(BUCKET_FLUIDS));
        }
        return bucketSnapshot;
    }

    public static synchronized void registerFluidName(String name) {
    }

    /** Whether the fluid is the one registered under its name (another mod's fluid of the same name may have won). */
    public static boolean isFluidDefault(Fluid fluid) {
        return fluid != null && getFluid(fluid.getName()) == fluid;
    }

    public static class FluidRegisterEvent extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event {
        private final String fluidName;

        public FluidRegisterEvent(String fluidName) {
            this.fluidName = fluidName;
        }

        public String getFluidName() {
            return fluidName;
        }
    }
}
