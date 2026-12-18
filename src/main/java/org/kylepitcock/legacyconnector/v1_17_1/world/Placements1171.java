package org.kylepitcock.legacyconnector.v1_17_1.world;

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

    static void register(IEventBus modBus) {
        DeferredRegister<PlacementModifierType<?>> types = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, "legacyconnector");
        types.register("heightmap_spread_double_1171", () -> HEIGHTMAP_SPREAD_DOUBLE);
        types.register("spread_32_above_1171", () -> SPREAD_32_ABOVE);
        types.register("mod_decorator_1171", () -> MOD_DECORATOR);
        types.register(modBus);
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
            return Stream.of(new BlockPos(pos.getX(), bottom + random.nextInt((height - bottom) * 2), pos.getZ()));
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

        ModDecorator(FeatureDecorator1171<?> decorator, DecoratorConfiguration1171 config) {
            this.decorator = decorator;
            this.config = config;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            if (decorator == null) return Stream.of(pos);
            return ((FeatureDecorator1171) decorator).getPositions(new DecorationContext1171(context),
                    org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182.random(random), config, pos);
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
