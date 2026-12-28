package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.kylebeep.legacyconnector.mixin.ChunkGeneratorStructureStateAccess;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A superflat world's 1.16 structure list. 1.16 built the flat biome with the configured structure ({@code FlatLevelGeneratorSettings.STRUCTURE_FEATURES},
 * {@link Structures1165#FLAT_STRUCTURES}) of each feature its settings listed ({@code flatSettings.structureSettings()}), and mods added their
 * structures to a superflat world's settings at world load. 1.18+ superflat worlds list structure sets ({@code structure_overrides}).
 *
 * <p>Each superflat settings object answers its own 1.16 settings ({@link #settings}): the features of the sets it lists (every feature when it lists
 * none, as 1.21.1 then places every set). After the mods' world load handlers ran ({@link #onLevelLoad}, lowest priority), the sets holding the configured
 * structure of each listed feature that {@code STRUCTURE_FEATURES} maps join that level's structure sets; such a structure is allowed in the flat biome
 * ({@link Structures1165#flatAllows}), as 1.16 added it to that biome.
 */
public final class FlatStructures1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final Map<FlatLevelGeneratorSettings, StructureSettings1171> SETTINGS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private FlatStructures1165() {}

    /** {@code flatSettings.structureSettings()}: this superflat world's 1.16 structure list, its grids from the shared settings. */
    public static StructureSettings1171 settings(FlatLevelGeneratorSettings flat) {
        if (flat == null) return Structures1171.settings((net.minecraft.world.level.chunk.ChunkGenerator) null);
        synchronized (SETTINGS) {
            return SETTINGS.computeIfAbsent(flat, f -> new StructureSettings1171(Optional.empty(),
                    listed(f.structureOverrides(), Structures1171.settings((net.minecraft.world.level.chunk.ChunkGenerator) null).structureConfig())));
        }
    }

    /** The grids of the features whose structures the listed sets hold (all of them when no set is listed). */
    static Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> listed(Optional<HolderSet<StructureSet>> overrides,
            Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> grids) {
        if (overrides.isEmpty()) return new HashMap<>(grids);
        Set<String> setNames = new java.util.HashSet<>();
        Set<Object> structures = new java.util.HashSet<>();
        for (Holder<StructureSet> set : overrides.get()) {
            set.unwrapKey().ifPresent(k -> setNames.add(k.identifier().toString()));
            for (StructureSet.StructureSelectionEntry e : set.value().structures()) structures.add(e.structure().value());
        }
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> out = new HashMap<>();
        grids.forEach((feature, grid) -> {
            String name = StructureFeature1171.STRUCTURES_REGISTRY.inverse().get(feature);
            String vanillaSet = name == null ? null : StructureSpacing1165.setOf(name.contains(":") ? name : "minecraft:" + name);
            boolean held = vanillaSet != null ? setNames.contains(vanillaSet)
                    : structures.stream().anyMatch(s -> s instanceof ConfiguredStructureFeature1171<?> c && c.feature == feature);
            if (held) out.put(feature, grid);
        });
        return out;
    }

    /** A superflat level, after the mods' world load handlers: the sets of the mapped structures its 1.16 settings list join its structure sets. */
    public static void onLevelLoad(ServerLevel level) {
        if (!(level.getChunkSource().getGenerator() instanceof FlatLevelSource flat) || Structures1165.FLAT_STRUCTURES.isEmpty()) return;
        StructureSettings1171 own = SETTINGS.get(flat.settings());
        if (own == null || own.structureConfig == null) return;   // no mod asked for this world's 1.16 settings
        try {
            ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
            List<Holder<StructureSet>> all = new ArrayList<>();
            level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).listElements().forEach(all::add);
            List<Holder<StructureSet>> sets = withFlatStructures(state.possibleStructureSets(), own.structureConfig.keySet(), Structures1165.FLAT_STRUCTURES, all);
            if (sets == null) return;
            int added = sets.size() - state.possibleStructureSets().size();
            List<Holder<StructureSet>> joined = new ArrayList<>(sets);
            joined.removeAll(state.possibleStructureSets());
            ChunkGeneratorStructureStateAccess access = (ChunkGeneratorStructureStateAccess) state;
            access.legacyconnector$setPossibleStructureSets(sets);
            // locating reads placements per structure, filled for the structures whose biomes the biome source has; 1.16's flat biome carried these
            synchronized (state) {
                addPlacements(access.legacyconnector$placementsForStructure(), joined, own.structureConfig.keySet(), Structures1165.FLAT_STRUCTURES);
            }
            LOG.info("1.16 superflat structures of {}: {} structure sets added", level.dimension().identifier(), added);
        } catch (RuntimeException e) {
            LOG.warn("1.16 superflat structures of {} left out: {}", level.dimension().identifier(), e.toString());
        }
    }

    /** The placement of each joined set under each mapped, listed structure it holds (once), so locating finds them as 1.16 found them. */
    static void addPlacements(Map<net.minecraft.world.level.levelgen.structure.Structure, List<net.minecraft.world.level.levelgen.structure.placement.StructurePlacement>> placements,
            List<Holder<StructureSet>> joined, Set<StructureFeature1171<?>> listed, Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> flatStructures) {
        for (Holder<StructureSet> set : joined) {
            for (StructureSet.StructureSelectionEntry e : set.value().structures()) {
                if (!(e.structure().value() instanceof ConfiguredStructureFeature1171<?> c) || !listed.contains(c.feature) || flatStructures.get(c.feature) == null) continue;
                List<net.minecraft.world.level.levelgen.structure.placement.StructurePlacement> of = placements.computeIfAbsent(c, k -> new ArrayList<>());
                if (!of.contains(set.value().placement())) of.add(set.value().placement());
            }
        }
    }

    /**
     * The level's sets with the sets holding the configured structure of each listed feature that the map holds; null when none is missing.
     */
    static List<Holder<StructureSet>> withFlatStructures(List<Holder<StructureSet>> current, Set<StructureFeature1171<?>> listed,
            Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> flatStructures, Iterable<Holder<StructureSet>> all) {
        // by feature: the registry holds the structure decoded from the layer's data pack, a copy of the mod's object (as Structures1165.flatAllows)
        Set<StructureFeature1171<?>> wanted = new java.util.HashSet<>();
        for (StructureFeature1171<?> feature : listed) {
            if (flatStructures.get(feature) != null) wanted.add(feature);
        }
        if (wanted.isEmpty()) return null;
        LinkedHashSet<Holder<StructureSet>> out = new LinkedHashSet<>(current);
        Set<StructureSet> present = new java.util.HashSet<>();
        for (Holder<StructureSet> h : current) present.add(h.value());
        for (Holder<StructureSet> set : all) {
            if (present.contains(set.value())) continue;
            for (StructureSet.StructureSelectionEntry e : set.value().structures()) {
                if (e.structure().value() instanceof ConfiguredStructureFeature1171<?> c && wanted.contains(c.feature)) {
                    out.add(set);
                    break;
                }
            }
        }
        return out.size() == current.size() ? null : List.copyOf(out);
    }
}
