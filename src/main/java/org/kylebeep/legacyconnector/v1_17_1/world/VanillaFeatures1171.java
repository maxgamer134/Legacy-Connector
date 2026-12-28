package org.kylebeep.legacyconnector.v1_17_1.world;

import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.SurfaceWaterDepthFilter;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;
import org.kylebeep.legacyconnector.v1_16_5.world.TreeGround1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Forward stages A1/A2: the static fields of 1.16/1.17's {@code net.minecraft.data.worldgen.Features} (the game's configured features, built in code;
 * {@code forward/1.17.1/mc-fields.tsv}). Since 1.18 the game's configured features are data with ids under {@code minecraft:}; a field read gets the
 * configured feature of the same id from the game's own worldgen bootstrap ({@link VanillaRegistries#createLookup()}, the objects 1.21.1 ships), the
 * id being the field name in lower case (1.16 registered each under that name), or the 1.21.1 id of a feature 1.18 renamed ({@link #RENAMED}).
 * A field with no 1.21.1 counterpart is a feature that places nothing (logged once), so the mod's own features built from it still load.
 *
 * <p>A 1.16 field could carry its decoration ({@code range}, {@code squared}, {@code count}: grass patches, ores, most vegetation), which 1.18 moved to
 * the placed feature of the same id. Such a field gets the game's placed feature, as a decorated feature of the layer ({@link DecoratedFeature1171}): the
 * placement 1.21.1 gives it, fitted to 1.18's world height; the overworld ores keep 1.16's amounts ({@link #ORES}). The ones without decoration ({@link #PLAIN}: trees, piles, bare patches) stay bare.
 */
public final class VanillaFeatures1171 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Features1171");

    /** 1.16/1.17 ids whose feature 1.18+ keeps under another id. */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("crimson_fungi", "crimson_fungus"),
            Map.entry("crimson_fungi_planted", "crimson_fungus_planted"),
            Map.entry("warped_fungi", "warped_fungus"),
            Map.entry("warped_fungi_planted", "warped_fungus_planted"),
            Map.entry("ore_debris_large", "ore_ancient_debris_large"),
            Map.entry("ore_debris_small", "ore_ancient_debris_small"),
            Map.entry("well", "desert_well"),
            Map.entry("spring_open", "spring_nether_open"),
            Map.entry("spring_closed", "spring_nether_closed"),
            Map.entry("spring_lava", "spring_lava_overworld"),
            Map.entry("swamp_tree", "swamp_oak"),
            Map.entry("flower_forest", "flower_flower_forest"));

    /** 1.16's fields without a decoration: the mod places them itself. */
    private static final Set<String> PLAIN = Set.of("acacia", "birch", "birch_bees_0002", "birch_bees_002", "birch_bees_005", "bonus_chest", "crimson_fungi_planted",
            "dark_oak", "end_gateway_delayed", "end_island", "end_spike", "fancy_oak", "fancy_oak_bees_0002", "fancy_oak_bees_002", "fancy_oak_bees_005",
            "flower_plain", "freeze_top_layer", "huge_brown_mushroom", "huge_red_mushroom", "jungle_bush", "jungle_tree", "jungle_tree_no_vine",
            "mega_jungle_tree", "mega_pine", "mega_spruce", "oak", "oak_bees_0002", "oak_bees_002", "oak_bees_005", "patch_berry_bush", "patch_brown_mushroom",
            "patch_cactus", "patch_red_mushroom", "patch_taiga_grass", "pile_hay", "pile_ice", "pile_melon", "pile_pumpkin", "pile_snow", "pine", "spruce",
            "super_birch_bees_0002", "void_start_platform", "warped_fungi_planted");

    /** 1.16's decorated fields whose placed feature 1.18+ keeps under another id. */
    private static final Map<String, String> PLACED = Map.ofEntries(
            Map.entry("birch_other", "trees_birch_and_oak"),
            Map.entry("brown_mushroom_giant", "brown_mushroom_old_growth"),
            Map.entry("red_mushroom_giant", "red_mushroom_old_growth"),
            // 1.18 made one of the two dark forests' vegetation
            Map.entry("dark_forest_vegetation_brown", "dark_forest_vegetation"),
            Map.entry("dark_forest_vegetation_red", "dark_forest_vegetation"),
            Map.entry("end_gateway", "end_gateway_return"),
            Map.entry("flower_forest", "flower_flower_forest"),
            Map.entry("flower_plain_decorated", "flower_plains"),
            Map.entry("forest_flower_trees", "trees_flower_forest"),
            Map.entry("forest_flower_vegetation", "flower_forest_flowers"),
            Map.entry("forest_flower_vegetation_common", "forest_flowers"),
            Map.entry("fossil", "fossil_upper"),
            Map.entry("lake_lava", "lake_lava_underground"),
            Map.entry("mushroom_field_vegetation", "mushroom_island_vegetation"),
            Map.entry("oak_badlands", "trees_badlands"),
            Map.entry("ore_debris_large", "ore_ancient_debris_large"),
            // the sparse taiga's was the one without 1.16's chance of 12
            Map.entry("patch_berry_sparse", "patch_berry_common"),
            Map.entry("patch_berry_decorated", "patch_berry_rare"),
            Map.entry("patch_waterlilly", "patch_waterlily"),
            Map.entry("plain_vegetation", "trees_plains"),
            Map.entry("spruce_snowy", "trees_snowy"),
            Map.entry("swamp_tree", "trees_swamp"),
            Map.entry("taiga_vegetation", "trees_taiga"),
            Map.entry("trees_giant", "trees_old_growth_pine_taiga"),
            Map.entry("trees_giant_spruce", "trees_old_growth_spruce_taiga"),
            Map.entry("trees_jungle_edge", "trees_sparse_jungle"),
            Map.entry("trees_mountain", "trees_windswept_hills"),
            Map.entry("trees_mountain_edge", "trees_windswept_forest"),
            Map.entry("trees_shattered_savanna", "trees_windswept_savanna"),
            // 1.17's cave features
            Map.entry("dripstone_cluster_feature", "dripstone_cluster"),
            Map.entry("rare_dripstone_cluster_feature", "dripstone_cluster"),
            Map.entry("large_dripstone_feature", "large_dripstone"),
            Map.entry("small_dripstone_feature", "pointed_dripstone"),
            Map.entry("rare_small_dripstone_feature", "pointed_dripstone"),
            Map.entry("rooted_azalea_trees", "rooted_azalea_tree"),
            Map.entry("spore_blossom_feature", "spore_blossom"),
            Map.entry("prototype_ore_granite", "ore_granite_lower"),
            Map.entry("prototype_ore_diorite", "ore_diorite_lower"),
            Map.entry("prototype_ore_andesite", "ore_andesite_lower"),
            Map.entry("well", "desert_well"));

    /**
     * 1.16's overworld ores: vein size, veins a chunk, lowest and highest y. 1.18 split them into several placed features for its deeper world, none of
     * which places what the one field did (two veins of andesite for ten), so the field keeps 1.16's numbers. The ones that reached down to 1.16's bottom and
     * that deepslate has an ore of reach today's ({@link #BOTTOM}); the stones and coal stay above y 0, as in 1.21.1. Dirt and gravel, whose single placed
     * feature is about as dense, are not here.
     */
    private record Ore(String feature, int size, int count, int min, int max, boolean triangle) {
        Ore(String feature, int size, int count, int min, int max) {
            this(feature, size, count, min, max, false);
        }
    }

    private static final int BOTTOM = Integer.MIN_VALUE;
    private static final Map<String, Ore> ORES = Map.ofEntries(
            Map.entry("ore_granite", new Ore("ore_granite", 33, 10, 0, 79)),
            Map.entry("ore_diorite", new Ore("ore_diorite", 33, 10, 0, 79)),
            Map.entry("ore_andesite", new Ore("ore_andesite", 33, 10, 0, 79)),
            Map.entry("ore_coal", new Ore("ore_coal", 17, 20, 0, 127)),
            Map.entry("ore_iron", new Ore("ore_iron", 9, 20, BOTTOM, 63)),
            Map.entry("ore_gold", new Ore("ore_gold", 9, 2, BOTTOM, 31)),
            Map.entry("ore_gold_extra", new Ore("ore_gold", 9, 20, 32, 79)),
            Map.entry("ore_redstone", new Ore("ore_redstone", 8, 8, BOTTOM, 15)),
            Map.entry("ore_diamond", new Ore("ore_diamond_small", 8, 1, BOTTOM, 15)),
            Map.entry("ore_lapis", new Ore("ore_lapis", 7, 1, BOTTOM, 30, true)),
            Map.entry("ore_infested", new Ore("ore_infested", 9, 7, BOTTOM, 63)));

    private static final Map<String, ConfiguredFeature<?, ?>> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();
    private static volatile HolderLookup.Provider vanilla;
    private static volatile boolean failed;

    private VanillaFeatures1171() {
    }

    /** A read of {@code Features.NAME}. A tree asks the ground for the sapling 1.17.1 gave it. */
    public static ConfiguredFeature<?, ?> field(String name) {
        return CACHE.computeIfAbsent(name, n -> TreeGround1165.ruled(resolve(n), TreeGround1165.of(BlockStateProvider.simple(sapling(n)))));
    }

    /** The {@code saplingProvider} of 1.17.1's trees ({@code Features}). */
    private static net.minecraft.world.level.block.Block sapling(String name) {
        if (name.startsWith("DARK_OAK")) return Blocks.DARK_OAK_SAPLING;
        if (name.contains("BIRCH")) return Blocks.BIRCH_SAPLING;
        if (name.startsWith("ACACIA")) return Blocks.ACACIA_SAPLING;
        if (name.contains("SPRUCE") || name.contains("PINE")) return Blocks.SPRUCE_SAPLING;
        if (name.startsWith("AZALEA")) return Blocks.AZALEA;
        // the bush of the jungle had the oak's
        return name.contains("JUNGLE") && !name.equals("JUNGLE_BUSH") ? Blocks.JUNGLE_SAPLING : Blocks.OAK_SAPLING;
    }

    private static final Map<String, ConfiguredFeature<?, ?>> TREES_1165 = new ConcurrentHashMap<>();

    /** A read of one of 1.16.5's trees: its height map and water depth ({@code Features} of 1.16.5; the others have the builder's own). */
    public static ConfiguredFeature<?, ?> tree1165(String name) {
        return TREES_1165.computeIfAbsent(name, n -> TreeGround1165.ruled(field(n), n.equals("DARK_OAK") ? TreeGround1165.of(Heightmap.Types.MOTION_BLOCKING, Integer.MAX_VALUE)
                : n.startsWith("FANCY_OAK") ? TreeGround1165.of(Heightmap.Types.MOTION_BLOCKING, 0)
                : n.equals("JUNGLE_BUSH") ? TreeGround1165.of(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0) : TreeGround1165.of(Heightmap.Types.OCEAN_FLOOR, 0)));
    }

    private static ConfiguredFeature<?, ?> resolve(String name) {
        String old = name.toLowerCase(Locale.ROOT);
        String id = RENAMED.getOrDefault(old, old);
        HolderLookup.Provider lookup = lookup();
        if (lookup != null) {
            ConfiguredFeature<?, ?> decorated = PLAIN.contains(old) ? null : decorated(lookup, old);
            if (decorated != null) return decorated;
            var holder = lookup.lookupOrThrow(Registries.CONFIGURED_FEATURE).get(ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.withDefaultNamespace(id)));
            if (holder.isPresent()) return holder.get().value();
        }
        if (MISSING.add(name)) LOG.warn("1.16/1.17 Features.{} has no 1.21.1 configured feature (minecraft:{}); it places nothing", name, id);
        return new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
    }

    /** A 1.16 field that carried its decoration, null when 1.21.1 has no placed feature for it. */
    private static ConfiguredFeature<?, ?> decorated(HolderLookup.Provider lookup, String old) {
        // 1.18 dropped the water lakes: one chunk in four, at any height of 1.16, without the stone rim of the lava ones
        if (old.equals("lake_water")) {
            ConfiguredFeature<?, ?> lake = new ConfiguredFeature<>(Feature.LAKE, new LakeFeature.Configuration(BlockStateProvider.simple(Blocks.WATER),
                    BlockStateProvider.simple(Blocks.AIR)));
            return Features1171.decorated(lake, ConfiguredDecorator1171.of(RarityFilter.onAverageOnceEvery(4), InSquarePlacement.spread(),
                    HeightRangePlacement.uniform(VerticalAnchor.absolute(0), VerticalAnchor.absolute(255))));
        }
        // 1.16's double lava springs (its mountains): 40 a chunk for 20
        if (old.equals("spring_lava_double")) return Features1171.count(resolve("SPRING_LAVA"), 2);
        // 1.17's two blobs of deepslate a chunk between y 0, its bottom, and 16; down to today's bottom they would spread over 80 blocks
        // (1.18's surface rules lay the whole layer instead, so there is no feature to look up)
        if (old.equals("ore_deepslate")) {
            return Features1171.decorated(new ConfiguredFeature<>(Feature.ORE, new OreConfiguration(new TagMatchTest(BlockTags.BASE_STONE_OVERWORLD),
                    Blocks.DEEPSLATE.defaultBlockState(), 64)), ConfiguredDecorator1171.of(CountPlacement.of(2), InSquarePlacement.spread(),
                    HeightRangePlacement.uniform(VerticalAnchor.absolute(0), VerticalAnchor.absolute(16))));
        }
        Ore ore = ORES.get(old);
        if (ore != null) return ore(lookup, ore);
        // 1.17's prototype ores, springs and fossils of the deeper world are what 1.18 places under the plain name
        String plain = old.startsWith("prototype_") ? old.substring("prototype_".length()) : old;
        var holder = lookup.lookupOrThrow(Registries.PLACED_FEATURE).get(
                ResourceKey.create(Registries.PLACED_FEATURE, Identifier.withDefaultNamespace(PLACED.getOrDefault(old, plain))));
        if (holder.isEmpty()) return null;
        PlacedFeature placed = holder.get().value();
        // the biome check asks for the placed feature a biome lists: it comes last again where the mod gives a biome its feature (Features1171.placed)
        // the swamp's trees stood in water one block deep (1.16.5's maxWaterDepth, 1.17.1's water depth threshold), today's in two
        boolean swamp = old.equals("swamp_tree") || old.equals("trees_swamp");
        PlacementModifier[] placement = placed.placement().stream().filter(m -> !(m instanceof BiomeFilter))
                .map(m -> swamp && m instanceof SurfaceWaterDepthFilter ? SurfaceWaterDepthFilter.forMaxDepth(1) : m).toArray(PlacementModifier[]::new);
        return Features1171.decorated(placed.feature().value(), ConfiguredDecorator1171.of(placement));
    }

    /** The ore with the stones and blocks of 1.21.1's (deepslate's variant below y 0) and 1.16's size, count and height; no vein is thinned out at air. */
    private static ConfiguredFeature<?, ?> ore(HolderLookup.Provider lookup, Ore ore) {
        OreConfiguration now = (OreConfiguration) lookup.lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(
                ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.withDefaultNamespace(ore.feature()))).value().config();
        VerticalAnchor min = ore.min() == BOTTOM ? VerticalAnchor.bottom() : VerticalAnchor.absolute(ore.min());
        VerticalAnchor max = VerticalAnchor.absolute(ore.max());
        return Features1171.decorated(new ConfiguredFeature<>(Feature.ORE, new OreConfiguration(now.targetStates, ore.size())),
                ConfiguredDecorator1171.of(CountPlacement.of(ore.count()), InSquarePlacement.spread(),
                        ore.triangle() ? HeightRangePlacement.triangle(min, max) : HeightRangePlacement.uniform(min, max)));
    }

    /** The game's built-in data as a lookup, readable before a world exists; null when it cannot be built. */
    public static HolderLookup.Provider vanillaLookup() {
        return lookup();
    }

    private static HolderLookup.Provider lookup() {
        if (vanilla != null || failed) return vanilla;
        synchronized (VanillaFeatures1171.class) {
            if (vanilla == null && !failed) {
                try {
                    vanilla = VanillaRegistries.createLookup();
                } catch (RuntimeException | LinkageError e) {
                    failed = true;
                    LOG.warn("The game's own configured features could not be built for 1.16/1.17 Features reads; they place nothing", e);
                }
            }
        }
        return vanilla;
    }
}
