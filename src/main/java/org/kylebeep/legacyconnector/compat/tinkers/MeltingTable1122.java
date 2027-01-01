package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import net.neoforged.fml.ModList;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: Tinkers' Construct 1.12.2 as an API library, beside a native Tinkers or Tinkers 1.7.10. Its add-ons ask the melting table
 * ({@code TinkerRegistry.getMelting}) which fluid an item melts into and how much of it; Ender IO finds the fluids of its casting recipes that way. The original
 * filled the table in its own postInit: {@code TinkerSmeltery.registerMeltingCasting}, then every {@code MaterialIntegration} whose ingots exist, then
 * {@code registerRecipeOredictMelting}. That is done here at the same place, before the first mod that comes after Tinkers, in the same order and with the
 * original's amounts. The entries only answer add-ons: the installed Tinkers melts these items by its own recipes ({@link OredictCasting1122#own}).
 *
 * <p>Left out: the tool parts of every material, congealed purple slime (1000 mB) and the purple slime block (2250 mB).
 */
public final class MeltingTable1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MeltingTable1122");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final Pattern AFTER_TINKERS = Pattern.compile("(^|;)\\s*(required-)?after(-client|-server)?:\\s*tconstruct\\s*(@|;|$)", Pattern.CASE_INSENSITIVE);

    /** The metals {@code TinkerIntegration.preInit} integrates, in its order: the {@code TinkerFluids} field, the ore suffix, and the ores needed (none: the ingot). */
    private static final String[][] METALS = {{"iron", "Iron"}, {"pigIron", "Pigiron"}, {"knightslime", "Knightslime"}, {"alubrass", "Alubrass", "ingotCopper", "ingotAluminum"},
            {"cobalt", "Cobalt"}, {"ardite", "Ardite"}, {"manyullyn", "Manyullyn"}, {"copper", "Copper"}, {"bronze", "Bronze"}, {"lead", "Lead"}, {"silver", "Silver"},
            {"electrum", "Electrum"}, {"steel", "Steel"}, {"gold", "Gold"}, {"brass", "Brass"}, {"tin", "Tin"}, {"nickel", "Nickel"}, {"zinc", "Zinc"}, {"aluminum", "Aluminum"}};

    private static boolean done;

    private MeltingTable1122() {}

    /** The original's classes this needs. */
    record Api(Class<?> registry, Class<?> smeltery, Class<?> fluids, Class<?> commons, Class<?> integration, Class<?> recipe) {
        static Api find(ClassLoader loader) throws ClassNotFoundException {
            return new Api(Class.forName(API + "library.TinkerRegistry", true, loader), Class.forName(API + "smeltery.TinkerSmeltery", true, loader),
                    Class.forName(API + "shared.TinkerFluids", true, loader), Class.forName(API + "shared.TinkerCommons", true, loader),
                    Class.forName(API + "library.MaterialIntegration", true, loader), Class.forName(API + "library.smeltery.MeltingRecipe", true, loader));
        }
    }

    /** Before a mod's postInit: Tinkers' own came before that of the first mod that is loaded after it. */
    public static void beforePostInit(String modId) {
        if (done) return;
        var mod = LegacyMods.byLegacyId(modId, "1.12.2");
        if (mod != null && isAfterTinkers(mod.dependencies())) run();
    }

    /** After every postInit: no mod says that it comes after Tinkers. */
    public static void afterPostInits() {
        if (!done) run();
    }

    static boolean isAfterTinkers(String dependencies) {
        return dependencies != null && AFTER_TINKERS.matcher(dependencies).find();
    }

    private static void run() {
        done = true;
        if (ModList.get() == null) return;
        boolean onNative = NativeTinkers.target() != null;
        if (onNative ? !LegacyConfig.bridgeEnabled("tconstruct1122") : !Tinkers1122On1710.active()) return;
        try {
            Api api = Api.find(Thread.currentThread().getContextClassLoader());
            long start = System.nanoTime();
            fill(api);
            LOG.info("The melting table of the Tinkers' Construct 1.12.2 API holds {} entries for its add-ons ({} ms)",
                    ((Collection<?>) api.registry().getMethod("getAllMeltingRecipies").invoke(null)).size(), (System.nanoTime() - start) / 1000000);
        } catch (ClassNotFoundException absent) {
            // no 1.12.2 API in the pack
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("The melting table of the Tinkers' Construct 1.12.2 API could not be filled: its add-ons may miss recipes", e);
        }
    }

    static void fill(Api api) throws ReflectiveOperationException {
        own("game items", () -> {
            gameItems(api);
            return null;
        });
        Constructor<?> integration = api.integration().getConstructor(api.integration().getField("material").getType(), Fluid.class, String.class, String[].class);
        for (String[] metal : METALS) {
            Fluid fluid = fluid(api, metal[0]);
            if (fluid == null) continue;
            String[] needed = metal.length > 2 ? java.util.Arrays.copyOfRange(metal, 2, metal.length) : new String[] {"ingot" + metal[1]};
            own(metal[1], () -> api.integration().getMethod("integrate").invoke(integration.newInstance(null, fluid, metal[1], needed)));
        }
        for (Object queued : new ArrayList<>((Collection<?>) api.registry().getMethod("getMaterialIntegrations").invoke(null))) {
            try { // an add-on's: recorded for the installed Tinkers as before. preInit came first (it takes the registered fluid of that name) and runs once
                Tinkers1122On1710.asOriginal(() -> api.integration().getMethod("preInit").invoke(queued));
                Tinkers1122On1710.asOriginal(() -> api.integration().getMethod("integrate").invoke(queued));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("A material integration of a Tinkers' Construct 1.12.2 add-on failed: its metal does not melt", e);
            }
        }
        // it may be the first use of the original's main class, whose module manager asks which mod is starting
        own("crafted items", () -> Tinkers1122On1710.asOriginal(() -> api.smeltery().getMethod("registerRecipeOredictMelting").invoke(null)));
    }

    /** The melting recipes of {@code TinkerSmeltery.registerMeltingCasting}, in its order. */
    private static void gameItems(Api api) throws ReflectiveOperationException {
        Fluid water = FluidRegistry.WATER;
        add(api, match(api, Blocks.ICE, 1000), water, 305);
        add(api, match(api, Blocks.PACKED_ICE, 2000), water, 310);
        add(api, match(api, Blocks.SNOW, 1000), water, 305);
        add(api, match(api, Items.SNOWBALL, 1000 / 8), water, 301);
        plain(api, Items.ROTTEN_FLESH, "blood", 40);
        plain(api, constant(api.commons(), "matSlimeBallPurple"), "purpleSlime", 250);
        int ore = (int) api.integration().getField("material").getType().getMethod("VALUE_Ore").invoke(null);
        timed(api, match(api, "stone", 72), "searedStone", ore);
        timed(api, match(api, "cobblestone", 72), "searedStone", ore);
        timed(api, match(api, "obsidian", ore), "obsidian", ore);
        plain(api, Items.IRON_HORSE_ARMOR, "iron", 576);
        plain(api, Items.GOLDEN_HORSE_ARMOR, "gold", 576);
        plain(api, Blocks.RAIL, "iron", 54);
        plain(api, Blocks.ACTIVATOR_RAIL, "iron", 144);
        plain(api, Blocks.DETECTOR_RAIL, "iron", 144);
        plain(api, Blocks.GOLDEN_RAIL, "gold", 144);
        plain(api, constant(api.smeltery(), "searedBlock"), "searedStone", 288);
        plain(api, constant(api.commons(), "searedBrick"), "searedStone", 72);
        if (constant(api.commons(), "grout") instanceof ItemStack grout && !grout.isEmpty()) timed(api, match(api, grout, 72), "searedStone", 24);
        timed(api, match(api, new ItemStack(Blocks.DIRT, 1, 32767), 144), "dirt", 576);
        plain(api, constant(api.commons(), "mudBrick"), "dirt", 144);
        plain(api, constant(api.commons(), "mudBrickBlock"), "dirt", 576);
        ores(api, "clay", "clay", 144, "blockClay", 576);
        // 666 mB an emerald; the ore by the original's ore ratio, which VALUE_Ore is 144 times of
        add(api, match(api, "oreEmerald", (int) (666 * (ore / 144d))), fluid(api, "emerald"), -1);
        ores(api, "emerald", "gemEmerald", 666, "blockEmerald", 5994);
        add(api, match(api, "sand", 1000), fluid(api, "glass"), -1);
        ores(api, "glass", "blockGlass", 1000, "paneGlass", 375);
    }

    /** {@code new MeltingRecipe(match, fluid[, temperature])}; a fluid the installed Tinkers does not have is left out. */
    private static void add(Api api, Object match, Fluid fluid, int temperature) throws ReflectiveOperationException {
        if (fluid == null) return;
        Class<?> type = api.recipe().getField("input").getType();
        register(api, temperature < 0 ? api.recipe().getConstructor(type, Fluid.class).newInstance(match, fluid)
                : api.recipe().getConstructor(type, Fluid.class, int.class).newInstance(match, fluid, temperature));
    }

    /** {@code MeltingRecipe.forAmount}: as hot as {@code heat} mB of the fluid. */
    private static void timed(Api api, Object match, String fluid, int heat) throws ReflectiveOperationException {
        Fluid f = fluid(api, fluid);
        if (f != null) register(api, api.recipe().getMethod("forAmount", api.recipe().getField("input").getType(), Fluid.class, int.class).invoke(null, match, f, heat));
    }

    private static void register(Api api, Object recipe) throws ReflectiveOperationException {
        api.registry().getMethod("registerMelting", api.recipe()).invoke(null, recipe);
    }

    private static void plain(Api api, Object item, String fluid, int amount) throws ReflectiveOperationException {
        Fluid f = fluid(api, fluid);
        if (f == null || item == null || item instanceof ItemStack s && s.isEmpty()) return;
        Class<?> type = item instanceof Block ? Block.class : item instanceof Item ? Item.class : ItemStack.class;
        api.registry().getMethod("registerMelting", type, Fluid.class, int.class).invoke(null, item, f, amount);
    }

    /** {@code addKnownOreFluid}: items crafted from these ores melt too. */
    private static void ores(Api api, String fluid, String first, int firstAmount, String second, int secondAmount) throws ReflectiveOperationException {
        Fluid f = fluid(api, fluid);
        if (f == null) return;
        Set<Pair<String, Integer>> known = new LinkedHashSet<>(List.of(Pair.of(first, firstAmount), Pair.of(second, secondAmount)));
        Method add = api.smeltery().getDeclaredMethod("addKnownOreFluid", Fluid.class, Set.class);
        add.setAccessible(true);
        add.invoke(null, f, known);
    }

    private static Object match(Api api, Object of, int amount) throws ReflectiveOperationException {
        Class<?> type = of instanceof Block ? Block.class : of instanceof Item ? Item.class : of instanceof String ? String.class : ItemStack.class;
        return api.recipe().getField("input").getType().getMethod("of", type, int.class).invoke(null, of, amount);
    }

    private static Fluid fluid(Api api, String field) {
        return constant(api.fluids(), field) instanceof Fluid f && FluidRegistry.isFluidRegistered(f) ? f : null;
    }

    private static Object constant(Class<?> owner, String field) {
        try {
            return owner.getField(field).get(null);
        } catch (ReflectiveOperationException absent) {
            return null;
        }
    }

    private static void own(String what, java.util.concurrent.Callable<?> code) {
        try {
            OredictCasting1122.asOwn(code);
        } catch (Exception | LinkageError e) {
            LOG.warn("The melting table of the Tinkers' Construct 1.12.2 API misses entries: {}", what, e);
        }
    }
}
