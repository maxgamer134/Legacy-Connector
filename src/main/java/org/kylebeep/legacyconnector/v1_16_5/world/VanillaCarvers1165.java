package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.TrapezoidFloat;
import net.minecraft.util.valueproviders.UniformFloat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;

/**
 * Forward stage A1: the static fields of 1.16's {@code net.minecraft.data.worldgen.Carvers} (the game's configured carvers, built in code; data with
 * {@code minecraft:} ids since 1.18). A read is the game's own configured carver of that id (from its worldgen bootstrap), and the biome a mod builds
 * names it by id when it is written as data ({@link #keyOf}). 1.18 dropped the ocean and underwater carvers: those read the cave and canyon.
 * 1.17's prototype carvers have no game id today: they keep 1.17.1's settings and are written into the biome's data like a mod's own carver.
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
        ConfiguredWorldCarver<?> prototype = prototype(name);
        if (prototype != null) return prototype;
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

    /** 1.17.1's {@code PROTOTYPE_CAVE}, {@code PROTOTYPE_CANYON} and {@code PROTOTYPE_CREVICE} (the carvers of its deeper test world), or null. */
    private static ConfiguredWorldCarver<?> prototype(String name) {
        VerticalAnchor lava = VerticalAnchor.aboveBottom(8);
        var blocks = WorldCarver1165.replaceable(false);
        return switch (name) {
            case "PROTOTYPE_CAVE" -> WorldCarver.CAVE.configured(new CaveCarverConfiguration(0.33333334F,
                    UniformHeight.of(VerticalAnchor.aboveBottom(8), VerticalAnchor.absolute(126)), UniformFloat.of(0.1F, 0.9F), lava,
                    CarverDebugSettings.of(false, Blocks.CRIMSON_BUTTON.defaultBlockState()), blocks, UniformFloat.of(0.7F, 1.4F), UniformFloat.of(0.8F, 1.3F),
                    UniformFloat.of(-1.0F, -0.4F)));
            case "PROTOTYPE_CANYON" -> WorldCarver.CANYON.configured(new CanyonCarverConfiguration(0.02F,
                    UniformHeight.of(VerticalAnchor.absolute(10), VerticalAnchor.absolute(67)), ConstantFloat.of(3.0F), lava,
                    CarverDebugSettings.of(false, Blocks.WARPED_BUTTON.defaultBlockState()), blocks, UniformFloat.of(-0.125F, 0.125F),
                    new CanyonCarverConfiguration.CanyonShapeConfiguration(UniformFloat.of(0.75F, 1.0F), TrapezoidFloat.of(0.0F, 6.0F, 2.0F), 3,
                            UniformFloat.of(0.75F, 1.0F), 1.0F, 0.0F)));
            case "PROTOTYPE_CREVICE" -> WorldCarver.CANYON.configured(new CanyonCarverConfiguration(0.00125F,
                    UniformHeight.of(VerticalAnchor.absolute(40), VerticalAnchor.absolute(80)), UniformFloat.of(6.0F, 8.0F), lava,
                    CarverDebugSettings.of(false, Blocks.OAK_BUTTON.defaultBlockState()), blocks, UniformFloat.of(-0.125F, 0.125F),
                    new CanyonCarverConfiguration.CanyonShapeConfiguration(UniformFloat.of(0.5F, 1.0F), UniformFloat.of(0.0F, 1.0F), 6,
                            UniformFloat.of(0.25F, 1.0F), 0.0F, 5.0F)));
            default -> null;
        };
    }
}
