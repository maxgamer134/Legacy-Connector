package org.kylepitcock.legacyconnector.v1_16_5.world;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;

/**
 * Forward stage A1: the static fields of 1.16's {@code net.minecraft.data.worldgen.Carvers} (the game's configured carvers, built in code; data with
 * {@code minecraft:} ids since 1.18). A read is the game's own configured carver of that id (from its worldgen bootstrap), and the biome a mod builds
 * names it by id when it is written as data ({@link #keyOf}). 1.18 dropped the ocean and underwater carvers: those read the cave and canyon.
 */
public final class VanillaCarvers1165 {
    private VanillaCarvers1165() {}

    private static final Map<String, String> IDS = Map.of(
            "cave", "cave",
            "canyon", "canyon",
            "nether_cave", "nether_cave",
            "ocean_cave", "cave",
            "underwater_cave", "cave",
            "underwater_canyon", "canyon");

    private static final Map<String, ConfiguredWorldCarver<?>> CACHE = new ConcurrentHashMap<>();
    private static final Map<Object, ResourceKey<ConfiguredWorldCarver<?>>> KEYS = java.util.Collections.synchronizedMap(new IdentityHashMap<>());

    /** A read of 1.16's {@code Carvers.NAME}. */
    public static ConfiguredWorldCarver<?> field(String name) {
        return CACHE.computeIfAbsent(name, VanillaCarvers1165::resolve);
    }

    /** The id of a configured carver {@link #field} gave, or null for any other. */
    public static ResourceKey<ConfiguredWorldCarver<?>> keyOf(Object carver) {
        return KEYS.get(carver);
    }

    private static ConfiguredWorldCarver<?> resolve(String name) {
        String id = IDS.getOrDefault(name.toLowerCase(Locale.ROOT), "cave");
        ResourceKey<ConfiguredWorldCarver<?>> key = ResourceKey.create(Registries.CONFIGURED_CARVER, ResourceLocation.withDefaultNamespace(id));
        ConfiguredWorldCarver<?> value;
        try {
            value = VanillaRegistries.createLookup().lookupOrThrow(Registries.CONFIGURED_CARVER).getOrThrow(key).value();
        } catch (RuntimeException | LinkageError e) {
            // the game's bootstrap failed: 1.16's own configuration of that carver (named by id all the same)
            WorldCarver<?> carver = id.equals("nether_cave") ? WorldCarver.NETHER_CAVE : id.equals("canyon") ? WorldCarver.CANYON : WorldCarver.CAVE;
            value = WorldCarver1165.configured(carver, new ProbabilityFeatureConfiguration(id.equals("canyon") ? 0.02F : id.equals("nether_cave") ? 0.2F : 0.14285715F));
        }
        KEYS.put(value, key);
        return value;
    }
}
