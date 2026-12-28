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
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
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
    private static final Set<Identifier> UNKNOWN = ConcurrentHashMap.newKeySet();

    /** {@code BiomeModifications.addFeature(selector, step, configuredFeatureKey)}. */
    public static void addFeature(Predicate<BiomeSelectionContext> selector, GenerationStep.Decoration step, ResourceKey<?> key) {
        BiomeModifications.create(key.identifier()).add(ModificationPhase.ADDITIONS, selector,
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

    /** The biome whose modifiers run on this thread ({@link #add}): since 1.16 a structure lists its biomes, and the context does not name its biome. */
    private static final ThreadLocal<Identifier> BIOME = new ThreadLocal<>();

    /** {@code BiomeModification.add(phase, selector, modifier)}, with the biome noted for the structure calls of the modifier. */
    public static BiomeModification add(BiomeModification modification, ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            Consumer<BiomeModificationContext> modifier) {
        return add(modification, phase, selector, (BiomeSelectionContext selection, BiomeModificationContext context) -> modifier.accept(context));
    }

    public static BiomeModification add(BiomeModification modification, ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            BiConsumer<BiomeSelectionContext, BiomeModificationContext> modifier) {
        return modification.add(phase, selector, (BiomeSelectionContext selection, BiomeModificationContext context) -> {
            BIOME.set(selection.getBiomeKey().identifier());
            try {
                modifier.accept(selection, context);
            } finally {
                BIOME.remove();
            }
        });
    }

    /** {@code BiomeModifications.addStructure(selector, configuredStructureKey)}. */
    public static void addStructure(Predicate<BiomeSelectionContext> selector, ResourceKey<?> key) {
        add(BiomeModifications.create(key.identifier()), ModificationPhase.ADDITIONS, selector, context -> addStructure(context.getGenerationSettings(), key));
    }

    public static void addStructure(BiomeModificationContext.GenerationSettingsContext context, ResourceKey<?> key) {
        Object configured = WorldgenData1192.recordedValue(Registries.STRUCTURE, key.identifier());
        if (configured != null) structure(configured);
        else if (UNKNOWN.add(key.identifier())) LOG.warn("A biome modification names a structure the mod did not register in code; it is left out: {}", key.identifier());
    }

    /** {@code generationSettings.addBuiltInStructure(configuredStructure)}: the biome joins the structure's biomes, as a Forge 1.16 mod's addition does. */
    public static void addBuiltInStructure(BiomeModificationContext.GenerationSettingsContext context, ConfiguredStructureFeature1171<?> configured) {
        structure(configured);
    }

    private static void structure(Object configured) {
        Identifier biome = BIOME.get();
        if (biome != null) Structures1171.addToBiome(biome, configured);
        else if (UNKNOWN.add(Identifier.fromNamespaceAndPath("legacyconnector", "structure_outside_modifier"))) {
            LOG.warn("A structure was added to a biome outside a biome modification; it is left out");
        }
    }

    /** 1.16's structure removals from a biome: since 1.18 the structure holds its biomes, and nothing takes one out of another's here. */
    public static boolean removeStructure(BiomeModificationContext.GenerationSettingsContext context, ResourceKey<?> key) {
        return notRemoved(key.identifier());
    }

    public static boolean removeBuiltInStructure(BiomeModificationContext.GenerationSettingsContext context, ConfiguredStructureFeature1171<?> configured) {
        return notRemoved(Identifier.fromNamespaceAndPath("legacyconnector", "removed_structure"));
    }

    private static boolean notRemoved(Identifier what) {
        if (UNKNOWN.add(what)) LOG.warn("A biome modification removes a structure from a biome; the layer does not remove it: {}", what);
        return false;
    }

    @SuppressWarnings("unchecked")
    static ResourceKey<PlacedFeature> placedKey(ResourceKey<?> key) {
        return key.isFor(Registries.CONFIGURED_FEATURE) ? ResourceKey.create(Registries.PLACED_FEATURE, key.identifier()) : (ResourceKey<PlacedFeature>) key;
    }

    private static void left(ResourceKey<?> key, RuntimeException e) {
        if (UNKNOWN.add(key.identifier())) LOG.warn("A biome modification names a feature there is no placed feature of; it is left out: {}", key.identifier(), e);
    }
}
