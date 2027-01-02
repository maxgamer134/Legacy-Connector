package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

import java.util.List;
import java.util.stream.Stream;

/**
 * 1.17's decorated feature ({@code Feature.DECORATED}, what {@code configuredFeature.decorated(...)} and its shortcuts made): a configured feature placed at
 * the positions of placement modifiers. 1.18 split this into placed features; a 1.17 mod still keeps and registers its decorated features as configured
 * features, so this is a feature of the layer ({@code legacyconnector:decorated_1171}) whose configuration is the inner feature and the modifiers, and
 * which runs them as 1.21.1's placed feature does. A biome gets it as a placed feature with the modifiers ({@link Features1171#placed}).
 */
public final class DecoratedFeature1171 extends Feature<DecoratedFeature1171.Config> {
    public static final DecoratedFeature1171 INSTANCE = org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.named(new DecoratedFeature1171(), "decorated");

    public record Config(Holder<ConfiguredFeature<?, ?>> feature, List<PlacementModifier> placement) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ConfiguredFeature.CODEC.fieldOf("feature").forGetter(Config::feature),
                PlacementModifier.CODEC.listOf().fieldOf("placement").forGetter(Config::placement)).apply(i, Config::new));

        /** 1.14's {@code new DecoratedFeatureConfig(feature, config, placement, placementConfig)}. */
        public <F extends FeatureConfiguration, DC extends DecoratorConfiguration1171> Config(Feature<F> feature, F config, FeatureDecorator1171<DC> decorator,
                                                                                               DC decoratorConfig) {
            this(Holder.direct(new ConfiguredFeature<>(feature, config)), decorator.configured(decoratorConfig).modifiers());
        }

        @Override
        public Stream<ConfiguredFeature<?, ?>> getFeatures() {
            return feature.value().getFeatures();
        }
    }

    /** 1.16/1.17's {@code new DecoratedFeatureConfiguration(() -> feature, decorator)}. */
    public static Config config1171(java.util.function.Supplier<?> feature, ConfiguredDecorator1171 decorator) {
        @SuppressWarnings("unchecked")
        ConfiguredFeature<?, ?> inner = (ConfiguredFeature<?, ?>) feature.get();
        return new Config(Holder.direct(inner), decorator.modifiers());
    }

    /** 1.16/1.17's {@code config.feature}: the inner configured feature. */
    public static java.util.function.Supplier<ConfiguredFeature<?, ?>> feature1171(Config config) {
        return () -> config.feature().value();
    }

    /** 1.15's {@code config.feature}: the configured feature itself. */
    public static ConfiguredFeature<?, ?> feature1152(Config config) {
        return config.feature().value();
    }

    /** 1.15's {@code new DecoratedFeatureConfiguration(feature, decorator)}. */
    public static Config config1152(ConfiguredFeature<?, ?> feature, ConfiguredDecorator1171 decorator) {
        return new Config(Holder.direct(feature), decorator.modifiers());
    }

    /** 1.16/1.17's {@code config.decorator}: the placement, as one decorator. */
    public static ConfiguredDecorator1171 decorator1171(Config config) {
        return ConfiguredDecorator1171.of(config.placement().toArray(new PlacementModifier[0]));
    }

    private DecoratedFeature1171() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        Config c = context.config();
        return new PlacedFeature(c.feature(), c.placement()).place(context.level(), context.chunkGenerator(), context.random(), context.origin());
    }

    /** {@code Feature.DECORATED}. */
    public static Feature<?> decoratedFeature() {
        return INSTANCE;
    }

    /**
     * 1.15's {@code Feature.DECORATED_FLOWER}: configured, it is a decorated feature like the others. It is an object of its own, never equal to a decorated
     * feature's {@code feature}: a mod that collects the flowers of a biome by that comparison casts their inner feature to a flower feature.
     */
    public static Feature<?> decoratedFlower() {
        return Flower.INSTANCE;
    }

    private static final class Flower extends Feature<Config> implements Features1171.SelfConfigured {
        static final Flower INSTANCE = org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.named(new Flower(), "decorated_flower");

        private Flower() {
            super(Config.CODEC);
        }

        @Override
        public ConfiguredFeature<?, ?> configure(FeatureConfiguration config) {
            return new ConfiguredFeature<>(DecoratedFeature1171.INSTANCE, (Config) config);
        }

        @Override
        public boolean place(FeaturePlaceContext<Config> context) {
            return DecoratedFeature1171.INSTANCE.place(context);
        }
    }
}
