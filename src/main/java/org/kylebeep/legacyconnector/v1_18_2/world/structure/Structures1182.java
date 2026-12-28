package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/** Calls of a 1.18.2 jar on structure classes whose shape changed with the 1.19 structure rework (forward stage B, {@code mc-calls.tsv}). */
public final class Structures1182 {
    private Structures1182() {}

    private static volatile IForgeRegistry<?> structureFeatures;

    /** The view of each structure type that is no 1.18.2 structure feature (vanilla's, a native mod's): one per type, made on first use. */
    private static final Map<StructureType<?>, VanillaStructureFeature1182> VIEWS = Collections.synchronizedMap(new IdentityHashMap<>());

    /** How {@link #structureFeatures} sees the structure type registry: a 1.18.2 feature as itself, any other type as its view. */
    private static final ForgeRegistryWrapper.View VIEW = new ForgeRegistryWrapper.View() {
        @Override
        public Object legacy(Object raw) {
            return raw instanceof StructureType<?> type ? feature(type) : null;
        }

        @Override
        public Object raw(Object legacy) {
            return legacy instanceof VanillaStructureFeature1182 view ? view.type() : legacy;
        }
    };

    /**
     * Forge 1.18.2's {@code ForgeRegistries.STRUCTURE_FEATURES}: the structure type registry, where 1.18.2's structure features go. A mod listing it casts
     * each entry to {@code StructureFeature} (ATM7 run 71: Structures Compass's command), so 1.21.1's own types are listed as their views
     * ({@link #feature}), under their own ids, as 1.18.2 listed vanilla's structure features next to the mods' ones.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry structureFeatures() {
        IForgeRegistry<?> r = structureFeatures;
        if (r == null) {
            synchronized (Structures1182.class) {
                if (structureFeatures == null) structureFeatures = new ForgeRegistryWrapper(BuiltInRegistries.STRUCTURE_TYPE, VIEW);
                r = structureFeatures;
            }
        }
        return r;
    }

    /** The 1.18.2 structure feature a structure type is: a 1.18.2 feature itself, any other type its view (the same object every time); null for null. */
    public static StructureFeature1182<?> feature(StructureType<?> type) {
        if (type == null) return null;
        if (type instanceof StructureFeature1182<?> own) return own;
        return VIEWS.computeIfAbsent(type, VanillaStructureFeature1182::new);
    }

    /**
     * {@code ((ConfiguredStructureFeature) structure).feature} of 1.18.2 code (loader {@code StructureFeatureRead1182Pass}): a 1.18.2 structure's own
     * feature, any other structure's type as a 1.18.2 feature ({@link #feature}); null for null.
     */
    public static StructureFeature1182<?> featureOf(net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (structure == null) return null;
        if (structure instanceof ConfiguredStructureFeature1182<?> own) return own.feature;
        return feature(structure.type());
    }

    /**
     * {@code StructureFeatureManager.startsForFeature(sectionPos, predicate)} (1.18.2): 1.19 named it {@code startsForStructure} and keyed it by the chunk.
     * The predicate was written for 1.18.2 configured features, so its translated form casts to {@link ConfiguredStructureFeature1182}: a structure that
     * is no such feature (vanilla's, a native mod's) is asked too, and counts as not matching where the predicate cannot take it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.List<net.minecraft.world.level.levelgen.structure.StructureStart> startsForFeature(net.minecraft.world.level.StructureManager manager,
            net.minecraft.core.SectionPos section, java.util.function.Predicate predicate) {
        java.util.function.Predicate<net.minecraft.world.level.levelgen.structure.Structure> p = structure -> {
            try {
                return predicate.test(structure);
            } catch (ClassCastException e) {
                return false;
            }
        };
        return manager.startsForStructure(section.chunk(), p);
    }

    /**
     * {@code ChunkGenerator.allConfigurations(registry, feature)} (1.18.2): the configured structures of a feature in the registry of configured
     * structures (since 1.19 the registry of {@code Structure}s, which the stand-in is). The caller's code is typed for {@link ConfiguredStructureFeature1182}
     * (a lambda over the stream casts to it), so for a view of a vanilla feature only the 1.18.2 structures of its type are given: 1.21.1's own structures
     * of that type are no 1.18.2 configured features (noted once as degraded when there are some).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.stream.Stream allConfigurations(net.minecraft.core.Registry registry, StructureFeature1182<?> feature) {
        java.util.stream.Stream<Object> all = ((net.minecraft.core.Registry<Object>) registry).stream();
        return configurationsOf(all, feature);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static java.util.stream.Stream configurationsOf(java.util.stream.Stream<?> structures, StructureFeature1182<?> feature) {
        if (feature instanceof VanillaStructureFeature1182 vanilla) {
            return structures.filter(s -> {
                if (!(s instanceof net.minecraft.world.level.levelgen.structure.Structure structure) || structure.type() != vanilla.type()) return false;
                if (s instanceof ConfiguredStructureFeature1182) return true;
                org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.OTHER,
                        "legacyconnector", "1.18.2 allConfigurations of a vanilla feature",
                        () -> "A mod listed the configured structures of 1.18.2's " + vanilla.getRegistryName() + " feature; 1.21.1's own "
                                + vanilla.getRegistryName() + " structures are no 1.18.2 configured features and are left out");
                return false;
            });
        }
        return structures.filter(s -> s instanceof ConfiguredStructureFeature1182<?> c && c.feature == feature);
    }

    /** Registers 1.18.2's vanilla jigsaw features as structure types of the layer (their structures are written as data with these type ids). */
    public static void install(net.neoforged.bus.api.IEventBus layerBus) {
        layerBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE, helper -> {
            helper.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector", "village_1182"), StructureFeature1182.VILLAGE);
            helper.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector", "pillager_outpost_1182"), StructureFeature1182.PILLAGER_OUTPOST);
            helper.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector", "bastion_remnant_1182"), StructureFeature1182.BASTION_REMNANT);
        }));
    }

    /** {@code new StructureStart(feature, chunk, references, pieces)}. */
    public static StructureStart newStart(ConfiguredStructureFeature1182<?> feature, ChunkPos chunk, int references, PiecesContainer pieces) {
        return new StructureStart(feature, chunk, references, pieces);
    }

    /** {@code StructureStart.getFeature()} and its field {@code feature}: the 1.18.2 configured structure of the start, any other structure as its view. */
    public static ConfiguredStructureFeature1182<?> getFeature(StructureStart start) {
        return configured(start.getStructure());
    }

    /** {@code StructureFeatureManager.getStructureAt(pos, configured)}: a view of a structure that is no 1.18.2 one asks for that structure. */
    public static StructureStart getStructureAt(net.minecraft.world.level.StructureManager manager, net.minecraft.core.BlockPos pos,
            ConfiguredStructureFeature1182<?> feature) {
        return manager.getStructureAt(pos, feature instanceof StructureView1182 view ? view.structure() : feature);
    }

    private static final Map<net.minecraft.world.level.levelgen.structure.Structure, StructureView1182> STRUCTURE_VIEWS =
            new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();

    /** A structure as a 1.18.2 configured one: itself, or its view (the same object while something holds it); null for null. */
    public static ConfiguredStructureFeature1182<?> configured(net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (structure == null) return null;
        if (structure instanceof ConfiguredStructureFeature1182<?> own) return own;
        return STRUCTURE_VIEWS.computeIfAbsent(structure, StructureView1182::new);
    }

    /**
     * 1.18.2 code's cast {@code (ConfiguredStructureFeature) value} (loader {@code StructureFeatureRead1182Pass.viewCasts}): every structure of the
     * registry was one in 1.18.2; a structure of 1.21.1 answers as its view. Anything else fails as the cast did.
     */
    public static ConfiguredStructureFeature1182<?> cast(Object value) {
        if (value instanceof net.minecraft.world.level.levelgen.structure.Structure structure) return configured(structure);
        return (ConfiguredStructureFeature1182<?>) value;
    }

    /** A read of 1.18.2's field {@code ConfiguredStructureFeature.spawnOverrides}: a view answers with what its structure has now. */
    public static Map<net.minecraft.world.entity.MobCategory, net.minecraft.world.level.levelgen.structure.StructureSpawnOverride> spawnOverrides(
            ConfiguredStructureFeature1182<?> structure) {
        return structure instanceof StructureView1182 view ? view.structure().getModifiedStructureSettings().spawnOverrides() : structure.spawnOverrides;
    }

    /**
     * A write of 1.18.2's field {@code ConfiguredStructureFeature.spawnOverrides}, how a mod added its mobs to a structure (Alex's Mobs' mimicubes in end
     * cities): of a view, the write goes to the settings NeoForge reads its structure's spawns from, the modified ones once structure modifiers ran and
     * the original ones before (they are the base the modifiers then start from).
     */
    public static void setSpawnOverrides(ConfiguredStructureFeature1182<?> structure,
            Map<net.minecraft.world.entity.MobCategory, net.minecraft.world.level.levelgen.structure.StructureSpawnOverride> overrides) {
        structure.spawnOverrides = overrides;
        if (!(structure instanceof StructureView1182 view)) return;
        var info = view.structure().modifiableStructureInfo();
        var old = info.get().structureSettings();
        var changed = new net.neoforged.neoforge.common.world.ModifiableStructureInfo.StructureInfo(
                new net.minecraft.world.level.levelgen.structure.Structure.StructureSettings(old.biomes(), overrides, old.step(), old.terrainAdaptation()));
        try {
            var field = net.neoforged.neoforge.common.world.ModifiableStructureInfo.class.getDeclaredField(
                    info.getModifiedStructureInfo() == null ? "originalStructureInfo" : "modifiedStructureInfo");
            field.setAccessible(true);
            field.set(info, changed);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Could not set the mob spawns a 1.18.2 mod gave the structure {}", view.structure(), e);
        }
    }

    /** 1.18.2 code's {@code registry.getKey(value)}: the view of a structure has the structure's id. */
    public static net.minecraft.resources.Identifier registryKey(net.minecraft.core.Registry<Object> registry, Object value) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.registryKey(registry, value instanceof StructureView1182 view ? view.structure() : value);
    }

    /** 1.18.2 code's {@code registry.getResourceKey(value)}, likewise. */
    public static java.util.Optional<net.minecraft.resources.ResourceKey<Object>> registryResourceKey(net.minecraft.core.Registry<Object> registry, Object value) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.registryResourceKey(registry, value instanceof StructureView1182 view ? view.structure() : value);
    }

    /**
     * 1.18.2's {@code StructureFeatures.register(key, structure)}: the structure goes into the built-in structure registry, the way 1.18.2's
     * {@code BuiltinRegistries.register} put it there.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.Holder<ConfiguredStructureFeature1182<?>> register(net.minecraft.resources.ResourceKey key,
            ConfiguredStructureFeature1182 structure) {
        net.minecraft.core.Registry registry = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("STRUCTURES");
        return (net.minecraft.core.Holder) org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.register(registry, key, structure);
    }

    private static final Map<net.minecraft.world.level.levelgen.structure.Structure, net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration>
            FOREIGN_CONFIGS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The configuration of a structure that is no 1.18.2 one: its own, equal to no other (1.18.2's vanilla structures had configurations no mod made). */
    private static final class ForeignConfiguration implements net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration {
    }

    /**
     * {@code ((ConfiguredStructureFeature) structure).config} (StructureFeatureRead1182Pass): a 1.18.2 structure's configuration; any other structure
     * (vanilla's, a native mod's) has one of its own that matches no mod's, where the cast threw.
     */
    public static net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration configOf(
            net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (structure instanceof ConfiguredStructureFeature1182<?> legacy) return legacy.config;
        return FOREIGN_CONFIGS.computeIfAbsent(structure, s -> new ForeignConfiguration());
    }

    /** {@code configuredStructureFeature.biomes} (1.18.2's field; 1.19's {@code Structure.biomes()}): the biomes of any structure, the stand-in or not. */
    public static net.minecraft.core.HolderSet<net.minecraft.world.level.biome.Biome> biomesOf(net.minecraft.world.level.levelgen.structure.Structure structure) {
        return structure.biomes();
    }
}
