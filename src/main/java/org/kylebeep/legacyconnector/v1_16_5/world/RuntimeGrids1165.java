package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.kylebeep.legacyconnector.mixin.ChunkGeneratorStructureStateAccess;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The spacing a 1.16 or 1.17 mod gives structures while a world loads: its {@code WorldEvent.Load} handler writes into
 * {@code generator.getSettings().structureConfig()} (the usual way to add a structure, or to space it as the world's server config says).
 * 1.16.5 placed by that map, so a level's structure sets are redone from what was written, after the mods' handlers ran and before any chunk:
 * another grid for a set, no set for a vanilla structure taken out, and a set for a structure that had no grid before. A mod structure taken out
 * needs nothing here ({@link Structures1171#places}).
 */
public final class RuntimeGrids1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private RuntimeGrids1165() {}

    public static void onLevelLoad(ServerLevel level) {
        try {
            Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> written = Structures1171.written(level.getChunkSource().getGenerator());
            if (written.isEmpty()) return;
            ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
            List<Holder<StructureSet>> before = state.possibleStructureSets();
            List<Holder<StructureSet>> sets = new ArrayList<>(changed(before, written, RuntimeGrids1165::features, StructureSpacing1165::parts));
            sets.addAll(missing(level, written));
            if (sets.equals(before)) return;
            ChunkGeneratorStructureStateAccess access = (ChunkGeneratorStructureStateAccess) state;
            access.legacyconnector$setPossibleStructureSets(List.copyOf(sets));
            synchronized (state) {
                replacePlacements(access.legacyconnector$placementsForStructure(), before, sets);
            }
            LOG.info("1.16 structure settings written while {} loaded: {} grids taken", level.dimension().location(), written.size());
        } catch (RuntimeException | NoClassDefFoundError e) {
            LOG.warn("1.16 structure settings written while {} loaded are left out: {}", level.dimension().location(), e.toString());
        }
    }

    /** The 1.16 features a structure set places: the vanilla ones of a vanilla set, else those of its 1.16 structures. */
    static List<StructureFeature1171<?>> features(Holder<StructureSet> set) {
        String id = set.unwrapKey().map(k -> k.location().toString()).orElse("");
        List<StructureFeature1171<?>> out = new ArrayList<>();
        StructureFeature1171.STRUCTURES_REGISTRY.forEach((name, feature) -> {
            if (id.equals(StructureSpacing1165.setOf(name.contains(":") ? name : "minecraft:" + name))) out.add(feature);
        });
        if (!out.isEmpty()) return out;
        for (StructureSet.StructureSelectionEntry e : set.value().structures()) {
            if (e.structure().value() instanceof ConfiguredStructureFeature1171<?> c && !out.contains(c.feature)) out.add((StructureFeature1171<?>) c.feature);
        }
        return out;
    }

    /**
     * The sets with the written grids. A vanilla set all of whose features were taken out is left out (a mod's own structure is kept from starting by
     * {@link Structures1171#places} alone, so its set stays).
     */
    static List<Holder<StructureSet>> changed(List<Holder<StructureSet>> sets, Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> written,
            Function<Holder<StructureSet>, List<StructureFeature1171<?>>> featuresOf, Function<StructurePlacement, StructureSpacing1165.Parts> parts) {
        Map<String, JsonObject> bySet = new HashMap<>();
        List<Holder<StructureSet>> kept = new ArrayList<>(sets.size());
        for (Holder<StructureSet> set : sets) {
            List<StructureFeature1171<?>> features = featuresOf.apply(set);
            String id = set.unwrapKey().map(k -> k.location().toString()).orElse(null);
            if (id != null && id.startsWith("minecraft:") && !features.isEmpty()
                    && features.stream().allMatch(f -> written.containsKey(f) && written.get(f) == null)) {
                continue;
            }
            kept.add(set);
            if (id == null) continue;
            for (StructureFeature1171<?> f : features) {
                StructureFeatureConfiguration1171 grid = written.get(f);
                if (grid == null) continue;
                JsonObject json = new JsonObject();
                json.addProperty("spacing", grid.spacing());
                json.addProperty("separation", grid.separation());
                json.addProperty("salt", grid.salt());
                bySet.putIfAbsent(id, json);
            }
        }
        List<Holder<StructureSet>> regridded = bySet.isEmpty() ? null : StructureSpacing1165.apply(kept, bySet, parts);
        return regridded != null ? regridded : kept;
    }

    /** A set for each written feature whose structures no set of the registry holds: they had no grid when the data pack was made. */
    private static List<Holder<StructureSet>> missing(ServerLevel level, Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> written) {
        java.util.Set<Structure> placed = new java.util.HashSet<>();
        level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).forEach(s -> s.structures().forEach(e -> placed.add(e.structure().value())));
        List<Holder<StructureSet>> out = new ArrayList<>();
        level.registryAccess().registryOrThrow(Registries.STRUCTURE).holders().forEach(holder -> {
            if (placed.contains(holder.value()) || !(holder.value() instanceof ConfiguredStructureFeature1171<?> c)) return;
            StructureFeatureConfiguration1171 grid = written.get(c.feature);
            if (grid != null) out.add(ownSet(holder, grid));
        });
        return out;
    }

    /** A structure's own set on a grid, named as the sets the data pack has (after the structure). */
    static Holder<StructureSet> ownSet(Holder.Reference<Structure> structure, StructureFeatureConfiguration1171 grid) {
        int spacing = Math.max(1, grid.spacing());
        StructurePlacement placement = new RandomSpreadStructurePlacement(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
                grid.salt(), Optional.empty(), spacing, Math.max(0, Math.min(grid.separation(), spacing - 1)), RandomSpreadType.LINEAR);
        ResourceKey<StructureSet> key = ResourceKey.create(Registries.STRUCTURE_SET, structure.key().location());
        return new Made(key, new StructureSet(List.of(StructureSet.entry(structure)), placement));
    }

    private static final class Made extends Holder.Reference<StructureSet> {
        Made(ResourceKey<StructureSet> key, StructureSet set) {
            super(Holder.Reference.Type.STAND_ALONE, new net.minecraft.core.HolderOwner<>() {}, key, set);
        }
    }

    /** The placements locating reads, moved to the new sets' (those of a set that is gone are dropped). */
    static void replacePlacements(Map<Structure, List<StructurePlacement>> placements, List<Holder<StructureSet>> before, List<Holder<StructureSet>> after) {
        Map<String, Holder<StructureSet>> now = new LinkedHashMap<>();
        for (Holder<StructureSet> set : after) set.unwrapKey().ifPresent(k -> now.put(k.location().toString(), set));
        Map<String, Holder<StructureSet>> old = new HashMap<>();
        for (Holder<StructureSet> set : before) set.unwrapKey().ifPresent(k -> old.put(k.location().toString(), set));
        Map<StructurePlacement, StructurePlacement> replaced = new IdentityHashMap<>();
        old.forEach((id, set) -> {
            Holder<StructureSet> next = now.get(id);
            if (next == null || next.value().placement() != set.value().placement()) {
                replaced.put(set.value().placement(), next == null ? null : next.value().placement());
            }
        });
        placements.values().forEach(list -> {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (!replaced.containsKey(list.get(i))) continue;
                StructurePlacement next = replaced.get(list.get(i));
                if (next == null) list.remove(i);
                else list.set(i, next);
            }
        });
        placements.values().removeIf(List::isEmpty);
        now.forEach((id, set) -> {
            if (old.containsKey(id)) return;
            for (StructureSet.StructureSelectionEntry e : set.value().structures()) {
                placements.computeIfAbsent(e.structure().value(), k -> new ArrayList<>()).add(set.value().placement());
            }
        });
    }
}
