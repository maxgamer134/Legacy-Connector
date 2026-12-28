package org.kylebeep.legacyconnector.compat.tinkers;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LibraryStatics1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct} (1.7.10) and the native successors ({@code modernfoundry}, {@code tconstruct}): next to
 * a native Tinkers' Construct the 1.7.10 one is a class library that never runs ({@code TinkersReplaced1710}), so its content holders
 * ({@code TinkerSmeltery.moltenIronFluid}, {@code TinkerTools.toolRod}, ...) stay null and add-ons that read them fail. This table names the
 * native object each holder becomes ({@link LibraryStatics1710} fills them before the add-ons' preInit), and registers the smeltery's
 * named fluid types ({@code FluidType.getFluidType("Iron")}) for the filled fluids.
 *
 * <p>Only holders with one clear native counterpart are listed: the molten fluids, the smeltery's controller and fuel tank, the crafting
 * stations and the plain tool parts. A 1.7.10 part or pattern item with material subtypes becomes the one native item of that part without
 * a material; multi-block items whose subtypes are different blocks ({@code searedBlock}: table, faucet, basin) and the tool items
 * ({@code ToolCore} fields) stay null.
 */
public final class TinkersStatics1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FoundryTinkers");

    private TinkersStatics1710() {}

    /** 1.7.10 fluid holders whose fluid name is not {@code <metal>.molten} from {@code molten<Metal>Fluid}, to the 1.7.10 fluid name. */
    private static final Map<String, String> FLUID_NAMES = Map.ofEntries(
            Map.entry("pigIronFluid", "pigiron.molten"),
            Map.entry("glueFluid", "glue"),
            Map.entry("bloodFluid", "blood"),
            Map.entry("blueSlimeFluid", "slime.blue"),
            Map.entry("moltenAlubrassFluid", "aluminumbrass.molten"),
            Map.entry("moltenStoneFluid", "stone.seared"),
            Map.entry("moltenEmeraldFluid", "emerald.liquid"),
            Map.entry("moltenShinyFluid", "platinum.molten"),
            Map.entry("moltenEnderFluid", "ender"));

    private static final String[][] BLOCKS = {
            {"tconstruct.smeltery.TinkerSmeltery", "smeltery", "smeltery_controller"},
            {"tconstruct.smeltery.TinkerSmeltery", "lavaTank", "seared_fuel_tank"},
            {"tconstruct.smeltery.TinkerSmeltery", "lavaTankNether", "seared_fuel_tank"},
            {"tconstruct.smeltery.TinkerSmeltery", "clearGlass", "clear_glass"},
            {"tconstruct.smeltery.TinkerSmeltery", "glassPane", "clear_glass_pane"},
            {"tconstruct.tools.TinkerTools", "toolForge", "tinkers_anvil"},
            {"tconstruct.tools.TinkerTools", "craftingStationWood", "crafting_station"},
    };

    private static final String[][] ITEMS = {
            {"tconstruct.tools.TinkerTools", "blankPattern", "pattern"},
            {"tconstruct.tools.TinkerTools", "toolRod", "tool_handle"},
            {"tconstruct.tools.TinkerTools", "toughRod", "tough_handle"},
            {"tconstruct.tools.TinkerTools", "binding", "tool_binding"},
            {"tconstruct.tools.TinkerTools", "pickaxeHead", "pick_head"},
            {"tconstruct.tools.TinkerTools", "hatchetHead", "small_axe_head"},
            {"tconstruct.tools.TinkerTools", "swordBlade", "small_blade"},
            {"tconstruct.tools.TinkerTools", "broadAxeHead", "broad_axe_head"},
            {"tconstruct.tools.TinkerTools", "largePlate", "large_plate"},
            {"tconstruct.tools.TinkerTools", "woodPattern", "pattern"},
            {"tconstruct.tools.TinkerTools", "metalPattern", "pattern"},
            {"tconstruct.weaponry.TinkerWeaponry", "woodPattern", "pattern"},
            {"tconstruct.weaponry.TinkerWeaponry", "metalPattern", "pattern"},
    };

    /** The pattern and cast names {@code TinkerTools.preInit} files into {@code TConstructRegistry}'s item directories; add-ons look them up by name. */
    private static final String[] PART_NAMES = {"toolRod", "pickaxeHead", "shovelHead", "hatchetHead", "swordBlade", "wideGuard", "handGuard",
            "crossbar", "binding", "frypanHead", "signHead", "knifeBlade", "chiselHead", "toughRod", "toughBinding", "largePlate", "broadAxeHead",
            "scytheHead", "excavatorHead", "largeBlade", "hammerHead", "fullGuard"};

    /**
     * The smeltery's {@code FluidType} entries (name, fluid holder, base temperature, tool part material, render block), as
     * {@code TinkerSmeltery.preInit} registers them. Add-ons look them up by name ({@code FluidType.getFluidType("Iron").fluid}); an entry
     * is registered only when its fluid holder holds a native fluid.
     */
    private static final Object[][] FLUID_TYPES = {
            {"Iron", "moltenIronFluid", 600, true, "minecraft:iron_block"},
            {"Gold", "moltenGoldFluid", 400, false, "minecraft:gold_block"},
            {"Tin", "moltenTinFluid", 400, false, null},
            {"Copper", "moltenCopperFluid", 550, true, "minecraft:copper_block"},
            {"Aluminum", "moltenAluminumFluid", 350, false, null},
            {"NaturalAluminum", "moltenAluminumFluid", 350, false, null},
            {"Cobalt", "moltenCobaltFluid", 650, true, null},
            {"Ardite", "moltenArditeFluid", 650, true, null},
            {"AluminumBrass", "moltenAlubrassFluid", 350, false, null},
            {"Alumite", "moltenAlumiteFluid", 800, true, null},
            {"Manyullyn", "moltenManyullynFluid", 750, true, null},
            {"Bronze", "moltenBronzeFluid", 500, true, null},
            {"Steel", "moltenSteelFluid", 700, true, null},
            {"Obsidian", "moltenObsidianFluid", 750, true, "minecraft:obsidian"},
            {"Ender", "moltenEnderFluid", 500, false, null},
            {"Glass", "moltenGlassFluid", 625, false, "minecraft:sand"},
            {"Stone", "moltenStoneFluid", 800, true, "minecraft:stone"},
            {"Emerald", "moltenEmeraldFluid", 575, false, "minecraft:emerald_block"},
            {"Quartz", "moltenQuartzFluid", 575, false, "minecraft:quartz_block"},
            {"PigIron", "pigIronFluid", 610, true, null},
            {"Glue", "glueFluid", 125, false, null},
    };

    /** Fills the holders of the 1.7.10 library when a native Tinkers' Construct replaces it. */
    public static void fill() {
        String ns = NativeTinkers.id();
        if (ns == null) return;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class.forName("tconstruct.library.TConstructRegistry", false, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            return; // no 1.7.10 Tinkers' Construct library in the pack
        }
        FoundryData1710.NS = ns;
        Map<String, Map<String, Identifier>> table = new LinkedHashMap<>();
        fluids(loader, table);
        for (String[][] rows : new String[][][] {BLOCKS, ITEMS}) {
            for (String[] row : rows) table.computeIfAbsent(row[0], k -> new LinkedHashMap<>()).put(row[1], Identifier.fromNamespaceAndPath(ns, row[2]));
        }
        LibraryStatics1710.Result r = LibraryStatics1710.fill(loader, table);
        int dir = directories(loader, ns);
        int own = ownFluids(loader);
        int types = fluidTypes(loader);
        modFlux(loader);
        LOG.info("Tinkers' Construct 1.7.10 content holders for add-ons: {} hold {} content, {} were already set, {} have no counterpart there, "
                + "{} hold the library's own molten fluid; {} smeltery fluid types registered; {} registry entries (casting tables, part patterns and casts)",
                r.filled(), NativeTinkers.displayName(ns), r.kept(), r.missing(), own, types, dir);
    }

    /**
     * {@code TinkerTools.modFlux}: add-ons (ExtraTiC) add their battery items to {@code modFlux.batteries} in postInit; the library built it in
     * preInit. A plain instance (the native mod does the Flux modifier itself) only keeps those lists from being null.
     */
    private static void modFlux(ClassLoader loader) {
        try {
            var f = Class.forName("tconstruct.tools.TinkerTools", false, loader).getField("modFlux");
            if (f.get(null) != null) return;
            org.kylebeep.legacyconnector.core.StaticFields.set(f,
                    Class.forName("tconstruct.modifiers.tools.ModFlux", true, loader).getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("Could not set TinkerTools.modFlux: {}", e.toString());
        }
    }

    /**
     * Fluid holders the native mod has no fluid for ({@code moltenTinFluid}, {@code moltenArditeFluid}, ...) get the fluid of their 1.7.10
     * name as the original registered it in its preInit: an already registered one (another legacy mod's, or a modern mod's fluid of that
     * name), else a new legacy fluid, which becomes a modern fluid like every legacy mod's own. Returns how many were set.
     */
    private static int ownFluids(ClassLoader loader) {
        int count = 0;
        for (String owner : new String[] {"tconstruct.smeltery.TinkerSmeltery", "tconstruct.world.TinkerWorld"}) {
            Class<?> cls;
            try {
                cls = Class.forName(owner, true, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            for (var f : cls.getFields()) {
                String legacyName = legacyFluidName(f.getName());
                if (legacyName == null || !java.lang.reflect.Modifier.isStatic(f.getModifiers())
                        || !f.getType().isAssignableFrom(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid.class)) continue;
                try {
                    if (f.get(null) != null) continue;
                    var fluid = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(legacyName);
                    if (fluid == null) {
                        // the original's molten metal: hot, bright, thick
                        fluid = new legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid(legacyName).setLuminosity(12).setDensity(3000)
                                .setViscosity(6000).setTemperature(1300);
                        legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.registerFluid(fluid);
                    }
                    org.kylebeep.legacyconnector.core.StaticFields.set(f, fluid);
                    count++;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LOG.debug("Could not set {}.{}: {}", owner, f.getName(), e.toString());
                }
            }
        }
        return count;
    }

    /** The 1.7.10 fluid name of a fluid holder ({@code moltenTinFluid}: {@code tin.molten}), or null when the field is no fluid holder. */
    static String legacyFluidName(String field) {
        String legacyName = FLUID_NAMES.get(field);
        if (legacyName == null && field.startsWith("molten") && field.endsWith("Fluid") && field.length() > 11) {
            legacyName = field.substring(6, field.length() - 5).toLowerCase(java.util.Locale.ROOT) + ".molten";
        }
        return legacyName;
    }

    /**
     * What {@code TConstruct.preInit} and {@code TinkerTools.preInit} leave in static registries when the library never runs: the two casting
     * tables ({@code TConstruct.tableCasting}, {@code basinCasting}, read through {@code TConstructRegistry.getTableCasting()}; add-ons add their
     * casting recipes to them) and the pattern and cast entries of the item directories ({@code TConstructRegistry.getItemStack("toolRodPattern")}).
     * The casting tables are real objects nothing reads back (the native mod does the casting); the pattern and cast entries are the native
     * pattern item. Returns how many entries were set.
     */
    private static int directories(ClassLoader loader, String ns) {
        int count = 0;
        try {
            Class<?> main = Class.forName("tconstruct.TConstruct", false, loader);
            Class<?> casting = Class.forName("tconstruct.library.crafting.LiquidCasting", true, loader);
            for (String name : new String[] {"tableCasting", "basinCasting"}) {
                try {
                    var f = main.getField(name);
                    if (f.get(null) == null) {
                        org.kylebeep.legacyconnector.core.StaticFields.set(f, casting.getDeclaredConstructor().newInstance());
                        count++;
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.debug("Could not set TConstruct.{}: {}", name, e.toString());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("No casting tables for the Tinkers' Construct 1.7.10 library: {}", e.toString());
        }
        try {
            Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
            var patternItem = Identifier.fromNamespaceAndPath(ns, "pattern");
            var castItem = Identifier.fromNamespaceAndPath(ns, "cast");
            Object pattern = LibraryStatics1710.view(legacyconnector.v1_7_10.net.minecraft.item.Item.class, patternItem);
            Object cast = BuiltInRegistries.ITEM.containsKey(castItem)
                    ? LibraryStatics1710.view(legacyconnector.v1_7_10.net.minecraft.item.Item.class, castItem) : pattern;
            if (pattern == null) return count;
            var addItem = registry.getMethod("addItemToDirectory", String.class, legacyconnector.v1_7_10.net.minecraft.item.Item.class);
            var addStack = registry.getMethod("addItemStackToDirectory", String.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);
            var getStack = registry.getMethod("getItemStack", String.class);
            var getItem = registry.getMethod("getItem", String.class);
            record Entry(String name, Object item, boolean stack) {}
            java.util.List<Entry> entries = new java.util.ArrayList<>();
            entries.add(new Entry("woodPattern", pattern, false));
            entries.add(new Entry("metalPattern", cast, false));
            entries.add(new Entry("ingotCast", cast, true));
            for (String part : PART_NAMES) {
                entries.add(new Entry(part + "Pattern", pattern, true));
                entries.add(new Entry(part + "Cast", cast, true));
            }
            for (Entry e : entries) {
                var item = (legacyconnector.v1_7_10.net.minecraft.item.Item) e.item();
                if (e.stack()) {
                    if (getStack.invoke(null, e.name()) != null) continue;
                    addStack.invoke(null, e.name(), new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, 0));
                } else {
                    if (getItem.invoke(null, e.name()) != null) continue;
                    addItem.invoke(null, e.name(), item);
                }
                count++;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("No item directories for the Tinkers' Construct 1.7.10 library: {}", e.toString());
        }
        return count;
    }

    /** Registers the {@link #FLUID_TYPES} whose holder now holds a fluid; returns how many. */
    private static int fluidTypes(ClassLoader loader) {
        try {
            Class<?> smeltery = Class.forName("tconstruct.smeltery.TinkerSmeltery", true, loader);
            Class<?> type = Class.forName("tconstruct.library.crafting.FluidType", true, loader);
            java.lang.reflect.Method get = type.getMethod("getFluidType", String.class);
            java.lang.reflect.Method register = null;
            for (var m : type.getMethods()) {
                if (m.getName().equals("registerFluidType") && m.getParameterCount() == 6) register = m;
            }
            if (register == null) return 0;
            int count = 0;
            for (Object[] row : FLUID_TYPES) {
                Object fluid = null;
                for (String owner : new String[] {"tconstruct.smeltery.TinkerSmeltery", "tconstruct.world.TinkerWorld"}) {
                    try {
                        Class<?> holder = owner.endsWith("TinkerSmeltery") ? smeltery : Class.forName(owner, true, loader);
                        fluid = holder.getField((String) row[1]).get(null);
                        if (fluid != null) break;
                    } catch (NoSuchFieldException | ClassNotFoundException | LinkageError absent) {
                        // this build of the library has no such holder: its fluid type is skipped, the others still register
                    }
                }
                if (fluid == null || get.invoke(null, row[0]) != null) continue;
                String blockId = row[4] != null ? (String) row[4] : "minecraft:iron_block";
                var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(blockId));
                Object legacyBlock = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(block.defaultBlockState());
                register.invoke(null, row[0], legacyBlock, 0, row[2], fluid, row[3]);
                count++;
            }
            return count;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not register the Tinkers' Construct 1.7.10 smeltery fluid types: {}", e.toString());
            return 0;
        }
    }

    /** {@code molten<Metal>Fluid} and the named fluid holders, to the native fluid of the same 1.7.10 fluid name. */
    private static void fluids(ClassLoader loader, Map<String, Map<String, Identifier>> table) {
        for (String owner : new String[] {"tconstruct.smeltery.TinkerSmeltery", "tconstruct.world.TinkerWorld"}) {
            Class<?> cls;
            try {
                cls = Class.forName(owner, false, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            for (var f : cls.getFields()) {
                String name = f.getName();
                String legacyName = legacyFluidName(name);
                if (legacyName == null) continue;
                String id = FoundryData1710.nativeFluid(legacyName, s -> BuiltInRegistries.FLUID.containsKey(Identifier.parse(s)));
                if (id != null) table.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(name, Identifier.parse(id));
            }
        }
    }
}
