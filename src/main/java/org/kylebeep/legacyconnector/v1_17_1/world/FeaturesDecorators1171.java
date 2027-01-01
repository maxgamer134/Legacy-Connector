package org.kylebeep.legacyconnector.v1_17_1.world;

import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.treedecorators.BeehiveDecorator;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;

/** 1.17's {@code Features.Decorators}: the game's shared decorators and ranges (values as 1.17.1 defined them). Stand-in of forward stage A2. */
public final class FeaturesDecorators1171 {
    public static final BeehiveDecorator BEEHIVE_0002 = new BeehiveDecorator(0.002F);
    public static final BeehiveDecorator BEEHIVE_002 = new BeehiveDecorator(0.02F);
    public static final BeehiveDecorator BEEHIVE_005 = new BeehiveDecorator(0.05F);
    /**
     * 1.16's {@code FIRE}: the fire placement with a count of 10 ({@code nextInt(nextInt(10) + 1) + 1} positions anywhere in the chunk at y 4 to 123),
     * as {@link FeatureDecorator1171#FIRE} places it.
     */
    public static final ConfiguredDecorator1171 FIRE = ConfiguredDecorator1171.of(
            net.minecraft.world.level.levelgen.placement.CountPlacement.of(net.minecraft.util.valueproviders.BiasedToBottomInt.of(1, 10)),
            net.minecraft.world.level.levelgen.placement.InSquarePlacement.spread(),
            net.minecraft.world.level.levelgen.placement.HeightRangePlacement.uniform(VerticalAnchor.absolute(4), VerticalAnchor.absolute(123)));
    public static final ConfiguredDecorator1171 HEIGHTMAP = FeatureDecorator1171.HEIGHTMAP.configured(new HeightmapConfiguration1171(Heightmap.Types.MOTION_BLOCKING));
    public static final ConfiguredDecorator1171 HEIGHTMAP_TOP_SOLID = FeatureDecorator1171.HEIGHTMAP.configured(new HeightmapConfiguration1171(Heightmap.Types.OCEAN_FLOOR_WG));
    public static final ConfiguredDecorator1171 HEIGHTMAP_WORLD_SURFACE = FeatureDecorator1171.HEIGHTMAP.configured(new HeightmapConfiguration1171(Heightmap.Types.WORLD_SURFACE_WG));
    public static final ConfiguredDecorator1171 HEIGHTMAP_DOUBLE = FeatureDecorator1171.HEIGHTMAP_SPREAD_DOUBLE.configured(new HeightmapConfiguration1171(Heightmap.Types.MOTION_BLOCKING));
    public static final RangeDecoratorConfiguration1171 FULL_RANGE = new RangeDecoratorConfiguration1171(UniformHeight.of(VerticalAnchor.bottom(), VerticalAnchor.top()));
    public static final RangeDecoratorConfiguration1171 RANGE_10_10 = new RangeDecoratorConfiguration1171(UniformHeight.of(VerticalAnchor.aboveBottom(10), VerticalAnchor.belowTop(10)));
    /** 1.16's {@code Features.Decorators} constants 1.17 dropped: nether ores' range, the ocean floor heightmap. */
    public static final ConfiguredDecorator1171 RANGE_10_20_ROOFED = FeatureDecorator1171.RANGE.configured(new RangeDecoratorConfiguration1171(10, 20, 128));
    public static final ConfiguredDecorator1171 RANGE_4_8_ROOFED = FeatureDecorator1171.RANGE.configured(new RangeDecoratorConfiguration1171(4, 8, 128));
    public static final ConfiguredDecorator1171 TOP_SOLID_HEIGHTMAP = FeatureDecorator1171.HEIGHTMAP.configured(new HeightmapConfiguration1171(Heightmap.Types.OCEAN_FLOOR_WG));
    public static final RangeDecoratorConfiguration1171 RANGE_8_8 = new RangeDecoratorConfiguration1171(UniformHeight.of(VerticalAnchor.aboveBottom(8), VerticalAnchor.belowTop(8)));
    public static final RangeDecoratorConfiguration1171 RANGE_4_4 = new RangeDecoratorConfiguration1171(UniformHeight.of(VerticalAnchor.aboveBottom(4), VerticalAnchor.belowTop(4)));
    public static final RangeDecoratorConfiguration1171 RANGE_BOTTOM_TO_60 = new RangeDecoratorConfiguration1171(UniformHeight.of(VerticalAnchor.bottom(), VerticalAnchor.absolute(60)));
    public static final ConfiguredDecorator1171 ADD_32 = FeatureDecorator1171.SPREAD_32_ABOVE.configured(NoneDecoratorConfiguration1171.INSTANCE);
    public static final ConfiguredDecorator1171 HEIGHTMAP_OCEAN_FLOOR = FeatureDecorator1171.HEIGHTMAP.configured(new HeightmapConfiguration1171(Heightmap.Types.OCEAN_FLOOR));
    /** The water depth decorator with 0: 1.21.1's filter asks the same two heightmaps. */
    public static final ConfiguredDecorator1171 HEIGHTMAP_WITH_TREE_THRESHOLD = HEIGHTMAP_OCEAN_FLOOR.decorated(
            ConfiguredDecorator1171.of(net.minecraft.world.level.levelgen.placement.SurfaceWaterDepthFilter.forMaxDepth(0)));
    public static final ConfiguredDecorator1171 HEIGHTMAP_WITH_TREE_THRESHOLD_SQUARED = HEIGHTMAP_WITH_TREE_THRESHOLD.squared();
    public static final ConfiguredDecorator1171 HEIGHTMAP_SQUARE = HEIGHTMAP.squared();
    public static final ConfiguredDecorator1171 HEIGHTMAP_DOUBLE_SQUARE = HEIGHTMAP_DOUBLE.squared();
    public static final ConfiguredDecorator1171 TOP_SOLID_HEIGHTMAP_SQUARE = HEIGHTMAP_TOP_SOLID.squared();

    private FeaturesDecorators1171() {
    }
}
