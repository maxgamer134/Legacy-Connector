package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.Direction;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.WeightedListInt;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.configurations.CountConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.placement.CountOnEveryLayerPlacement;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.EnvironmentScanPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.17's {@code FeatureDecorator}: the kinds of decoration. {@link #configured} gives the 1.21.1 placement modifiers that place the same way (1.18 made each
 * decorator a placement modifier, mostly one to one); the two 1.18 dropped are the layer's own ({@link Placements1171}). Stand-in of forward stage A2.
 * A mod's own decorator (its subclass, also of {@link SimpleFeatureDecorator1171}) runs as the layer's placement modifier {@link Placements1171.ModDecorator}:
 * its {@code getPositions} gets a {@link DecorationContext1171} of the chunk being decorated.
 */
public class FeatureDecorator1171<DC extends DecoratorConfiguration1171> {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.17.1");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> NOPE = new FeatureDecorator1171<>("nope");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> DARK_OAK_TREE = new FeatureDecorator1171<>("dark_oak_tree");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> ICEBERG = new FeatureDecorator1171<>("iceberg");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> CARVING_MASK = new FeatureDecorator1171<>("carving_mask");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> COUNT_MULTILAYER = new FeatureDecorator1171<>("count_multilayer");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> SQUARE = new FeatureDecorator1171<>("square");
    public static final FeatureDecorator1171<HeightmapConfiguration1171> HEIGHTMAP = new FeatureDecorator1171<>("heightmap");
    public static final FeatureDecorator1171<HeightmapConfiguration1171> HEIGHTMAP_SPREAD_DOUBLE = new FeatureDecorator1171<>("heightmap_spread_double");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> WATER_DEPTH_THRESHOLD = new FeatureDecorator1171<>("water_depth_threshold");
    public static final FeatureDecorator1171<CaveDecoratorConfiguration1171> CAVE_SURFACE = new FeatureDecorator1171<>("cave_surface");
    public static final FeatureDecorator1171<RangeDecoratorConfiguration1171> RANGE = new FeatureDecorator1171<>("range");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> SPREAD_32_ABOVE = new FeatureDecorator1171<>("spread_32_above");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> END_GATEWAY = new FeatureDecorator1171<>("end_gateway");
    public static final FeatureDecorator1171<ChanceDecoratorConfiguration1171> CHANCE = new FeatureDecorator1171<>("chance");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> COUNT = new FeatureDecorator1171<>("count");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> COUNT_NOISE = new FeatureDecorator1171<>("count_noise");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> COUNT_NOISE_BIASED = new FeatureDecorator1171<>("count_noise_biased");
    public static final FeatureDecorator1171<FrequencyWithExtraChanceDecoratorConfiguration1171> COUNT_EXTRA = new FeatureDecorator1171<>("count_extra");
    public static final FeatureDecorator1171<ChanceDecoratorConfiguration1171> LAVA_LAKE = new FeatureDecorator1171<>("lava_lake");
    public static final FeatureDecorator1171<DecoratorConfiguration1171> DECORATED = new FeatureDecorator1171<>("decorated");
    /** 1.16 decorators 1.17 removed (stage A1 reaches them through the 1.16 names). */
    public static final FeatureDecorator1171<org.kylepitcock.legacyconnector.v1_16_5.migrate.DepthAverageConfiguration1165> DEPTH_AVERAGE = new FeatureDecorator1171<>("depth_average");
    public static final FeatureDecorator1171<ChanceDecoratorConfiguration1171> WATER_LAKE = new FeatureDecorator1171<>("water_lake");
    /** 1.16's ranges biased to the bottom (1.17 made them height providers of the plain range). */
    public static final FeatureDecorator1171<RangeDecoratorConfiguration1171> RANGE_BIASED = new FeatureDecorator1171<>("range_biased");
    public static final FeatureDecorator1171<RangeDecoratorConfiguration1171> RANGE_VERY_BIASED = new FeatureDecorator1171<>("range_very_biased");
    /** 1.16's emerald ore (3 to 8 a chunk, y 4 to 31) and magma (ten blocks around half the sea level) placements. */
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> EMERALD_ORE = new FeatureDecorator1171<>("emerald_ore");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> MAGMA = new FeatureDecorator1171<>("magma");
    /** 1.16: the world surface and the ocean floor heightmaps without a configuration (1.17 made one heightmap decorator with a configuration). */
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> HEIGHTMAP_WORLD_SURFACE = new FeatureDecorator1171<>("heightmap_world_surface");
    public static final FeatureDecorator1171<NoneDecoratorConfiguration1171> TOP_SOLID_HEIGHTMAP = new FeatureDecorator1171<>("top_solid_heightmap");

    private final String name;
    /** A mod decorator's own configuration codec (data packs name it with its configuration: {@code legacyconnector:mod_decorator_1171}). */
    private final com.mojang.serialization.Codec<DC> codec;

    private FeatureDecorator1171(String name) {
        this.name = name;
        this.codec = null;
    }

    /** The configuration codec of a mod's decorator (null for the built-in kinds). */
    public com.mojang.serialization.Codec<DC> configCodec() {
        return codec;
    }

    /** A vanilla kind a mod makes again with its own codec ({@code new CountDecorator(codec)}, registered under the mod's name): places as {@code name}. */
    protected FeatureDecorator1171(String name, com.mojang.serialization.Codec<DC> codec) {
        this.name = name;
        this.codec = codec;
    }

    /** A mod's own decorator ({@code new FeatureDecorator(codec)} in a subclass). */
    protected FeatureDecorator1171(com.mojang.serialization.Codec<DC> codec) {
        this.name = null;
        this.codec = codec;
    }

    /** A mod's decorator overrides this (1.16/1.17's {@code getPositions(context, random, config, pos)}); the built-in ones are placement modifiers. */
    public java.util.stream.Stream<net.minecraft.core.BlockPos> getPositions(DecorationContext1171 context, java.util.Random random, DC config,
                                                                         net.minecraft.core.BlockPos pos) {
        return java.util.stream.Stream.of(pos);
    }

    public ConfiguredDecorator1171 configured(DC config) {
        return new ConfiguredDecorator1171(modifiers(config));
    }

    private List<PlacementModifier> modifiers(DC config) {
        Object c = config;
        if (name == null) return List.of(new Placements1171.ModDecorator(this, config));
        switch (name) {
            case "nope":
                return List.of();
            case "square":
                return List.of(InSquarePlacement.spread());
            case "count":
                return List.of(CountPlacement.of(count(c)));
            case "count_multilayer":
                return List.of(CountOnEveryLayerPlacement.of(count(c)));
            case "chance":
                return List.of(RarityFilter.onAverageOnceEvery(((ChanceDecoratorConfiguration1171) c).chance));
            case "range_biased":
            case "range_very_biased": {
                RangeDecoratorConfiguration1171 r = (RangeDecoratorConfiguration1171) c;
                if (r.maximum < 0) return List.of(HeightRangePlacement.of(r.height));
                // 1.16: y = nextInt(nextInt(maximum - topOffset) + bottomOffset) (very biased: once more); the biased height providers with the bottom
                // offset as their inner value draw the same way
                int inner = Math.max(1, r.bottomOffset);
                VerticalAnchor top = VerticalAnchor.absolute(Math.max(inner, r.maximum - r.topOffset + r.bottomOffset - 1));
                return List.of(HeightRangePlacement.of(name.equals("range_biased")
                        ? net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight.of(VerticalAnchor.absolute(0), top, inner)
                        : net.minecraft.world.level.levelgen.heightproviders.VeryBiasedToBottomHeight.of(VerticalAnchor.absolute(0), top, inner)));
            }
            case "emerald_ore":
                return List.of(CountPlacement.of(net.minecraft.util.valueproviders.UniformInt.of(3, 8)), InSquarePlacement.spread(),
                        HeightRangePlacement.uniform(VerticalAnchor.absolute(4), VerticalAnchor.absolute(31)));
            case "magma":
                // 1.16: seaLevel / 2 + 1 - 5 + nextInt(10), the nether's sea level 32
                return List.of(HeightRangePlacement.uniform(VerticalAnchor.absolute(12), VerticalAnchor.absolute(21)));
            case "range":
                return List.of(HeightRangePlacement.of(((RangeDecoratorConfiguration1171) c).height));
            case "heightmap":
                return List.of(HeightmapPlacement.onHeightmap(heightmapOf(c)));
            case "heightmap_world_surface":
                return List.of(HeightmapPlacement.onHeightmap(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG));
            case "top_solid_heightmap":
                return List.of(HeightmapPlacement.onHeightmap(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG));
            case "heightmap_spread_double":
                return List.of(new Placements1171.HeightmapSpreadDouble(heightmapOf(c)));
            case "spread_32_above":
                return List.of(Placements1171.Spread32Above.INSTANCE);
            case "count_extra":
                return List.of(countExtra((FrequencyWithExtraChanceDecoratorConfiguration1171) c));
            case "cave_surface": {
                CaveDecoratorConfiguration1171 cave = (CaveDecoratorConfiguration1171) c;
                // 1.18 placed cave floor and ceiling features this way (scan for a solid block with air before it, then step into the air)
                boolean floor = cave.surface == CaveSurface.FLOOR;
                return List.of(EnvironmentScanPlacement.scanningFor(floor ? Direction.DOWN : Direction.UP, BlockPredicate.solid(), BlockPredicate.ONLY_IN_AIR_PREDICATE,
                        cave.floorToCeilingSearchRange), RandomOffsetPlacement.vertical(ConstantInt.of(floor ? 1 : -1)));
            }
            case "lava_lake": {
                // 1.17: a chance in chance/10, at a height biased to the bottom; the layer keeps the chance and spreads the height over the world
                int chance = ((ChanceDecoratorConfiguration1171) c).chance;
                return List.of(RarityFilter.onAverageOnceEvery(Math.max(1, chance / 10)), HeightRangePlacement.of(UniformHeight.of(VerticalAnchor.bottom(), VerticalAnchor.top())));
            }
            case "depth_average": {
                // 1.16: y = nextInt(spread) + nextInt(spread) - spread + baseline, a triangle around the baseline (absolute heights, as in 1.16)
                var d = (org.kylepitcock.legacyconnector.v1_16_5.migrate.DepthAverageConfiguration1165) c;
                return List.of(HeightRangePlacement.triangle(VerticalAnchor.absolute(d.baseline - d.spread), VerticalAnchor.absolute(d.baseline + d.spread)));
            }
            case "water_lake": {
                // 1.16: one in chance, anywhere in the column's height
                int chance = ((ChanceDecoratorConfiguration1171) c).chance;
                return List.of(RarityFilter.onAverageOnceEvery(Math.max(1, chance)), InSquarePlacement.spread(),
                        HeightRangePlacement.of(UniformHeight.of(VerticalAnchor.bottom(), VerticalAnchor.top())));
            }
            case "decorated":
                return unsupported("decorated (use ConfiguredDecorator.decorated)");
            default:
                return unsupported(name);
        }
    }

    private static IntProvider count(Object config) {
        if (config instanceof CountConfiguration count) return count.count();
        throw new IllegalArgumentException("A 1.17 count decorator takes a CountConfiguration, not " + config);
    }

    /** As 1.18's {@code PlacementUtils.countExtra}: {@code count} with weight 1/chance - 1, {@code count + extra} with weight 1. */
    private static PlacementModifier countExtra(FrequencyWithExtraChanceDecoratorConfiguration1171 c) {
        float weights = 1.0F / c.extraChance;
        int base = Math.max(1, Math.round(weights) - 1);
        return CountPlacement.of(new WeightedListInt(SimpleWeightedRandomList.<IntProvider>builder()
                .add(ConstantInt.of(c.count), base).add(ConstantInt.of(c.count + c.extraCount), 1).build()));
    }

    private static List<PlacementModifier> unsupported(String what) {
        if (WARNED.add(what)) LOG.warn("1.17 feature decorator {} has no 1.21.1 placement here; its features stay at the positions so far", what);
        return new ArrayList<>();
    }

    /** The heightmap of a heightmap decoration: 1.16's {@code HEIGHTMAP} took no configuration (the motion-blocking heightmap). */
    private static net.minecraft.world.level.levelgen.Heightmap.Types heightmapOf(Object c) {
        return c instanceof HeightmapConfiguration1171 h ? h.heightmap : net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;
    }
}
