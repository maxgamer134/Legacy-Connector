package org.kylebeep.legacyconnector.fabric.v1_19_2;

import com.google.common.base.Suppliers;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.biome.v1.BiomeModificationContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric API 1.19.2's biome modifications by object: world generation objects were in built-in registries, so a feature could be named by itself. Since
 * 1.19.3 they are data and only a key names one; the layer's stand-ins of the built-in registries know the key.
 */
public final class FabricBiomes1192 {
    private FabricBiomes1192() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Fabric");
    private static final Set<Object> UNKNOWN = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    /**
     * The key of a world generation object, or null for one no registry holds. Fabric API threw then; the change is asked for every biome while the server
     * starts, so here it is left out and named once instead of ending the start.
     */
    private static <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, T value) {
        Identifier id = BuiltinRegistries1192.nameOf(registry, value);
        if (id != null) return ResourceKey.create(registry, id);
        if (UNKNOWN.add(value)) LOG.warn("A biome modification names an object that is in no registry {}; it is left out: {}", registry.identifier(), value);
        return null;
    }

    /** {@code ask} with the key of {@code value}; false when it has none. */
    private static <T> boolean with(ResourceKey<? extends Registry<T>> registry, T value, Predicate<ResourceKey<T>> ask) {
        ResourceKey<T> key = key(registry, value);
        return key != null && ask.test(key);
    }

    public static void addBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step, PlacedFeature feature) {
        ResourceKey<PlacedFeature> key = key(Registries.PLACED_FEATURE, feature);
        if (key != null) context.addFeature(step, key);
    }

    public static boolean removeBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step, PlacedFeature feature) {
        return with(Registries.PLACED_FEATURE, feature, key -> context.removeFeature(step, key));
    }

    public static boolean removeBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, PlacedFeature feature) {
        return with(Registries.PLACED_FEATURE, feature, context::removeFeature);
    }

    public static void addBuiltInCarver(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Carving step, ConfiguredWorldCarver<?> carver) {
        ResourceKey<ConfiguredWorldCarver<?>> key = key(Registries.CONFIGURED_CARVER, carver);
        if (key != null) context.addCarver(step, key);
    }

    public static boolean removeBuiltInCarver(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Carving step, ConfiguredWorldCarver<?> carver) {
        return with(Registries.CONFIGURED_CARVER, carver, key -> context.removeCarver(step, key));
    }

    public static boolean removeBuiltInCarver(BiomeModificationContext.GenerationSettingsContext context, ConfiguredWorldCarver<?> carver) {
        return with(Registries.CONFIGURED_CARVER, carver, context::removeCarver);
    }

    public static boolean hasBuiltInFeature(BiomeSelectionContext context, ConfiguredFeature<?, ?> feature) {
        return with(Registries.CONFIGURED_FEATURE, feature, context::hasFeature);
    }

    public static boolean hasBuiltInPlacedFeature(BiomeSelectionContext context, PlacedFeature feature) {
        return with(Registries.PLACED_FEATURE, feature, context::hasPlacedFeature);
    }

    public static boolean validForBuiltInStructure(BiomeSelectionContext context, Structure structure) {
        return with(Registries.STRUCTURE, structure, context::validForStructure);
    }

    public static void setAmbientSound(BiomeModificationContext.EffectsContext context, SoundEvent sound) {
        context.setAmbientSound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound));
    }

    /** Rain and snow are one setting since 1.19.4; the temperature tells which falls. */
    public static void setPrecipitation(BiomeModificationContext.WeatherContext context, Biome.Precipitation precipitation) {
        context.setPrecipitation(precipitation != Biome.Precipitation.NONE);
    }

    /** {@code BiomeSelectors.builtIn()}: the biomes of the built-in registry, vanilla's and those mods registered in code. */
    public static Predicate<BiomeSelectionContext> builtIn() {
        Predicate<BiomeSelectionContext> vanilla = BiomeSelectors.vanilla();
        // asked for every biome of a world: the ids are read once, by then no mod registers any more
        Supplier<Set<Identifier>> mods = Suppliers.memoize(() -> BuiltinRegistries1192.registeredIds(Registries.BIOME));
        return context -> vanilla.test(context) || mods.get().contains(context.getBiomeKey().identifier());
    }
}
