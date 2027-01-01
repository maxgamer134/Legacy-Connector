package org.kylebeep.legacyconnector.compat.tinkers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Compat label: what a 1.12.2 Tinkers' Construct add-on registers, as Tinkers' Classic (mod id {@code tinkersclassic}) takes it. Classic is a
 * port of Tinkers' Construct 2 and keeps its numbers (an ingot is 144, the material stats, the harvest levels), so nothing is rescaled here.
 * Pure data helpers with no game classes, unit tested; {@link ClassicTinkers1122} reads the registry and {@link ClassicApi1122} registers.
 */
final class ClassicData1122 {
    private ClassicData1122() {}

    static final String ID = "tinkersclassic";

    /** One trait and its level. */
    record Trait(String id, int level) {}

    /** A 1.12.2 material's stats; a part the material has no stats for is null. */
    record Stats(FoundryData1122.Head head, FoundryData1122.Handle handle, Integer extraDurability, FoundryData1122.Bow bow, Float bowString,
            Shaft shaft, Fletching fletching) {
        boolean empty() {
            return head == null && handle == null && extraDurability == null && bow == null && bowString == null && shaft == null && fletching == null;
        }
    }

    record Shaft(float modifier, int bonusAmmo) {}
    record Fletching(float accuracy, float modifier) {}

    /**
     * A material's traits the way a Classic material holds them: the list of heads (empty: heads use the default list), the default list,
     * and the lists of the other part kinds that have their own (by Classic role name: {@code HANDLE}, {@code EXTRA}, {@code BOW},
     * {@code BOWSTRING}, {@code SHAFT}, {@code FLETCHING}, {@code PROJECTILE}).
     */
    record Traits(List<Trait> head, List<Trait> all, Map<String, List<Trait>> roles) {}

    /** Classic's part role of a 1.12.2 stat type, or null. */
    static String role(String statType) {
        return switch (statType == null ? "" : statType) {
            case "head" -> "HEAD";
            case "handle" -> "HANDLE";
            case "extra" -> "EXTRA";
            case "bow" -> "BOW";
            case "bowstring" -> "BOWSTRING";
            case "shaft" -> "SHAFT";
            case "fletching" -> "FLETCHING";
            case "projectile" -> "PROJECTILE";
            default -> null;
        };
    }

    /** The traits of a material by 1.12.2 stat type (null key: the default list); traits {@code usable} refuses are left out. */
    static Traits traits(Map<String, List<FoundryData1122.Trait>> byStat, Predicate<String> usable) {
        List<Trait> head = new ArrayList<>(), all = new ArrayList<>();
        Map<String, List<Trait>> roles = new LinkedHashMap<>();
        byStat.forEach((stat, traits) -> {
            String role = role(stat);
            if (stat != null && role == null) return; // a stat type Classic has no parts for
            Map<String, Integer> levels = new LinkedHashMap<>();
            for (FoundryData1122.Trait t : traits) {
                String id = FoundryData1122.path(t.name());
                if (!id.isEmpty() && usable.test(id)) levels.merge(id, Math.max(1, t.level()), Math::max);
            }
            List<Trait> into = role == null ? all : role.equals("HEAD") ? head : roles.computeIfAbsent(role, k -> new ArrayList<>());
            levels.forEach((id, level) -> into.add(new Trait(id, level)));
        });
        return new Traits(head, all, roles);
    }

    /** What one item of a 1.12.2 {@code RecipeMatch} is worth in material units (an ingot is 144); 0 when it is worth nothing. */
    static int itemValue(int amountNeeded, int amountMatched) {
        return amountNeeded <= 0 || amountMatched <= 0 ? 0 : Math.max(1, amountMatched / amountNeeded);
    }

    /**
     * The Classic fluids that may stand for the 1.12.2 fluid of this name, best first ({@code molten_iron}; the liquids {@code blood} and
     * the slimes have no prefix; 1.12.2 calls molten seared stone {@code stone}).
     */
    static List<String> fluidCandidates(String legacyName) {
        String path = FoundryData1122.path(legacyName);
        if (path.isEmpty()) return List.of();
        return path.startsWith("molten_") ? List.of(ID + ":" + path) : List.of(ID + ":molten_" + path, ID + ":" + path);
    }

    /** The Classic fluid id path of a {@code TinkerFluids} field of the original. */
    static String holderFluid(String field) {
        return field.equals("searedStone") ? "stone" : field.toLowerCase(java.util.Locale.ROOT);
    }

    /** The Classic cast item of one of the original's ingot, nugget, gem, plate or gear casts. */
    static String castItem(String shape) {
        return ID + ":cast_" + shape;
    }

    /** A 1.12.2 fuel burns {@code duration} for {@code amount} of fluid; Classic takes 50 at a time. */
    static int fuelDuration(int duration, int amount) {
        return Math.max(1, Math.round(duration * 50f / Math.max(1, amount)));
    }

    /** The common-tag names of a metal with the 1.12.2 ore suffix ({@code DarkMatter}: {@code dark_matter}). */
    static String metalName(String oreSuffix) {
        return FoundryData1122.path(oreSuffix);
    }

    // ---- what add-ons may name of the original's content ---------------------------------------------------------------------------

    private static final Map<String, String> ITEMS = Map.ofEntries(
            Map.entry("searedBrick", "seared_brick"), Map.entry("matSlimeBallBlood", "slimeball_blood"), Map.entry("matReinforcement", "reinforcement"),
            Map.entry("matCreativeModifier", "creative_modifier"), Map.entry("matSilkyCloth", "silky_cloth"), Map.entry("matSilkyJewel", "silky_jewel"),
            Map.entry("matNecroticBone", "necrotic_bone"), Map.entry("matMoss", "moss"), Map.entry("matMendingMoss", "mending_moss"),
            Map.entry("bacon", "bacon"), Map.entry("blockCobalt", "cobalt_block"), Map.entry("blockArdite", "ardite_block"));

    private static final Map<String, List<String>> BLOCKS = Map.of(
            // stone, cobble, paver, brick, cracked, fancy, square, road, creeper, triangle, small, tile
            "searedBlock", List.of("seared_stone", "seared_cobble", "seared_paver", "seared_bricks", "seared_cracked_bricks", "seared_fancy_bricks",
                    "seared_square_bricks", "seared_road", "seared_creeper", "seared_triangle_bricks", "seared_small_bricks", "seared_tile"),
            "searedTank", List.of("seared_tank", "seared_gauge", "seared_window"),
            "castingBlock", List.of("casting_table", "casting_basin"),
            "smelteryIO", List.of("smeltery_drain"),
            "toolForge", List.of("tool_forge"),
            "toolTables", List.of("crafting_station", "stencil_table", "part_builder", "tool_station", "pattern_chest", "part_chest"),
            "blockClearGlass", List.of("clear_glass"),
            "blockGlow", List.of("glow"));

    /** {@link Content1122#ITEMS} with Classic's names in the native column. */
    static List<Content1122.ItemField> items() {
        return Content1122.ITEMS.stream().map(f -> new Content1122.ItemField(f.field(), f.in1710(), ITEMS.get(f.field()))).toList();
    }

    /** {@link Content1122#BLOCKS} with Classic's names in the native column. */
    static List<Content1122.BlockField> blocks() {
        return Content1122.BLOCKS.stream().map(f -> new Content1122.BlockField(f.holder(), f.field(), f.name(), f.in1710(),
                BLOCKS.getOrDefault(f.field(), List.of()))).toList();
    }
}
