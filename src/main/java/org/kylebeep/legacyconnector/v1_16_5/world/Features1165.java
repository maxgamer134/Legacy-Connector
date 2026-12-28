package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.TwistingVinesFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockPileConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import org.kylebeep.legacyconnector.v1_17_1.world.Features1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * Forward stage A1: 1.16's static feature helpers and feature members that 1.18 changed or dropped, built as 1.16 built them on 1.21.1's world
 * access ({@code TwistingVinesFeature.place}, {@code NetherForestVegetationFeature.place}, {@code Feature.isAir}, {@code isDirt(Block)}, the 1.16
 * {@code place(level, generator, random, pos, config)} of the game's features, {@code configuredCodec()}/{@code TreeDecoratorType.codec()} as codecs and
 * {@code Feature.NO_SURFACE_ORE}).
 */
public final class Features1165 {
    private Features1165() {
    }

    /**
     * 1.16's {@code Feature.NO_SURFACE_ORE}: an ore never exposed to air. 1.18 made that the ore feature with a discard chance of 1 on air exposure;
     * this marker is turned into that when it is configured ({@link #configured}).
     */
    public static final Feature<OreConfiguration> NO_SURFACE_ORE =
            org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.named(new OreFeature(OreConfiguration.CODEC), "no_surface_ore");

    public static Feature<OreConfiguration> noSurfaceOre(String field) {
        return NO_SURFACE_ORE;
    }

    /**
     * {@code feature.configured(config)} for what 1.16 configured differently ({@code Features1171.configured} asks this first): {@code NO_SURFACE_ORE} is the
     * game's ore discarding every block that touches air; a 1.16 simple block with conditions is the block behind a filter of them. Null otherwise.
     */
    public static ConfiguredFeature<?, ?> configured(Feature<?> feature, FeatureConfiguration config) {
        if (feature == NO_SURFACE_ORE && config instanceof OreConfiguration ore) {
            return new ConfiguredFeature<>(Feature.ORE, new OreConfiguration(ore.targetStates, ore.size, 1.0F));
        }
        // 1.16's simple block with its placeOn/placeIn/placeUnder lists: the block, placed where the three hold (a filter in front of it)
        FeatureConfigs1165.SimpleBlockConditions conditions = FeatureConfigs1165.simpleBlockConditions(config);
        if (feature == Feature.SIMPLE_BLOCK && conditions != null) {
            ConfiguredFeature<?, ?> plain = new ConfiguredFeature<>(Feature.SIMPLE_BLOCK, (net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration) config);
            return new ConfiguredFeature<>(org.kylebeep.legacyconnector.v1_17_1.world.DecoratedFeature1171.INSTANCE,
                    new org.kylebeep.legacyconnector.v1_17_1.world.DecoratedFeature1171.Config(net.minecraft.core.Holder.direct(plain), java.util.List.of(
                            new org.kylebeep.legacyconnector.v1_17_1.world.Placements1171.StateConditions(conditions.placeOn(), conditions.placeIn(), conditions.placeUnder()))));
        }
        return null;
    }

    /** Forge's {@code forge:dirt} as the layer renames it ({@code DataConverter1201.mapTag}): what mods added to it. 1.21.1 puts nothing of its own there. */
    private static final net.minecraft.tags.TagKey<Block> FORGE_DIRT = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "dirt"));

    /**
     * 1.16's {@code Feature.isDirt(Block)}: dirt, grass, podzol, coarse dirt or mycelium (1.18: the dirt tag). Forge 31 to 36 asked its own dirt tag
     * instead, those five and what mods add to it (a mod's own soil, which its trees grow on).
     */
    @SuppressWarnings("deprecation")
    public static boolean isDirt(Block block) {
        return block == Blocks.DIRT || block == Blocks.GRASS_BLOCK || block == Blocks.PODZOL || block == Blocks.COARSE_DIRT || block == Blocks.MYCELIUM
                || block.builtInRegistryHolder().is(FORGE_DIRT);
    }

    /** 1.16's {@code Feature.isStone(Block)}: stone, granite, diorite or andesite (1.18: a state and the base stone tag). */
    public static boolean isStone(Block block) {
        return block == Blocks.STONE || block == Blocks.GRANITE || block == Blocks.DIORITE || block == Blocks.ANDESITE;
    }

    /**
     * 1.16's {@code OreFeature.doPlace(level, random, config, x0, x1, z0, z1, y0, y1, x, y, z, width, height)} that a mod's ore feature calls: the game's
     * own blob, given the level as the generation level 1.16 placed features in and the mod's random as a random source (its sequence goes on).
     */
    public static boolean oreDoPlace(OreFeature feature, LevelAccessor level, Random random, OreConfiguration config, double minX, double maxX, double minZ,
            double maxZ, double minY, double maxY, int x, int y, int z, int width, int height) {
        return feature.doPlace((WorldGenLevel) level, Random1182.source(random), config, minX, maxX, minZ, maxZ, minY, maxY, x, y, z, width, height);
    }

    /** 1.16's {@code HugeFungusFeature.placeStem(level, random, config, pos, height, planted)} (opened by a mod's access transformer). */
    public static void fungusPlaceStem(net.minecraft.world.level.levelgen.feature.HugeFungusFeature feature, LevelAccessor level, Random random,
            net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration config, BlockPos pos, int height, boolean planted) {
        feature.placeStem((WorldGenLevel) level, Random1182.source(random), config, pos, height, planted);
    }

    /** 1.16's {@code HugeFungusFeature.placeHat(level, random, config, pos, height, planted)}. */
    public static void fungusPlaceHat(net.minecraft.world.level.levelgen.feature.HugeFungusFeature feature, LevelAccessor level, Random random,
            net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration config, BlockPos pos, int height, boolean planted) {
        feature.placeHat((WorldGenLevel) level, Random1182.source(random), config, pos, height, planted);
    }

    /** 1.16's {@code TreeFeature.isGrassOrDirtOrFarmland(level, pos)}. */
    public static boolean isGrassOrDirtOrFarmland(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, state -> isDirt(state.getBlock()) || state.is(Blocks.FARMLAND));
    }

    /**
     * 1.16's {@code TwistingVinesFeature.place(level, random, pos, spreadWidth, spreadHeight, maxHeight)}: unless the position is a bad spot, spreadWidth²
     * tries at random offsets, each dropping to the ground and growing a column of 1 to maxHeight vines (twice as long one time in six, a single vine one
     * time in five), as 1.16 did; the columns are 1.21.1's (the same code).
     */
    public static boolean twistingVinesPlace(LevelAccessor level, Random random, BlockPos pos, int spreadWidth, int spreadHeight, int maxHeight) {
        if (isInvalidVinesLocation(level, pos)) return false;
        RandomSource source = Random1182.source(random);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < spreadWidth * spreadWidth; i++) {
            at.set(pos).move(nextInt(random, -spreadWidth, spreadWidth), nextInt(random, -spreadHeight, spreadHeight), nextInt(random, -spreadWidth, spreadWidth));
            if (!findFirstAirBlockAboveGround(level, at) || isInvalidVinesLocation(level, at)) continue;
            int length = nextInt(random, 1, maxHeight);
            if (random.nextInt(6) == 0) length *= 2;
            if (random.nextInt(5) == 0) length = 1;
            TwistingVinesFeature.placeWeepingVinesColumn(level, source, at, length, 17, 25);
        }
        return true;
    }

    /** 1.16's {@code MathHelper.nextInt(random, min, max)}. */
    private static int nextInt(Random random, int min, int max) {
        return min >= max ? min : random.nextInt(max - min + 1) + min;
    }

    private static boolean findFirstAirBlockAboveGround(LevelAccessor level, BlockPos.MutableBlockPos pos) {
        do {
            pos.move(0, -1, 0);
            if (level.isOutsideBuildHeight(pos)) return false;
        } while (level.getBlockState(pos).isAir());
        pos.move(0, 1, 0);
        return true;
    }

    private static boolean isInvalidVinesLocation(LevelAccessor level, BlockPos pos) {
        if (!level.isEmptyBlock(pos)) return true;
        BlockState below = level.getBlockState(pos.below());
        return !below.is(Blocks.NETHERRACK) && !below.is(Blocks.WARPED_NYLIUM) && !below.is(Blocks.WARPED_WART_BLOCK);
    }

    /**
     * 1.16's {@code NetherForestVegetationFeature.place(level, random, pos, config, spreadWidth, spreadHeight)}: on nylium, spreadWidth² tries at
     * random offsets, each placing the configuration's state where the spot is empty and the state survives; 1.16's height limits (1 to the top
     * of the world) are the level's.
     */
    public static boolean netherVegetationPlace(LevelAccessor level, Random random, BlockPos pos, BlockPileConfiguration config, int spreadWidth, int spreadHeight) {
        if (!level.getBlockState(pos.below()).is(BlockTags.NYLIUM)) return false;
        int y = pos.getY();
        if (y < level.getMinBuildHeight() + 1 || y + 1 >= level.getMaxBuildHeight()) return false;
        RandomSource source = Random1182.source(random);
        int placed = 0;
        for (int i = 0; i < spreadWidth * spreadWidth; i++) {
            BlockPos at = pos.offset(random.nextInt(spreadWidth) - random.nextInt(spreadWidth), random.nextInt(spreadHeight) - random.nextInt(spreadHeight),
                    random.nextInt(spreadWidth) - random.nextInt(spreadWidth));
            BlockState state = config.stateProvider.getState(source, at);
            if (level.isEmptyBlock(at) && at.getY() > level.getMinBuildHeight() && state.canSurvive(level, at)) {
                level.setBlock(at, state, 2);
                placed++;
            }
        }
        return placed > 0;
    }

    /**
     * 1.16's {@code feature.place(level, generator, random, pos, config)} called on one of the game's features: the configuration as the layer configures
     * it for that feature (1.16's lake and patch configurations become 1.18's), placed with the 1.16 random.
     */
    public static boolean place(Feature<?> feature, WorldGenLevel level, ChunkGenerator generator, Random random, BlockPos pos, FeatureConfiguration config) {
        return Features1171.configured(feature, config).place(level, generator, Random1182.source(random), pos);
    }

    /** 1.16's {@code feature.configuredCodec()}: a codec (1.20.5 made it a map codec). */
    public static Codec<?> configuredCodec(Feature<?> feature) {
        return feature.configuredCodec().codec();
    }

    /** 1.16's {@code TreeDecoratorType.codec()}: a codec (1.20.5 made it a map codec). */
    public static Codec<?> treeDecoratorCodec(TreeDecoratorType<?> type) {
        return type.codec().codec();
    }

    // ------------------------------------------------------------------ ConfiguredFeature.DIRECT_CODEC as 1.16 code decodes with it

    private static volatile java.lang.invoke.MethodHandle convert1165;
    private static volatile boolean convertLooked;
    private static volatile Codec<ConfiguredFeature<?, ?>> directCodec;

    /**
     * 1.16's {@code ConfiguredFeature.DIRECT_CODEC} (stage A1 field row): what 1.16 code decodes its own JSON with. That JSON is in 1.16's form (a
     * {@code minecraft:decorated} chain, 1.16's ore, patch, tree and selector configurations), which the loader's data converter turns into 1.21.1's
     * (the decorators become the layer's decorated feature's placement); 1.16 decoded with plain JSON ops, as block and fluid names were static
     * then, so plain ops are given the world's registries (block tags, holder sets) to decode; encoding with plain ops writes inline, as 1.16 did, and
     * such 1.21.1-form JSON decodes as it is.
     */
    public static Codec<ConfiguredFeature<?, ?>> directCodec() {
        Codec<ConfiguredFeature<?, ?>> c = directCodec;
        if (c == null) {
            Codec<ConfiguredFeature<?, ?>> game = ConfiguredFeature.DIRECT_CODEC;
            c = new Codec<>() {
                @Override
                public <T> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<ConfiguredFeature<?, ?>, T>> decode(
                        com.mojang.serialization.DynamicOps<T> ops, T input) {
                    com.mojang.serialization.DynamicOps<T> registryOps = withRegistries(ops);
                    // 1.21.1-form input (a feature 1.16 code encoded and decodes again) as it is; 1.16's form through the converter
                    com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<ConfiguredFeature<?, ?>, T>> modern = game.decode(registryOps, input);
                    if (modern.result().isPresent()) return modern;
                    T converted = convert1165(ops, input);
                    return converted != null ? game.decode(registryOps, converted) : modern;
                }

                @Override
                public <T> com.mojang.serialization.DataResult<T> encode(ConfiguredFeature<?, ?> input, com.mojang.serialization.DynamicOps<T> ops, T prefix) {
                    // 1.16 wrote with plain ops inline (a registered feature as its type and configuration, which mods then rewrite by type);
                    // registry ops only for what plain ops cannot write (holder sets of registry entries)
                    com.mojang.serialization.DataResult<T> plain = game.encode(input, ops, prefix);
                    if (plain.result().isPresent() || ops instanceof net.minecraft.resources.RegistryOps<T>) return plain;
                    return game.encode(input, withRegistries(ops), prefix);
                }

                @Override
                public String toString() {
                    return "ConfiguredFeature1165[" + game + "]";
                }
            };
            directCodec = c;
        }
        return c;
    }

    /** Plain ops with the world's registries (a 1.16 mod's {@code JsonOps.INSTANCE}); registry ops as they are. */
    static <T> com.mojang.serialization.DynamicOps<T> withRegistries(com.mojang.serialization.DynamicOps<T> ops) {
        if (ops instanceof net.minecraft.resources.RegistryOps<T>) return ops;
        net.minecraft.core.RegistryAccess access = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.worldAccess();
        return access == null ? ops : net.minecraft.resources.RegistryOps.create(ops, access);
    }

    /** The input in 1.21.1's form when it is a 1.16 configured feature, else null. */
    private static <T> T convert1165(com.mojang.serialization.DynamicOps<T> ops, T input) {
        java.lang.invoke.MethodHandle h = convertHandle();
        if (h == null) return null;
        try {
            com.google.gson.JsonElement json = ops.convertTo(com.mojang.serialization.JsonOps.INSTANCE, input);
            if (!json.isJsonObject()) return null;
            String out = (String) h.invokeExact(json.toString());
            if (out == null) return null;
            return com.mojang.serialization.JsonOps.INSTANCE.convertTo(ops, com.google.gson.JsonParser.parseString(out));
        } catch (Throwable e) {
            return null;
        }
    }

    private static java.lang.invoke.MethodHandle convertHandle() {
        if (convertLooked) return convert1165;
        synchronized (Features1165.class) {
            if (!convertLooked) {
                try {
                    Class<?> c = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201", true, Features1165.class.getClassLoader());
                    convert1165 = java.lang.invoke.MethodHandles.publicLookup().findStatic(c, "configuredFeature1165",
                            java.lang.invoke.MethodType.methodType(String.class, String.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    convert1165 = null; // no loader: 1.21.1-form input only
                }
                convertLooked = true;
            }
        }
        return convert1165;
    }
}
