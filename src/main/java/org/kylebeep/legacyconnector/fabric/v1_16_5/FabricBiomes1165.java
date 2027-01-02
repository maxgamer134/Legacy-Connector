package org.kylebeep.legacyconnector.fabric.v1_16_5;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModification;
import net.fabricmc.fabric.api.biome.v1.BiomeModificationContext;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric API 1.16.5's biome modifications named a <em>configured</em> feature; since 1.18 a biome holds placed features, and the descriptors are the same
 * ({@code ResourceKey}), so the old key reached the placed feature registry and ended the start. The key is turned into that of the placed feature the
 * layer writes for every configured feature such a mod registers ({@code WorldgenData1192}: its decoration, then the biome check, as for a Forge mod's
 * {@code addFeature}). A feature that has none (one of the game's own of 1.16, or one that could not be written) is left out and named once.
 */
public final class FabricBiomes1165 {
    private FabricBiomes1165() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Fabric");
    private static final Set<ResourceLocation> UNKNOWN = ConcurrentHashMap.newKeySet();

    /** {@code BiomeModifications.addFeature(selector, step, configuredFeatureKey)}. */
    public static void addFeature(Predicate<BiomeSelectionContext> selector, GenerationStep.Decoration step, ResourceKey<?> key) {
        BiomeModifications.create(key.location()).add(ModificationPhase.ADDITIONS, selector,
                context -> addFeature(context.getGenerationSettings(), step, key));
    }

    public static void addFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step, ResourceKey<?> key) {
        try {
            context.addFeature(step, placedKey(key));
        } catch (IllegalStateException | IllegalArgumentException e) {
            left(key, e);
        }
    }

    public static boolean removeFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step, ResourceKey<?> key) {
        try {
            return context.removeFeature(step, placedKey(key));
        } catch (IllegalStateException | IllegalArgumentException e) {
            left(key, e);
            return false;
        }
    }

    public static boolean removeFeature(BiomeModificationContext.GenerationSettingsContext context, ResourceKey<?> key) {
        try {
            return context.removeFeature(placedKey(key));
        } catch (IllegalStateException | IllegalArgumentException e) {
            left(key, e);
            return false;
        }
    }

    /*
     * The same calls with the object itself (Fabric API 1.16.5 and 1.18.2, "built in"): 1.21.1 names features and carvers by key only, so the key is
     * the one the mod registered the object under in code.
     */
    public static void addBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step, PlacedFeature feature) {
        ResourceKey<?> key = keyOf(Registries.PLACED_FEATURE, feature);
        if (key != null) addFeature(context, step, key);
    }

    public static void addBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step,
            ConfiguredFeature<?, ?> feature) {
        ResourceKey<?> key = keyOf(Registries.CONFIGURED_FEATURE, feature);
        if (key != null) addFeature(context, step, key);
    }

    public static boolean removeBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step,
            PlacedFeature feature) {
        ResourceKey<?> key = keyOf(Registries.PLACED_FEATURE, feature);
        return key != null && removeFeature(context, step, key);
    }

    public static boolean removeBuiltInFeature(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Decoration step,
            ConfiguredFeature<?, ?> feature) {
        ResourceKey<?> key = keyOf(Registries.CONFIGURED_FEATURE, feature);
        return key != null && removeFeature(context, step, key);
    }

    @SuppressWarnings("unchecked")
    public static void addBuiltInCarver(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Carving step,
            ConfiguredWorldCarver<?> carver) {
        ResourceKey<?> key = keyOf(Registries.CONFIGURED_CARVER, carver);
        if (key != null) context.addCarver(step, (ResourceKey<ConfiguredWorldCarver<?>>) key);
    }

    @SuppressWarnings("unchecked")
    public static boolean removeBuiltInCarver(BiomeModificationContext.GenerationSettingsContext context, GenerationStep.Carving step,
            ConfiguredWorldCarver<?> carver) {
        ResourceKey<?> key = keyOf(Registries.CONFIGURED_CARVER, carver);
        return key != null && context.removeCarver(step, (ResourceKey<ConfiguredWorldCarver<?>>) key);
    }

    private static <T> ResourceKey<T> keyOf(ResourceKey<net.minecraft.core.Registry<T>> registry, Object value) {
        ResourceLocation id = WorldgenData1192.idOf(registry, value);
        if (id != null) return ResourceKey.create(registry, id);
        once("unregistered_" + registry.location().getPath(), "A biome modification passes an object no mod registered in code; it is left out ("
                + registry.location().getPath() + ")");
        return null;
    }

    /** 1.16's surface builder of a biome: since 1.18 the surface is a rule of the dimension's noise settings, which one biome cannot swap. */
    public static void setBuiltInSurfaceBuilder(BiomeModificationContext.GenerationSettingsContext context, ConfiguredSurfaceBuilder1165 builder) {
        once("surface_builder", "A biome modification sets a biome's surface builder; 1.21.1 has none, the surface stays");
    }

    /** 1.18 and older: a biome's category; 1.19 removed it (tags name the groups), so a new one has nowhere to go. */
    public static void setCategory(BiomeModificationContext context, BiomeCategory1182 category) {
        once("biome_category", "A biome modification sets a biome's category; 1.21.1 biomes have none");
    }

    /** 1.18 and older: whether a player's first spawn may be in the biome; 1.21.1 picks the spawn by climate. */
    public static void setPlayerSpawnFriendly(BiomeModificationContext.SpawnSettingsContext context, boolean friendly) {
        once("player_spawn_friendly", "A biome modification sets whether players may first spawn in a biome; 1.21.1 has no such setting");
    }

    private static void once(String what, String message) {
        if (UNKNOWN.add(ResourceLocation.fromNamespaceAndPath("legacyconnector", what))) LOG.warn(message);
    }

    /** The biome whose modifiers run on this thread ({@link #add}): since 1.16 a structure lists its biomes, and the context does not name its biome. */
    private static final ThreadLocal<ResourceLocation> BIOME = new ThreadLocal<>();

    /** {@code BiomeModification.add(phase, selector, modifier)}, with the biome noted for the structure calls of the modifier. */
    public static BiomeModification add(BiomeModification modification, ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            Consumer<BiomeModificationContext> modifier) {
        return add(modification, phase, selector, (BiomeSelectionContext selection, BiomeModificationContext context) -> modifier.accept(context));
    }

    public static BiomeModification add(BiomeModification modification, ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            BiConsumer<BiomeSelectionContext, BiomeModificationContext> modifier) {
        return modification.add(phase, selector, (BiomeSelectionContext selection, BiomeModificationContext context) -> {
            BIOME.set(selection.getBiomeKey().location());
            try {
                modifier.accept(selection, context);
            } finally {
                BIOME.remove();
            }
        });
    }

    /** {@code BiomeModifications.addStructure(selector, configuredStructureKey)}. */
    public static void addStructure(Predicate<BiomeSelectionContext> selector, ResourceKey<?> key) {
        add(BiomeModifications.create(key.location()), ModificationPhase.ADDITIONS, selector, context -> addStructure(context.getGenerationSettings(), key));
    }

    public static void addStructure(BiomeModificationContext.GenerationSettingsContext context, ResourceKey<?> key) {
        Object configured = WorldgenData1192.recordedValue(Registries.STRUCTURE, key.location());
        if (configured != null) structure(configured);
        else if (UNKNOWN.add(key.location())) LOG.warn("A biome modification names a structure the mod did not register in code; it is left out: {}", key.location());
    }

    /** {@code generationSettings.addBuiltInStructure(configuredStructure)}: the biome joins the structure's biomes, as a Forge 1.16 mod's addition does. */
    public static void addBuiltInStructure(BiomeModificationContext.GenerationSettingsContext context, ConfiguredStructureFeature1171<?> configured) {
        structure(configured);
    }

    private static void structure(Object configured) {
        ResourceLocation biome = BIOME.get();
        if (biome != null) Structures1171.addToBiome(biome, configured);
        else if (UNKNOWN.add(ResourceLocation.fromNamespaceAndPath("legacyconnector", "structure_outside_modifier"))) {
            LOG.warn("A structure was added to a biome outside a biome modification; it is left out");
        }
    }

    /** 1.16's structure removals from a biome: since 1.18 the structure holds its biomes, and nothing takes one out of another's here. */
    public static boolean removeStructure(BiomeModificationContext.GenerationSettingsContext context, ResourceKey<?> key) {
        return notRemoved(key.location());
    }

    public static boolean removeBuiltInStructure(BiomeModificationContext.GenerationSettingsContext context, ConfiguredStructureFeature1171<?> configured) {
        return notRemoved(ResourceLocation.fromNamespaceAndPath("legacyconnector", "removed_structure"));
    }

    private static boolean notRemoved(ResourceLocation what) {
        if (UNKNOWN.add(what)) LOG.warn("A biome modification removes a structure from a biome; the layer does not remove it: {}", what);
        return false;
    }

    @SuppressWarnings("unchecked")
    static ResourceKey<PlacedFeature> placedKey(ResourceKey<?> key) {
        return key.isFor(Registries.CONFIGURED_FEATURE) ? ResourceKey.create(Registries.PLACED_FEATURE, key.location()) : (ResourceKey<PlacedFeature>) key;
    }

    private static void left(ResourceKey<?> key, RuntimeException e) {
        if (UNKNOWN.add(key.location())) LOG.warn("A biome modification names a feature there is no placed feature of; it is left out: {}", key.location(), e);
    }
}
