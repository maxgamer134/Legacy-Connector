package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.featuresize.ThreeLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.AcaciaFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.BlobFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.BushFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.DarkOakFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FancyFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.MegaJungleFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.MegaPineFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.PineFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.SpruceFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.DarkOakTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.FancyTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.ForkingTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.GiantTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.MegaJungleTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;

/**
 * 1.15's tree parts: foliage placers made with a radius and its spread alone (the heights were the configuration's), and the tree features that 1.16
 * folded into {@code Feature.TREE} with a trunk placer ({@code NORMAL_TREE}, {@code ACACIA_TREE}, {@code FANCY_TREE}).
 */
public final class TreeParts1152 {
    /** Radius and spread of the placers 1.15 code made; the configuration's heights join them in {@link #foliage}. */
    private static final Map<FoliagePlacer, int[]> RADII = Collections.synchronizedMap(new WeakHashMap<>());

    private TreeParts1152() {}

    private static <T extends FoliagePlacer> T made(T placer, int radius, int random) {
        RADII.put(placer, new int[] {radius, random});
        return placer;
    }

    public static BlobFoliagePlacer blob(int radius, int random) {
        return made(new BlobFoliagePlacer(range(radius, random), ConstantInt.of(0), 3), radius, random);
    }

    public static AcaciaFoliagePlacer acacia(int radius, int random) {
        return made(new AcaciaFoliagePlacer(range(radius, random), ConstantInt.of(0)), radius, random);
    }

    public static SpruceFoliagePlacer spruce(int radius, int random) {
        return made(new SpruceFoliagePlacer(range(radius, random), UniformInt.of(0, 2), UniformInt.of(1, 2)), radius, random);
    }

    public static PineFoliagePlacer pine(int radius, int random) {
        return made(new PineFoliagePlacer(range(radius, random), ConstantInt.of(1), UniformInt.of(3, 4)), radius, random);
    }

    /** {@code value} to {@code value + random}, within what a placer's codec takes (0 to 16). */
    private static IntProvider range(int value, int random) {
        int from = Mth.clamp(value, 0, 16);
        int to = Mth.clamp(value + Math.max(0, random), from, 16);
        return from == to ? ConstantInt.of(from) : UniformInt.of(from, to);
    }

    static int height(int value) {
        return Mth.clamp(value, 0, 32);
    }

    static int spread(int value) {
        return Mth.clamp(value, 0, 24);
    }

    /** The configuration's foliage placer with its foliage heights, as 1.16 wrote vanilla's trees (oak 3 rows and the top, spruce by its bare trunk). */
    static FoliagePlacer foliage(LegacyTreeBuilder1152 b) {
        FoliagePlacer placer = b.foliagePlacer;
        int[] r = placer == null ? null : RADII.get(placer);
        if (r == null) return placer;
        IntProvider radius = range(r[0], r[1]);
        IntProvider offset = range(b.trunkTopOffset, b.trunkTopOffsetRandom);
        // 1.15: the foliage starts above the bare trunk when that is given, else foliageHeight below the top
        int rows = b.trunkHeight >= 0 ? b.baseHeight - b.trunkHeight : b.foliageHeight;
        if (placer.getClass() == BlobFoliagePlacer.class) return new BlobFoliagePlacer(radius, ConstantInt.of(0), Mth.clamp(rows, 0, 16));
        if (placer.getClass() == SpruceFoliagePlacer.class) return new SpruceFoliagePlacer(radius, offset, range(Math.max(0, b.trunkHeight), b.trunkHeightRandom));
        if (placer.getClass() == PineFoliagePlacer.class) return new PineFoliagePlacer(radius, offset, range(b.foliageHeight, b.foliageHeightRandom));
        return placer;
    }

    /** 1.15's {@code foliagePlacer.getTreeRadiusForHeight(trunkHeight, height, radius, y)}: the free width a tree needs at a height. */
    public static int radiusForHeight(FoliagePlacer placer, int trunkHeight, int height, int radius, int y) {
        if (placer instanceof BlobFoliagePlacer) return y == 0 ? 0 : 1;
        if (placer instanceof AcaciaFoliagePlacer) return y == 0 ? 0 : 2;
        return y <= 1 ? 0 : 2;
    }

    /** A read of one of 1.15's tree features. */
    public static Feature<?> feature(String name) {
        for (Shape shape : Shape.values()) {
            if (shape.name().equals(name)) return Shaped.OF.get(shape);
        }
        return Feature.TREE;   // NORMAL_TREE
    }

    /** The trunk, foliage and free space 1.16 wrote for the tree features 1.15 had apart from {@code NORMAL_TREE}. */
    enum Shape { ACACIA_TREE, FANCY_TREE, JUNGLE_GROUND_BUSH, DARK_OAK_TREE, MEGA_JUNGLE_TREE, MEGA_SPRUCE_TREE }

    /** A 1.15 configuration in the shape of that feature (any other one as it is). */
    static TreeConfiguration shaped(TreeConfiguration config, Shape shape) {
        if (!(config instanceof LegacySmallTree1152 small)) return config;
        LegacyTreeBuilder1152 b = new LegacyTreeBuilder1152(small.trunkProvider, small.foliageProvider);
        b.decorators = small.decorators;
        b.ignoreVines = small.ignoreVines;
        b.baseHeight = small.baseHeight;
        int height = height(small.baseHeight);
        int interval = small instanceof LegacyMegaTree1152 mega ? spread(mega.heightInterval - 1) : 0;
        int crown = small instanceof LegacyMegaTree1152 mega ? Mth.clamp(mega.crownHeight, 0, 20) : 0;
        IntProvider none = ConstantInt.of(0), two = ConstantInt.of(2);
        return switch (shape) {
            case ACACIA_TREE -> new LegacySmallTree1152(b, new ForkingTrunkPlacer(height, spread(small.heightRandA), spread(small.heightRandB)), small.foliagePlacer,
                    new TwoLayersFeatureSize(1, 0, 2));
            case FANCY_TREE -> new LegacySmallTree1152(b, new FancyTrunkPlacer(3, 11, 0), new FancyFoliagePlacer(two, ConstantInt.of(4), 4),
                    new TwoLayersFeatureSize(0, 0, 0, OptionalInt.of(4)));
            case JUNGLE_GROUND_BUSH -> new LegacySmallTree1152(b, new StraightTrunkPlacer(1, 0, 0), new BushFoliagePlacer(two, ConstantInt.of(1), 2),
                    new TwoLayersFeatureSize(0, 0, 0));
            case DARK_OAK_TREE -> new LegacySmallTree1152(b, new DarkOakTrunkPlacer(height, 2, 1), new DarkOakFoliagePlacer(none, none),
                    new ThreeLayersFeatureSize(1, 1, 0, 1, 2, OptionalInt.empty()));
            case MEGA_JUNGLE_TREE -> new LegacySmallTree1152(b, new MegaJungleTrunkPlacer(height, 2, interval), new MegaJungleFoliagePlacer(two, none, 2),
                    new TwoLayersFeatureSize(1, 1, 2));
            case MEGA_SPRUCE_TREE -> new LegacySmallTree1152(b, new GiantTrunkPlacer(height, 2, interval),
                    new MegaPineFoliagePlacer(none, none, UniformInt.of(crown, crown + 4)), new TwoLayersFeatureSize(1, 1, 2));
        };
    }

    /** One of those features: the game's tree feature with that shape. */
    static final class Shaped extends Feature<TreeConfiguration> {
        static final Map<Shape, Shaped> OF = new java.util.EnumMap<>(Shape.class);

        static {
            for (Shape shape : Shape.values()) OF.put(shape, org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.named(new Shaped(shape), shape.name().toLowerCase(java.util.Locale.ROOT)));
        }

        private final Shape shape;

        private Shaped(Shape shape) {
            super(TreeConfiguration.CODEC);
            this.shape = shape;
        }

        @Override
        public boolean place(FeaturePlaceContext<TreeConfiguration> context) {
            return grow(context, shaped(context.config(), shape), context.origin());
        }
    }

    static boolean grow(FeaturePlaceContext<? extends TreeConfiguration> context, TreeConfiguration config, BlockPos origin) {
        return Feature.TREE.place(new FeaturePlaceContext<>(Optional.empty(), context.level(), context.chunkGenerator(), context.random(), origin, config));
    }

    /** {@code =args} token: the server level behind the {@code LevelAccessor} 1.15 grew a sapling's tree in. */
    public static net.minecraft.server.level.ServerLevel serverLevel(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.ServerLevelAccessor server ? server.getLevel() : null;
    }

    /** Forge's {@code level.getMaxHeight()} of a world generation reader. */
    public static int maxHeight(LevelSimulatedReader level) {
        return level instanceof LevelHeightAccessor heights ? (heights.getMaxY() + 1) : 256;
    }

    /** 1.15's {@code treeConfiguration.baseHeight}. */
    public static int baseHeight(TreeConfiguration config) {
        return config instanceof LegacySmallTree1152 small ? small.baseHeight : config.trunkPlacer.getTreeHeight(net.minecraft.util.RandomSource.create(0L));
    }

    /** Forge 31's {@code treeConfiguration.getSapling()}. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable sapling(TreeConfiguration config) {
        if (config instanceof LegacySmallTree1152 small && small.sapling instanceof legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable p) return p;
        return (legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable) net.minecraft.world.level.block.Blocks.OAK_SAPLING;
    }
}
