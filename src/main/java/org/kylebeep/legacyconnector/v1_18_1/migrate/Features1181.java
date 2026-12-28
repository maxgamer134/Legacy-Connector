package org.kylebeep.legacyconnector.v1_18_1.migrate;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.v1_17_1.world.VanillaFeatures1171;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.18.1's vanilla features in static fields ({@code TreeFeatures.OAK}, {@code VegetationPlacements.GRASS_BONEMEAL}): the value itself, which 1.18.2
 * wrapped in a {@code Holder}. The host's field names it by key, so the value comes from the game's built-in data; one it no longer has places nothing.
 */
public final class Features1181 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Features1181");

    private Features1181() {
    }

    public static ConfiguredFeature<?, ?> configured(ResourceKey<ConfiguredFeature<?, ?>> key) {
        HolderLookup.Provider lookup = VanillaFeatures1171.vanillaLookup();
        if (lookup != null) {
            var holder = lookup.lookupOrThrow(Registries.CONFIGURED_FEATURE).get(key);
            if (holder.isPresent()) return holder.get().value();
        }
        LOG.warn("1.18.1 feature {} has no 1.21.1 configured feature; it places nothing", key.identifier());
        return nothing();
    }

    public static PlacedFeature placed(ResourceKey<PlacedFeature> key) {
        HolderLookup.Provider lookup = VanillaFeatures1171.vanillaLookup();
        if (lookup != null) {
            var holder = lookup.lookupOrThrow(Registries.PLACED_FEATURE).get(key);
            if (holder.isPresent()) return holder.get().value();
        }
        LOG.warn("1.18.1 placed feature {} is not in 1.21.1; it places nothing", key.identifier());
        return new PlacedFeature(Holder.direct(nothing()), List.of());
    }

    private static ConfiguredFeature<?, ?> nothing() {
        return new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
    }
}
