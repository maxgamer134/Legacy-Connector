package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.stream.Stream;

/** The two 1.17 decorators 1.18 dropped and mods' own decorators, as placement modifiers of the layer ({@code legacyconnector:heightmap_spread_double_1171}, {@code spread_32_above_1171}, {@code mod_decorator_1171}). */
public final class Placements1171 {
    private Placements1171() {
    }

    public static final PlacementModifierType<HeightmapSpreadDouble> HEIGHTMAP_SPREAD_DOUBLE = () -> HeightmapSpreadDouble.CODEC;
    public static final PlacementModifierType<Spread32Above> SPREAD_32_ABOVE = () -> Spread32Above.CODEC;
    public static final PlacementModifierType<ModDecorator> MOD_DECORATOR = () -> ModDecorator.CODEC;
    public static final PlacementModifierType<ProbabilityFilter> PROBABILITY = () -> ProbabilityFilter.CODEC;
    public static final PlacementModifierType<BelowSeaLevelOr> BELOW_SEA_LEVEL_OR = () -> BelowSeaLevelOr.CODEC;
    public static final PlacementModifierType<StateConditions> STATE_CONDITIONS = () -> StateConditions.CODEC;

    public static final PlacementModifierType<CountExtra> COUNT_EXTRA = () -> CountExtra.CODEC;
    public static final PlacementModifierType<NestedCount> NESTED_COUNT = () -> NestedCount.CODEC;
    public static final PlacementModifierType<AroundSeaLevel> AROUND_SEA_LEVEL = () -> AroundSeaLevel.CODEC;

    static void register(IEventBus modBus) {
        DeferredRegister<PlacementModifierType<?>> types = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, "legacyconnector");
        types.register("heightmap_spread_double_1171", () -> HEIGHTMAP_SPREAD_DOUBLE);
        types.register("spread_32_above_1171", () -> SPREAD_32_ABOVE);
        types.register("mod_decorator_1171", () -> MOD_DECORATOR);
        types.register("probability_1171", () -> PROBABILITY);
        types.register("below_sea_level_or_1165", () -> BELOW_SEA_LEVEL_OR);
        types.register("state_conditions_1165", () -> STATE_CONDITIONS);
        types.register("count_extra_1165", () -> COUNT_EXTRA);
        types.register("nested_count_1165", () -> NESTED_COUNT);
        types.register("around_sea_level_1165", () -> AROUND_SEA_LEVEL);
        org.kylebeep.legacyconnector.v1_15_2.migrate.Placements1152.register(types);
        types.register(modBus);
    }

    /** 1.16's and 1.17's {@code count_extra}: {@code count} positions, and {@code extra_count} more when {@code nextFloat() < extra_chance}. */
    public static final class CountExtra extends net.minecraft.world.level.levelgen.placement.RepeatingPlacement {
        static final MapCodec<CountExtra> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("count").forGetter(c -> c.count),
                com.mojang.serialization.Codec.FLOAT.fieldOf("extra_chance").forGetter(c -> c.extraChance),
                com.mojang.serialization.Codec.INT.fieldOf("extra_count").forGetter(c -> c.extraCount)).apply(i, CountExtra::new));
        private final int count;
        private final float extraChance;
        private final int extraCount;

        public CountExtra(int count, float extraChance, int extraCount) {
            this.count = count;
            this.extraChance = extraChance;
            this.extraCount = extraCount;
        }

        @Override
        protected int count(RandomSource random, BlockPos pos) {
            return count + (random.nextFloat() < extraChance ? extraCount : 0);
        }

        @Override
        public PlacementModifierType<?> type() {
            return COUNT_EXTRA;
        }
    }

    /**
     * The nether decorators of 1.16: {@code glowstone} made {@code nextInt(nextInt(count) + 1)} positions; {@code fire} ({@code fire: true}) asked
     * {@code i < nextInt(nextInt(count) + 1) + 1} on every turn, each time with new numbers.
     */
    public static final class NestedCount extends net.minecraft.world.level.levelgen.placement.RepeatingPlacement {
        static final MapCodec<NestedCount> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                net.minecraft.util.valueproviders.IntProvider.CODEC.fieldOf("count").forGetter(c -> c.count),
                com.mojang.serialization.Codec.BOOL.optionalFieldOf("fire", false).forGetter(c -> c.fire)).apply(i, NestedCount::new));
        private final net.minecraft.util.valueproviders.IntProvider count;
        private final boolean fire;

        public NestedCount(net.minecraft.util.valueproviders.IntProvider count, boolean fire) {
            this.count = count;
            this.fire = fire;
        }

        private int draw(RandomSource random) {
            return random.nextInt(random.nextInt(Math.max(1, count.sample(random))) + 1);
        }

        @Override
        protected int count(RandomSource random, BlockPos pos) {
            if (!fire) return draw(random);
            int i = 0;
            while (i < draw(random) + 1) i++;
            return i;
        }

        @Override
        public PlacementModifierType<?> type() {
            return NESTED_COUNT;
        }
    }

    /** 1.16's {@code magma}: the height is the generator's sea level (the nether's 32; a level always answers 63) - 5 + nextInt(10). */
    public static final class AroundSeaLevel extends PlacementModifier {
        public static final AroundSeaLevel INSTANCE = new AroundSeaLevel();
        static final MapCodec<AroundSeaLevel> CODEC = MapCodec.unit(() -> INSTANCE);

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            return Stream.of(pos.atY(height(random, context.generator().getSeaLevel())));
        }

        static int height(RandomSource random, int seaLevel) {
            return seaLevel - 5 + random.nextInt(10);
        }

        @Override
        public PlacementModifierType<?> type() {
            return AROUND_SEA_LEVEL;
        }
    }

    /** 1.16's per-position probability (its carving mask decorator kept each carved block with it): the position stays when {@code nextFloat() < probability}. */
    public static final class ProbabilityFilter extends net.minecraft.world.level.levelgen.placement.PlacementFilter {
        static final MapCodec<ProbabilityFilter> CODEC = com.mojang.serialization.Codec.FLOAT.fieldOf("probability").xmap(ProbabilityFilter::new, f -> f.probability);
        private final float probability;

        public ProbabilityFilter(float probability) {
            this.probability = probability;
        }

        @Override
        protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
            return random.nextFloat() < probability;
        }

        @Override
        public PlacementModifierType<?> type() {
            return PROBABILITY;
        }
    }

    /**
     * The lava lakes' rule of 1.13 to 1.17: a position below the sea level stays, one at or above it with a chance of one in {@code chance}. 1.17 wrote the
     * sea level as 63 ({@code y}); 1.16 asked the generator (no {@code y}), and 1.13 to 1.15 the level, which answered 63 in the nether too.
     */
    public static final class BelowSeaLevelOr extends net.minecraft.world.level.levelgen.placement.PlacementFilter {
        static final MapCodec<BelowSeaLevelOr> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("chance").forGetter(f -> f.chance),
                com.mojang.serialization.Codec.INT.optionalFieldOf("y").forGetter(f -> f.y)).apply(i, BelowSeaLevelOr::new));
        private final int chance;
        private final java.util.Optional<Integer> y;

        public BelowSeaLevelOr(int chance, java.util.Optional<Integer> y) {
            this.chance = Math.max(1, chance);
            this.y = y;
        }

        @Override
        protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
            return keeps(random, pos.getY(), y.orElseGet(() -> context.generator().getSeaLevel()));
        }

        boolean keeps(RandomSource random, int height, int seaLevel) {
            return height < seaLevel || random.nextInt(chance) == 0;
        }

        @Override
        public PlacementModifierType<?> type() {
            return BELOW_SEA_LEVEL_OR;
        }
    }

    /**
     * 1.16's simple block conditions: the position stays when the state below is one of {@code placeOn}, the state there one of {@code placeIn} and the
     * state above one of {@code placeUnder} (exact states, as 1.16 compared them).
     */
    public static final class StateConditions extends net.minecraft.world.level.levelgen.placement.PlacementFilter {
        private static final com.mojang.serialization.Codec<java.util.List<net.minecraft.world.level.block.state.BlockState>> STATES =
                net.minecraft.world.level.block.state.BlockState.CODEC.listOf();
        static final MapCodec<StateConditions> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                STATES.fieldOf("place_on").forGetter(c -> c.placeOn),
                STATES.fieldOf("place_in").forGetter(c -> c.placeIn),
                STATES.fieldOf("place_under").forGetter(c -> c.placeUnder)).apply(i, StateConditions::new));
        private final java.util.List<net.minecraft.world.level.block.state.BlockState> placeOn;
        private final java.util.List<net.minecraft.world.level.block.state.BlockState> placeIn;
        private final java.util.List<net.minecraft.world.level.block.state.BlockState> placeUnder;

        public StateConditions(java.util.List<net.minecraft.world.level.block.state.BlockState> placeOn, java.util.List<net.minecraft.world.level.block.state.BlockState> placeIn,
                java.util.List<net.minecraft.world.level.block.state.BlockState> placeUnder) {
            this.placeOn = java.util.List.copyOf(placeOn);
            this.placeIn = java.util.List.copyOf(placeIn);
            this.placeUnder = java.util.List.copyOf(placeUnder);
        }

        @Override
        protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
            return placeOn.contains(context.getBlockState(pos.below())) && placeIn.contains(context.getBlockState(pos))
                    && placeUnder.contains(context.getBlockState(pos.above()));
        }

        @Override
        public PlacementModifierType<?> type() {
            return STATE_CONDITIONS;
        }
    }

    /** 1.17's heightmap_spread_double: a height between the world's bottom and twice the heightmap's height above it. */
    public static final class HeightmapSpreadDouble extends PlacementModifier {
        static final MapCodec<HeightmapSpreadDouble> CODEC = Heightmap.Types.CODEC.fieldOf("heightmap").xmap(HeightmapSpreadDouble::new, h -> h.heightmap);
        private final Heightmap.Types heightmap;

        public HeightmapSpreadDouble(Heightmap.Types heightmap) {
            this.heightmap = heightmap;
        }

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            int bottom = context.getLevel().getMinBuildHeight();
            int height = context.getHeight(heightmap, pos.getX(), pos.getZ());
            if (height <= bottom) return Stream.of();
            // over the overworld's ground from 0 up, where the world of 1.16 and 1.17 began: counts are chosen for its share of tries that hit the surface
            int from = org.kylebeep.legacyconnector.v1_15_2.migrate.Placements1152.Headroom.from(height, bottom);
            return Stream.of(new BlockPos(pos.getX(), from + random.nextInt((height - from) * 2), pos.getZ()));
        }

        @Override
        public PlacementModifierType<?> type() {
            return HEIGHTMAP_SPREAD_DOUBLE;
        }
    }

    /**
     * A mod's own 1.16/1.17 decorator with its configuration: its {@code getPositions}, with the chunk's {@link DecorationContext1171} and the placement's
     * random as a {@code java.util.Random}. Its codec names the decorator's registered id and its configuration in the decorator's own codec
     * ({@code {"type": "legacyconnector:mod_decorator_1171", "decorator": "mod:id", "config": {...}}}); an unknown decorator keeps the position.
     */
    public static final class ModDecorator extends PlacementModifier {
        static final MapCodec<ModDecorator> CODEC = new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops) {
                return Stream.of(ops.createString("decorator"), ops.createString("config"));
            }

            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public <T> com.mojang.serialization.DataResult<ModDecorator> decode(com.mojang.serialization.DynamicOps<T> ops, com.mojang.serialization.MapLike<T> input) {
                T idValue = input.get("decorator");
                if (idValue == null) return com.mojang.serialization.DataResult.success(new ModDecorator(null, null));
                return net.minecraft.resources.ResourceLocation.CODEC.parse(ops, idValue).flatMap(id -> {
                    FeatureDecorator1171<?> decorator = Features1171.decorator(id);
                    if (decorator == null || decorator.configCodec() == null) {
                        return com.mojang.serialization.DataResult.error(() -> "Unknown 1.16/1.17 decorator " + id);
                    }
                    T config = input.get("config");
                    return ((com.mojang.serialization.Codec) decorator.configCodec()).parse(ops, config == null ? ops.emptyMap() : config)
                            .map(c -> new ModDecorator(decorator, (DecoratorConfiguration1171) c));
                });
            }

            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public <T> com.mojang.serialization.RecordBuilder<T> encode(ModDecorator input, com.mojang.serialization.DynamicOps<T> ops,
                    com.mojang.serialization.RecordBuilder<T> prefix) {
                net.minecraft.resources.ResourceLocation id = Features1171.decoratorId(input.decorator);
                if (id == null || input.decorator.configCodec() == null) return prefix;
                prefix.add("decorator", ops.createString(id.toString()));
                prefix.add("config", ((com.mojang.serialization.Codec) input.decorator.configCodec()).encodeStart(ops, input.config));
                return prefix;
            }
        };
        private final FeatureDecorator1171<?> decorator;
        private final DecoratorConfiguration1171 config;

        public ModDecorator(FeatureDecorator1171<?> decorator, DecoratorConfiguration1171 config) {
            this.decorator = decorator;
            this.config = config;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            if (decorator == null) return Stream.of(pos);
            return ((FeatureDecorator1171) decorator).getPositions(new DecorationContext1171(context),
                    org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(random), config, pos);
        }

        @Override
        public PlacementModifierType<?> type() {
            return MOD_DECORATOR;
        }
    }

    /** 1.17's spread_32_above: a height between 0 and 32 above the position's. */
    public static final class Spread32Above extends PlacementModifier {
        public static final Spread32Above INSTANCE = new Spread32Above();
        static final MapCodec<Spread32Above> CODEC = MapCodec.unit(() -> INSTANCE);

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            return Stream.of(pos.atY(random.nextInt(Math.max(pos.getY(), 0) + 32)));
        }

        @Override
        public PlacementModifierType<?> type() {
            return SPREAD_32_ABOVE;
        }
    }
}
