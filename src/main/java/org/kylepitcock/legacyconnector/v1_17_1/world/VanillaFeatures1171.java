package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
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
 * <p>Only the configured feature comes across: a 1.16 field of an ore or patch also carried its decoration ({@code range}, {@code squared}), which
 * 1.18 moved to the placed feature of the same id; the mods read these fields almost only for tree and vegetation features without decoration.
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

    private static final Map<String, ConfiguredFeature<?, ?>> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();
    private static volatile HolderLookup.RegistryLookup<ConfiguredFeature<?, ?>> vanilla;
    private static volatile boolean failed;

    private VanillaFeatures1171() {
    }

    /** A read of {@code Features.NAME}. */
    public static ConfiguredFeature<?, ?> field(String name) {
        return CACHE.computeIfAbsent(name, VanillaFeatures1171::resolve);
    }

    private static ConfiguredFeature<?, ?> resolve(String name) {
        String id = name.toLowerCase(Locale.ROOT);
        id = RENAMED.getOrDefault(id, id);
        HolderLookup.RegistryLookup<ConfiguredFeature<?, ?>> lookup = lookup();
        if (lookup != null) {
            var holder = lookup.get(ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace(id)));
            if (holder.isPresent()) return holder.get().value();
        }
        if (MISSING.add(name)) LOG.warn("1.16/1.17 Features.{} has no 1.21.1 configured feature (minecraft:{}); it places nothing", name, id);
        return new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
    }

    private static HolderLookup.RegistryLookup<ConfiguredFeature<?, ?>> lookup() {
        if (vanilla != null || failed) return vanilla;
        synchronized (VanillaFeatures1171.class) {
            if (vanilla == null && !failed) {
                try {
                    vanilla = VanillaRegistries.createLookup().lookupOrThrow(Registries.CONFIGURED_FEATURE);
                } catch (RuntimeException | LinkageError e) {
                    failed = true;
                    LOG.warn("The game's own configured features could not be built for 1.16/1.17 Features reads; they place nothing", e);
                }
            }
        }
        return vanilla;
    }
}
