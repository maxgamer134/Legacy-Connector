package org.kylebeep.legacyconnector.compat.forestry;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Forestry 4's registry names ({@code GameRegistry.findItem("Forestry", "honeyDrop")}, bdlib's {@code Forestry:sturdyMachine} recipe
 * entries) as the Forestry CE items that replaced them. A Forestry 4 item with subtypes becomes one legacy item whose metas stand for
 * the CE items in Forestry 4's subtype order; subtypes CE dropped (pulsating dust, charged and omega drops) fall back to the first
 * one CE has. Items of Forestry CE modules that are not installed (butterflies) are left out.
 */
final class LegacyItemNames {
    private LegacyItemNames() {}

    /** Forestry 4 name to CE paths by meta (null: no CE counterpart; "a|b": the first that exists; a namespace other than forestry may be given). */
    private static final Map<String, String[]> NAMES = new LinkedHashMap<>();

    private static void name(String legacy, String... modernByMeta) {
        NAMES.put(legacy, modernByMeta);
    }

    static {
        name("sturdyMachine", "sturdy_casing");
        name("hardenedMachine", "hardened_casing");
        name("impregnatedCasing", "impregnated_casing");
        name("flexibleCasing", "flexible_casing");
        name("honeyDrop", "honey_drop", null, null); // honey, charged, omega
        name("honeydew", "honeydew");
        name("royalJelly", "royal_jelly");
        name("pollen", "pollen_cluster", "crystalline_pollen_cluster");
        name("pollenFertile", "tree_pollen");
        name("beeswax", "beeswax");
        name("refractoryWax", "refractory_wax");
        name("propolis", "propolis", "sticky_propolis|propolis_sticky", "pulsating_propolis", "silky_propolis");
        name("craftingMaterial", null, "pulsating_mesh", "silk_wisp", "woven_silk", "dissipation_charge", "ice_shard", "scented_paneling");
        name("beeCombs", "honey_comb", "cocoa_comb", "simmering_comb", "stringy_comb", "frozen_comb", "dripping_comb", "silky_comb",
                "parched_comb", "mysterious_comb", "bee_comb_irradiated", "powdery_comb", "bee_comb_reddened", "bee_comb_darkened",
                "bee_comb_omega", "wheaten_comb", "mossy_comb", "mellow_comb");
        name("beeDroneGE", "drone_bee");
        name("beePrincessGE", "princess_bee");
        name("beeQueenGE", "queen_bee");
        name("beeLarvaeGE", "larvae_bee");
        name("butterflyGE", "butterfly");
        name("caterpillarGE", "caterpillar");
        name("serumGE", "butterfly_serum");
        name("sapling", "tree_sapling");
        name("frameUntreated", "untreated_frame");
        name("frameImpregnated", "impregnated_frame");
        name("frameProven", "proven_frame");
        name("apiaristHelmet", "apiarists_hat");
        name("apiaristChest", "apiarists_shirt");
        name("apiaristLegs", "apiarists_pants");
        name("apiaristBoots", "apiarists_shoes");
        name("smoker", "bee_smoker");
        name("scoop", "proven_scoop");
        name("ingotCopper", "copper_ingot|minecraft:copper_ingot");
        name("ingotTin", "tin_ingot");
        name("ingotBronze", "bronze_ingot");
        name("gearCopper", "copper_gear");
        name("gearTin", "tin_gear");
        name("gearBronze", "bronze_gear");
        name("ash", "ash");
        name("peat", "peat");
        name("bituminousPeat", "bituminous_peat");
        name("mulch", "mulch");
        name("fertilizerCompound", "fertilizer_compound|fertilizer");
        name("fertilizerBio", "compost");
        name("waxCapsule", "wax_capsule");
        name("refractoryEmpty", "refractory_capsule");
        name("canEmpty", "can");
        name("apatite", "apatite");
        name("thermionicTubes", "copper_electron_tube", "tin_electron_tube", "bronze_electron_tube", "iron_electron_tube",
                "golden_electron_tube", "diamantine_electron_tube", "obsidian_electron_tube", "blazing_electron_tube",
                "rubber_electron_tube|electron_tube_rubber", "emerald_electron_tube", "apatine_electron_tube", "lapis_electron_tube", "ender_electron_tube", "orchid_electron_tube|electron_tube_orchid");
        name("crate", "crate");
        for (String bag : new String[] {"miner", "digger", "forester", "hunter", "adventurer", "builder"}) {
            name(bag + "Bag", bag + "_backpack");
            name(bag + "BagT2", "woven_" + bag + "_backpack");
        }
        name("apiaristBag", "apiarists_backpack");
        name("lepidopteristBag", "lepidopterists_backpack");
        name("chipsets", "basic_circuit_board", "enhanced_circuit_board", "refined_circuit_board", "intricate_circuit_board");
        name("solderingIron", "soldering_iron");
        name("wrench", "wrench");
        name("pipette", "pipette");
        name("grafter", "grafter");
        name("grafterProven", "proven_grafter");
        name("bronzePickaxe", "survivalists_pickaxe");
        name("bronzeShovel", "survivalists_shovel");
        name("brokenBronzePickaxe", "broken_survivalists_pickaxe");
        name("brokenBronzeShovel", "broken_survivalists_shovel");
        name("kitPickaxe", "pickaxe_kit");
        name("kitShovel", "shovel_kit");
        name("carton", "carton");
        name("oakStick", "impregnated_stick");
        name("woodPulp", "wood_pulp");
        name("phosphor", "phosphor");
        name("waxCast", "wax_cast");
        name("mouldyWheat", "mouldy_wheat");
        name("decayingWheat", "decaying_wheat");
        name("iodineCapsule", "iodine_capsule");
        name("ambrosia", "ambrosia");
        name("honeyedSlice", "honeyed_slice");
        name("honeyPot", "honey_pot");
        name("infuser", "infuser");
        name("fruits", "cherry", "walnut", "chestnut", "lemon", "plum", "date", "papaya");
        name("stamps", "stamp_1n", "stamp_2n", "stamp_5n", "stamp_10n", "stamp_20n", "stamp_50n", "stamp_100n");
        name("letters", "letter");
        name("catalogue", "catalog");
        name("researchNote", "research_note");
        name("habitatLocator", "habitat_locator");
        name("imprinter", "imprinter");
        name("beealyzer", "portable_analyzer"); // one for all three in CE
        name("treealyzer", "portable_analyzer");
        name("flutterlyzer", "portable_analyzer");
        name("naturalistHelmet", "spectacles");
        name("cart.beehouse", "cart_bee_house", "cart_apiary");
        // the block names of Forestry 1.4.7 to 1.6.4 (its block list, BlockInterface): four woods a log block, sixteen a planks block, in the order
        // of its wood types (its desert acacia is camelthorn now, its citrus lemon, its cherry sour cherry, its giganteum giant sequoia)
        name("log1", "larch_log", "teak_log", "camelthorn_log", "lime_log");
        name("log2", "chestnut_log", "wenge_log", "baobab_log", "sequoia_log");
        name("log3", "kapok_log", "ebony_log", "mahogany_log", "balsa_log");
        name("log4", "willow_log", "walnut_log", "greenheart_log", "sour_cherry_log");
        name("log5", "mahoe_log", "poplar_log", "palm_log", "papaya_log");
        name("log6", "pine_log", "plum_log", "maple_log", "lemon_log");
        name("log7", "giant_sequoia_log");
        name("planks", "larch_planks", "teak_planks", "camelthorn_planks", "lime_planks", "chestnut_planks", "wenge_planks",
                "baobab_planks", "sequoia_planks", "kapok_planks", "ebony_planks", "mahogany_planks", "balsa_planks", "willow_planks",
                "walnut_planks", "greenheart_planks", "sour_cherry_planks");
        name("planks1", "larch_planks", "teak_planks", "camelthorn_planks", "lime_planks", "chestnut_planks", "wenge_planks",
                "baobab_planks", "sequoia_planks", "kapok_planks", "ebony_planks", "mahogany_planks", "balsa_planks", "willow_planks",
                "walnut_planks", "greenheart_planks", "sour_cherry_planks");
        name("planks2", "mahoe_planks", "poplar_planks", "palm_planks", "papaya_planks", "pine_planks", "plum_planks", "maple_planks",
                "lemon_planks", "giant_sequoia_planks");
    }

    /** Registers every name whose CE item exists; returns how many. Runs once, after the modern registries are filled. */
    static int install() {
        int done = 0;
        for (var e : NAMES.entrySet()) {
            String[] paths = e.getValue();
            Item[] modern = new Item[paths.length];
            boolean any = false;
            for (int meta = 0; meta < paths.length; meta++) {
                if (paths[meta] == null) continue;
                for (String path : paths[meta].split("\\|")) {
                    ResourceLocation rl = path.indexOf(':') >= 0 ? ResourceLocation.parse(path) : ResourceLocation.fromNamespaceAndPath("forestry", path);
                    if (!BuiltInRegistries.ITEM.containsKey(rl)) continue;
                    modern[meta] = BuiltInRegistries.ITEM.get(rl);
                    any = true;
                    break;
                }
            }
            if (!any) continue;
            String legacy = "Forestry:" + e.getKey();
            // the exact kinds: a subtype CE has no item for is not the first one in a world that has it
            ItemBridge.originalForm(paths.length == 1 ? ItemBridge.wrapModern(legacy, modern[0]) : ItemBridge.wrapModernSubtypes(legacy, modern),
                    OldStacks.form(e.getKey(), modern));
            done++;
        }
        return done;
    }
}
