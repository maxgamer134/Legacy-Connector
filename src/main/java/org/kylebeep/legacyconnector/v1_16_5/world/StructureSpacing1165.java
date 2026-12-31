package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.kylebeep.legacyconnector.mixin.ChunkGeneratorStructureStateAccess;
import org.kylebeep.legacyconnector.mixin.StructurePlacementAccess;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A 1.16 dimension's own grids for vanilla and mod structures. 1.16 spaced each structure by the grid its dimension's settings gave it (a mod's ocean
 * world with ocean ruins every 10 chunks, a mining dimension with mineshafts on a coarser grid); 1.21 spaces a vanilla structure set alike in every
 * dimension. The loader writes the grids that differ from 1.16's own beside the dimension ({@code data/<namespace>/legacyconnector/
 * structure_spacing_1165/<path>.json}, keyed by the 1.16 structure feature); when that dimension's chunk map makes its structure state, the
 * dimension's copy of each such set gets the grid, everything else of 1.21's placement kept (frequency, exclusion zone, spread type). A grid a 1.16 or
 * 1.17 mod's code gave a vanilla feature ({@link Structures1171#vanillaGrids}) goes the same way. The overworld and every other dimension without such
 * a file keep 1.21's sets, but for the village spacing a 1.7.10 or 1.12.2 mod sets ({@code LegacyVillageGrid}).
 */
public final class StructureSpacing1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    /** Folder of the grids in the dimension's namespace (the loader's {@code NoiseSettings1165.VANILLA_GRIDS_FOLDER}). */
    public static final String FOLDER = "legacyconnector/structure_spacing_1165";

    /** 1.16 structure feature -> the 1.21 structure set that places it (1.21 joined fortress and bastion into one set). */
    private static final Map<String, String> SETS = Map.ofEntries(
            Map.entry("minecraft:village", "minecraft:villages"), Map.entry("minecraft:desert_pyramid", "minecraft:desert_pyramids"),
            Map.entry("minecraft:igloo", "minecraft:igloos"), Map.entry("minecraft:jungle_pyramid", "minecraft:jungle_temples"),
            Map.entry("minecraft:swamp_hut", "minecraft:swamp_huts"), Map.entry("minecraft:pillager_outpost", "minecraft:pillager_outposts"),
            Map.entry("minecraft:monument", "minecraft:ocean_monuments"), Map.entry("minecraft:mansion", "minecraft:woodland_mansions"),
            Map.entry("minecraft:buried_treasure", "minecraft:buried_treasures"), Map.entry("minecraft:mineshaft", "minecraft:mineshafts"),
            Map.entry("minecraft:ruined_portal", "minecraft:ruined_portals"), Map.entry("minecraft:shipwreck", "minecraft:shipwrecks"),
            Map.entry("minecraft:ocean_ruin", "minecraft:ocean_ruins"), Map.entry("minecraft:fortress", "minecraft:nether_complexes"),
            Map.entry("minecraft:bastion_remnant", "minecraft:nether_complexes"), Map.entry("minecraft:nether_fossil", "minecraft:nether_fossils"),
            Map.entry("minecraft:endcity", "minecraft:end_cities"), Map.entry("minecraft:stronghold", "minecraft:strongholds"));

    private StructureSpacing1165() {}

    /** The 1.21 structure set that places a 1.16 vanilla structure feature ({@code minecraft:village}), or null. */
    static String setOf(String feature) {
        return SETS.get(feature);
    }

    /** Gives the level's structure state the grids its dimension's 1.16 settings gave vanilla structures (ChunkMapStructureSpacing1165Mixin). */
    public static void apply(ServerLevel level, ChunkGenerator generator, ChunkGeneratorStructureState state) {
        try {
            Map<String, JsonObject> bySet = grids(level.getServer() == null ? null : level.getServer().getResourceManager(), level.dimension());
            bySet = withCodeGrids(bySet, Structures1171.vanillaGrids(), gamesNoise(generator));
            if (level.dimension() == Level.OVERWORLD) bySet = withLegacyVillages(bySet, org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.asked());
            if (bySet.isEmpty()) return;
            List<Holder<StructureSet>> sets = apply(state.possibleStructureSets(), bySet, StructureSpacing1165::parts);
            if (sets == null) {
                // the sets placed here have these grids already, or (1.21.1 lists a set for a dimension only when one of its biomes may hold the
                // set's structures) none of them is placed here
                LOG.info("1.16 structure grids of {} change no structure set placed in it: {}", level.dimension().location(), bySet.keySet());
                return;
            }
            ((ChunkGeneratorStructureStateAccess) state).legacyconnector$setPossibleStructureSets(sets);
            LOG.info("1.16 structure grids of {}: {}", level.dimension().location(), bySet.keySet());
        } catch (RuntimeException | NoClassDefFoundError e) {
            LOG.warn("1.16 structure grids of {} left out: {}", level.dimension().location(), e.toString());
        }
    }

    /** The overworld's grids with the village spacing a 1.7.10 or 1.12.2 mod set; a 1.16 file's own wins. */
    static Map<String, JsonObject> withLegacyVillages(Map<String, JsonObject> bySet, org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid villages) {
        if (villages == null || bySet.containsKey("minecraft:villages")) return bySet;
        Map<String, JsonObject> out = new HashMap<>(bySet);
        out.put("minecraft:villages", villages.json());
        LOG.info("Villages stand {} chunks apart, at least {}, as a legacy mod set them", villages.distance(), villages.separation());
        return out;
    }

    /**
     * The grids with those mods' code gave vanilla features. One that {@code getConfig} answers holds in every dimension, over the dimension's own; one
     * written into the built-in noise settings holds where the game's own are used, and a file's own wins.
     */
    static Map<String, JsonObject> withCodeGrids(Map<String, JsonObject> bySet, Map<String, Structures1171.CodeGrid> code, boolean gamesNoise) {
        if (code.isEmpty()) return bySet;
        Map<String, JsonObject> out = new HashMap<>(bySet);
        code.forEach((feature, c) -> {
            String set = SETS.get(feature);
            if (set == null || !c.everywhere() && !gamesNoise) return;
            JsonObject grid = new JsonObject();
            grid.addProperty("spacing", c.grid().spacing());
            grid.addProperty("separation", c.grid().separation());
            grid.addProperty("salt", c.grid().salt());
            if (c.everywhere()) out.put(set, grid);
            else out.putIfAbsent(set, grid);
        });
        return out;
    }

    /**
     * Whether the generator uses the noise settings of the game's own dimensions. Not the amplified world's: 1.16.5 and 1.17.1 made these apart from
     * {@code BUILTIN_OVERWORLD}, the object mods write to (large biomes used the overworld's).
     */
    static boolean gamesNoise(ChunkGenerator generator) {
        return generator instanceof NoiseBasedChunkGenerator n && (n.stable(NoiseGeneratorSettings.OVERWORLD) || n.stable(NoiseGeneratorSettings.LARGE_BIOMES)
                || n.stable(NoiseGeneratorSettings.NETHER) || n.stable(NoiseGeneratorSettings.END));
    }

    /** The parts every structure placement has (protected in 1.21.1), kept when it gets a grid. */
    record Parts(net.minecraft.core.Vec3i locateOffset, StructurePlacement.FrequencyReductionMethod reduction, float frequency, int salt,
            Optional<StructurePlacement.ExclusionZone> exclusionZone) {}

    private static Parts parts(StructurePlacement placement) {
        StructurePlacementAccess a = (StructurePlacementAccess) placement;
        return new Parts(a.legacyconnector$locateOffset(), a.legacyconnector$frequencyReductionMethod(), a.legacyconnector$frequency(),
                a.legacyconnector$salt(), a.legacyconnector$exclusionZone());
    }

    /** A set with another grid under its own name and tags: other mods ask the sets of a dimension for their names. */
    private static final class Regridded extends Holder.Reference<StructureSet> {
        private final Holder<StructureSet> of;

        Regridded(Holder<StructureSet> of, StructureSet set) {
            super(Holder.Reference.Type.STAND_ALONE, new net.minecraft.core.HolderOwner<>() {}, of.unwrapKey().orElseThrow(), set);
            this.of = of;
        }

        @Override
        public boolean is(net.minecraft.tags.TagKey<StructureSet> tag) {
            return of.is(tag);
        }

        @Override
        public java.util.stream.Stream<net.minecraft.tags.TagKey<StructureSet>> tags() {
            return of.tags();
        }

        @Override
        public boolean canSerializeIn(net.minecraft.core.HolderOwner<StructureSet> owner) {
            return of.canSerializeIn(owner);
        }
    }

    /** The sets with the dimension's grids, by structure set id; null when none of them changes. */
    static List<Holder<StructureSet>> apply(List<Holder<StructureSet>> sets, Map<String, JsonObject> bySet,
            java.util.function.Function<StructurePlacement, Parts> parts) {
        Map<ResourceKey<StructureSet>, Holder<StructureSet>> regridded = new HashMap<>();
        for (Holder<StructureSet> h : sets) {
            JsonObject grid = gridOf(h, bySet);
            StructurePlacement p = grid == null ? null : placement(h.value().placement(), parts.apply(h.value().placement()), grid);
            if (p != null) regridded.put(h.unwrapKey().orElseThrow(), new Regridded(h, new StructureSet(h.value().structures(), p)));
        }
        if (regridded.isEmpty()) return null;
        List<Holder<StructureSet>> out = new ArrayList<>(sets.size());
        for (Holder<StructureSet> h : sets) {
            StructurePlacement p = keepingAway(h.value().placement(), parts, gridOf(h, bySet), regridded);
            out.add(p != null ? new Regridded(h, new StructureSet(h.value().structures(), p)) : h.unwrapKey().map(regridded::get).orElse(h));
        }
        return List.copyOf(out);
    }

    private static JsonObject gridOf(Holder<StructureSet> set, Map<String, JsonObject> bySet) {
        return set.unwrapKey().map(k -> bySet.get(k.location().toString())).orElse(null);
    }

    /**
     * The placement of a set that keeps away from one with another grid here (pillager outposts from villages): 1.16.5's outpost looked for villages on
     * the grid of the generator's settings, 1.21's exclusion zone names the registry's set. Null when it keeps away from none of them.
     */
    private static StructurePlacement keepingAway(StructurePlacement placement, java.util.function.Function<StructurePlacement, Parts> parts, JsonObject grid,
            Map<ResourceKey<StructureSet>, Holder<StructureSet>> regridded) {
        if (placement.getClass() != RandomSpreadStructurePlacement.class) return null;
        RandomSpreadStructurePlacement r = (RandomSpreadStructurePlacement) placement;
        Parts a = parts.apply(placement);
        StructurePlacement.ExclusionZone zone = a.exclusionZone().orElse(null);
        Holder<StructureSet> other = zone == null ? null : zone.otherSet().unwrapKey().map(regridded::get).orElse(null);
        if (other == null) return null;
        Parts here = new Parts(a.locateOffset(), a.reduction(), a.frequency(), a.salt(), Optional.of(new StructurePlacement.ExclusionZone(other, zone.chunkCount())));
        StructurePlacement p = grid == null ? null : placement(placement, here, grid);
        return p != null ? p : new RandomSpreadStructurePlacement(here.locateOffset(), here.reduction(), here.frequency(), here.salt(), here.exclusionZone(),
                r.spacing(), r.separation(), r.spreadType());
    }

    /** The dimension's grids, by the 1.21 structure set each stands for (empty when its settings keep 1.16's own). */
    static Map<String, JsonObject> grids(ResourceManager resources, ResourceKey<Level> dimension) {
        if (resources == null) return Map.of();
        ResourceLocation dim = dimension.location();
        Optional<Resource> file = resources.getResource(ResourceLocation.fromNamespaceAndPath(dim.getNamespace(), FOLDER + "/" + dim.getPath() + ".json"));
        if (file.isEmpty()) return Map.of();
        try (Reader r = file.get().openAsReader()) {
            return bySet(JsonParser.parseReader(r).getAsJsonObject());
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("1.16 structure grids of {} unreadable: {}", dim, e.toString());
            return Map.of();
        }
    }

    /** The grids of the file, keyed by structure set (the first grid of two features in one set). */
    static Map<String, JsonObject> bySet(JsonObject file) {
        Map<String, JsonObject> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : file.entrySet()) {
            // a mod structure's set has the structure's id (Structures1171, the loader's modStructureSets)
            String set = e.getKey().startsWith("minecraft:") ? SETS.get(e.getKey()) : e.getKey();
            if (set != null && e.getValue() instanceof JsonObject grid) out.putIfAbsent(set, grid);
        }
        return out;
    }

    /** The placement with the 1.16 grid, the rest of it kept; null when the grid is 1.21's already or does not fit the placement's kind. */
    static StructurePlacement placement(StructurePlacement placement, Parts a, JsonObject grid) {
        int salt = intOf(grid, "salt", a.salt());
        if (placement instanceof org.kylebeep.legacyconnector.v1_15_2.migrate.FeatureChunkPlacement1152) return null;   // the structure's own cells
        if (placement instanceof RandomSpreadStructurePlacement r && grid.has("spacing")) {
            int spacing = Math.max(1, intOf(grid, "spacing", r.spacing()));
            int separation = Math.max(0, Math.min(intOf(grid, "separation", r.separation()), spacing - 1));
            if (spacing == r.spacing() && separation == r.separation() && salt == a.salt()) return null;
            if (r instanceof org.kylebeep.legacyconnector.v1_17_1.world.structure.FeatureGridPlacement1171 own) return own.withGrid(spacing, separation, salt);
            return new RandomSpreadStructurePlacement(a.locateOffset(), a.reduction(),
                    a.frequency(), salt, a.exclusionZone(), spacing, separation, r.spreadType());
        }
        if (placement instanceof ConcentricRingsStructurePlacement c && grid.has("count")) {
            int distance = Math.max(0, intOf(grid, "distance", c.distance()));
            int spread = Math.max(0, intOf(grid, "spread", c.spread()));
            int count = Math.max(0, intOf(grid, "count", c.count()));
            if (distance == c.distance() && spread == c.spread() && count == c.count()) return null;
            return new ConcentricRingsStructurePlacement(a.locateOffset(), a.reduction(),
                    a.frequency(), a.salt(), a.exclusionZone(), distance, spread, count,
                    c.preferredBiomes());
        }
        return null;
    }

    private static int intOf(JsonObject o, String key, int fallback) {
        try {
            return o.has(key) ? o.get(key).getAsInt() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
