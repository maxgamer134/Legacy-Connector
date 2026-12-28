package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.kylebeep.legacyconnector.mixin.BiomeSourcePossibleBiomesAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The biomes a legacy mod puts inside, around and along others: hills, clearings, lakes, edges, beaches, rivers and ocean islands. Up to 1.17 the
 * overworld was a stack of layers that turned the pixels of a finished map into such variants, and mods hooked those layers.
 *
 * <p>This runs after the biome of a place is chosen, whoever chose it (the world's source, {@link OwnBiomePlacement}, or TerraBlender's regions),
 * because a variant depends on that biome and on what lies beside it. What the layers answer comes from a {@link Source}. The terrain of 1.21 follows the
 * climate and not the biome, so each kind takes the ground that fits it: raised variants the hilly ground of their biome, the others patches of the size a
 * pixel of the hills layer had, beaches and rivers the places where the world has them, islands out in an ocean the ground of mushroom fields.
 */
public final class BiomeVariants {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");

    /** A pixel of 1.16's hills layer: four more zooms down to a cell of 4 blocks. */
    static final int PATCH = 16;
    /** A pixel of 1.16's shore layer: two more zooms, so 16 blocks. */
    static final int BESIDE = 4;
    /** From this chance on a variant is the whole inside of its biome, so it only takes the hilly ground: else nothing of the biome would be left. */
    static final double ALWAYS = 0.9;
    /** The weight of an island biome against {@link BiomePlacement#ANALOG_WEIGHT} for mushroom fields: Forge's default for a biome entry. */
    static final int ISLAND_WEIGHT = 10;

    /**
     * @param chance how often the layer made a pixel inside the biome into this one
     * @param raised whether it stands higher than the biome it is a variant of
     */
    public record Variant(ResourceKey<Biome> biome, double chance, boolean raised) {}

    /** What the layers of an old version answer, with the hooks of its mods. Every answer that is the same without hooks is left out. */
    public interface Source {
        /** Whether a mod hooks the layers at all. */
        boolean hooked();

        /** What a pixel inside {@code biome} may become. */
        List<Variant> inside(ResourceKey<Biome> biome);

        /** What a pixel of {@code biome} becomes between these neighbours. */
        List<Variant> beside(ResourceKey<Biome> biome, ResourceKey<Biome> north, ResourceKey<Biome> east, ResourceKey<Biome> south, ResourceKey<Biome> west);

        /** Whether an ocean covers the biome in the old version, by its depth there: an island biome of the ocean category is land. */
        boolean submerged(ResourceKey<Biome> biome);

        /** What a river through {@code biome} is. */
        List<Variant> river(ResourceKey<Biome> biome);
    }

    private static volatile Source source;
    private static volatile Placement placement;

    private BiomeVariants() {}

    /** Adds what the layers of a version answer; several (Forge 1.16's layer hooks, Fabric API's lists) answer together. */
    public static synchronized void setSource(Source s) {
        source = source == null || source == s ? s : new Both(source, s);
    }

    /** Two sources as one: each place gets what either makes of it. */
    record Both(Source first, Source second) implements Source {
        @Override
        public boolean hooked() {
            boolean a = first.hooked(), b = second.hooked(); // both asked: a source reads its lists again here
            return a || b;
        }

        @Override
        public List<Variant> inside(ResourceKey<Biome> biome) {
            return join(first.inside(biome), second.inside(biome));
        }

        @Override
        public List<Variant> beside(ResourceKey<Biome> biome, ResourceKey<Biome> north, ResourceKey<Biome> east, ResourceKey<Biome> south,
                ResourceKey<Biome> west) {
            return join(first.beside(biome, north, east, south, west), second.beside(biome, north, east, south, west));
        }

        @Override
        public boolean submerged(ResourceKey<Biome> biome) {
            return first.submerged(biome) || second.submerged(biome);
        }

        @Override
        public List<Variant> river(ResourceKey<Biome> biome) {
            return join(first.river(biome), second.river(biome));
        }

        private static List<Variant> join(List<Variant> a, List<Variant> b) {
            if (a.isEmpty()) return b;
            if (b.isEmpty()) return a;
            List<Variant> out = new ArrayList<>(a);
            out.addAll(b);
            return out;
        }
    }

    /** What is known of one biome. {@code islands}: land that an ocean biome may become. */
    record Known(List<Variant> inside, List<Variant> islands, boolean shore, boolean edge, List<Variant> river) {
        boolean nothing() {
            return inside.isEmpty() && islands.isEmpty() && !shore && !edge && river.isEmpty();
        }
    }

    /** The biome of a place by climate before variants; the climate need not be the place's own. */
    interface Land {
        ResourceKey<Biome> at(Climate.TargetPoint climate, int x, int z);
    }

    /** The rules without a world, so they can be tested. */
    static final class Rules {
        final Source source;
        final Map<ResourceKey<Biome>, Known> known = new HashMap<>();
        final Set<ResourceKey<Biome>> all = new LinkedHashSet<>();
        final BiomeAreas patches;
        final BiomeAreas areas;
        final boolean shores;
        final boolean rivers;
        final boolean islands;
        private final Set<ResourceKey<Biome>> oceans;

        /**
         * @param parents the biomes the world places
         * @param oceans those of {@code parents} and of the variants that are oceans
         * @param exists whether the world has a biome
         */
        Rules(Source source, Set<ResourceKey<Biome>> parents, java.util.function.Predicate<ResourceKey<Biome>> oceans,
                java.util.function.Predicate<ResourceKey<Biome>> exists, long seed) {
            this.source = source;
            this.patches = new BiomeAreas(seed ^ 0x5DEECE66DL, PATCH);
            this.areas = new BiomeAreas(seed);
            Set<ResourceKey<Biome>> land = new LinkedHashSet<>();
            Set<ResourceKey<Biome>> water = new LinkedHashSet<>();
            Map<ResourceKey<Biome>, List<Variant>> inside = new HashMap<>();
            for (ResourceKey<Biome> parent : parents) {
                List<Variant> variants = existing(source.inside(parent), exists);
                inside.put(parent, variants);
                (oceans.test(parent) ? water : land).add(parent);
                for (Variant v : variants) (oceans.test(v.biome) ? water : land).add(v.biome);
            }
            this.oceans = water;
            boolean anyShore = false, anyRiver = false, anyIsland = false;
            List<ResourceKey<Biome>> biomes = new ArrayList<>(land);
            biomes.addAll(water);
            for (ResourceKey<Biome> biome : biomes) {
                boolean ocean = water.contains(biome);
                List<Variant> own = inside.getOrDefault(biome, List.of());
                List<Variant> islands = ocean ? own.stream().filter(v -> !water.contains(v.biome)).toList() : List.of();
                if (ocean) own = own.stream().filter(v -> water.contains(v.biome)).toList();
                List<Variant> shore = ocean ? List.of() : existing(source.beside(biome, Biomes.OCEAN, biome, biome, biome), exists);
                boolean edge = false;
                if (!ocean) {
                    for (ResourceKey<Biome> other : land) {
                        if (other.equals(biome)) continue;
                        List<Variant> answer = existing(source.beside(biome, other, biome, biome, biome), exists);
                        edge |= !answer.isEmpty();
                        for (Variant v : answer) all.add(v.biome);
                    }
                }
                List<Variant> river = ocean ? List.of() : existing(source.river(biome), exists);
                for (List<Variant> list : List.of(own, islands, shore, river)) for (Variant v : list) all.add(v.biome);
                Known k = new Known(own, islands, !shore.isEmpty(), edge, river);
                if (!k.nothing()) known.put(biome, k);
                anyShore |= k.shore;
                anyRiver |= !river.isEmpty();
                anyIsland |= !islands.isEmpty();
            }
            this.shores = anyShore;
            this.rivers = anyRiver;
            this.islands = anyIsland;
        }

        private static List<Variant> existing(List<Variant> list, java.util.function.Predicate<ResourceKey<Biome>> exists) {
            for (Variant v : list) if (!exists.test(v.biome)) return list.stream().filter(e -> exists.test(e.biome)).toList();
            return list;
        }

        /** Whether a place with this biome can get another one. */
        boolean concerns(ResourceKey<Biome> own, Kind kind) {
            return switch (kind) {
                case SHORE -> shores;
                case RIVER -> rivers;
                case ISLAND -> islands || known.containsKey(own);
                case LAND -> known.containsKey(own);
            };
        }

        ResourceKey<Biome> at(ResourceKey<Biome> own, Kind kind, Climate.TargetPoint climate, int x, int z, Land land, Climates climates) {
            switch (kind) {
                case SHORE, RIVER -> {
                    ResourceKey<Biome> behind = inside(land.at(inland(climate), x, z), climate.erosion(), x, z);
                    if (oceans.contains(behind)) return own;
                    Known k = known.get(behind);
                    if (k == null || (kind == Kind.SHORE ? !k.shore : k.river.isEmpty())) return own;
                    ResourceKey<Biome> made = pick(kind == Kind.SHORE ? source.beside(behind, Biomes.OCEAN, behind, behind, behind) : k.river, x, z);
                    return made == null ? own : made;
                }
                case ISLAND -> {
                    ResourceKey<Biome> ocean = land.at(withContinentalness(climate, OCEAN), x, z);
                    Known k = known.get(ocean);
                    if (k != null && !k.islands.isEmpty()) own = island(own, k.islands, areas.at(x, z));
                }
                case LAND -> { }
            }
            ResourceKey<Biome> biome = inside(own, climate.erosion(), x, z);
            Known k = known.get(biome);
            if (k == null || !k.shore && !k.edge) return biome;
            ResourceKey<Biome> made = pick(source.beside(biome, neighbour(biome, x, z - BESIDE, land, climates), neighbour(biome, x + BESIDE, z, land, climates),
                    neighbour(biome, x, z + BESIDE, land, climates), neighbour(biome, x - BESIDE, z, land, climates)), x, z);
            return made == null ? biome : made;
        }

        /** What stands beside {@code biome} there: a beach, a river or a cave counts as the biome itself, as it is no pixel of the layer the hooks saw. */
        private ResourceKey<Biome> neighbour(ResourceKey<Biome> biome, int x, int z, Land land, Climates climates) {
            Climate.TargetPoint there = climates.surface(x, z);
            ResourceKey<Biome> other = land.at(there, x, z);
            if (other == null || climates.kind(other) == Kind.SHORE || climates.kind(other) == Kind.RIVER) return biome;
            return inside(other, there.erosion(), x, z);
        }

        /** {@code biome}, or the variant this patch of it is. */
        ResourceKey<Biome> inside(ResourceKey<Biome> biome, long erosion, int x, int z) {
            Known k = biome == null ? null : known.get(biome);
            if (k == null || k.inside.isEmpty()) return biome;
            double drawn = BiomeAreas.fraction(BiomeAreas.mix(patches.at(x, z)));
            boolean hilly = erosion >= BiomePlacement.HILL_EROSION_MIN && erosion <= BiomePlacement.HILL_EROSION_MAX;
            if (hilly) {
                double total = 0;
                for (Variant v : k.inside) if (hill(v)) total += v.chance;
                if (total > 0) {
                    double left = drawn * total;
                    ResourceKey<Biome> last = biome;
                    for (Variant v : k.inside) {
                        if (!hill(v)) continue;
                        last = v.biome;
                        if ((left -= v.chance) < 0) break;
                    }
                    return last;
                }
            }
            for (Variant v : k.inside) if (!hill(v) && (drawn -= v.chance) < 0) return v.biome;
            return biome;
        }

        private static boolean hill(Variant v) {
            return v.raised || v.chance >= ALWAYS;
        }

        private ResourceKey<Biome> pick(List<Variant> list, int x, int z) {
            if (list.isEmpty()) return null;
            double drawn = list.size() == 1 && list.get(0).chance >= 1 ? 0 : BiomeAreas.fraction(BiomeAreas.mix(patches.at(x, z) ^ 1));
            for (Variant v : list) if ((drawn -= v.chance) < 0) return v.biome;
            return null;
        }

        /** Mushroom fields are 1.21's only land out in the oceans: the island biomes share them by weight. */
        private static ResourceKey<Biome> island(ResourceKey<Biome> own, List<Variant> islands, long area) {
            double drawn = BiomeAreas.fraction(BiomeAreas.mix(area ^ 2)) * (BiomePlacement.ANALOG_WEIGHT + ISLAND_WEIGHT * islands.size());
            for (Variant v : islands) if ((drawn -= ISLAND_WEIGHT) < 0) return v.biome;
            return own;
        }
    }

    enum Kind { LAND, SHORE, RIVER, ISLAND }

    /** The climate of other places and the kind of a biome. */
    interface Climates {
        Climate.TargetPoint surface(int x, int z);

        Kind kind(ResourceKey<Biome> biome);
    }

    private static final long OCEAN = Climate.quantizeCoord(-0.3F);
    /** Vanilla's near-inland band is -0.11 to 0.03. */
    private static final long NEAR_INLAND = Climate.quantizeCoord(-0.04F);
    /** Inside vanilla's middle slice (0.2667 to 0.4): beside a river, below the peaks. */
    private static final long MIDDLE = Climate.quantizeCoord(0.33F);

    /** The climate a little inland of a shore or beside a river: where the land they belong to is. */
    static Climate.TargetPoint inland(Climate.TargetPoint c) {
        return new Climate.TargetPoint(c.temperature(), c.humidity(), Math.max(c.continentalness(), NEAR_INLAND),
                Math.max(c.erosion(), BiomePlacement.HILL_EROSION_MAX), 0, c.weirdness() < 0 ? -MIDDLE : MIDDLE);
    }

    private static Climate.TargetPoint withContinentalness(Climate.TargetPoint c, long continentalness) {
        return new Climate.TargetPoint(c.temperature(), c.humidity(), continentalness, c.erosion(), 0, c.weirdness());
    }

    /** The answer of a column: a place asks its neighbours, and all heights of a column have the same ones. */
    private static final class Columns {
        private static final int SIZE = 256;
        Placement of;
        MultiNoiseBiomeSource source;
        final long[] column = new long[SIZE];
        final Holder<?>[] own = new Holder<?>[SIZE];
        final Holder<?>[] made = new Holder<?>[SIZE];
    }

    private static final org.kylebeep.legacyconnector.core.WorldLocal<Columns> COLUMNS = new org.kylebeep.legacyconnector.core.WorldLocal<>(Columns::new);

    private record Placement(List<MultiNoiseBiomeSource> sources, Rules rules, Registry<Biome> biomes, Map<Holder<Biome>, Kind> concerned) {}

    /** The variant that belongs at a quart position whose biome is {@code own}, or {@code own}. */
    public static Holder<Biome> apply(MultiNoiseBiomeSource source, Holder<Biome> own, int x, int y, int z, Climate.Sampler sampler) {
        Placement p = placement;
        if (p == null) return own;
        Kind kind = p.concerned.get(own);
        if (kind == null || !contains(p.sources, source)) return own;
        Columns cache = COLUMNS.get();
        if (cache.of != p || cache.source != source) {
            java.util.Arrays.fill(cache.own, null);
            cache.of = p;
            cache.source = source;
        }
        long column = (long) x << 32 | z & 0xFFFFFFFFL;
        int slot = (x & 15) << 4 | z & 15;
        if (cache.own[slot] == own && cache.column[slot] == column) return cast(cache.made[slot]);
        Holder<Biome> made = made(p, source, own, kind, x, y, z, sampler);
        cache.column[slot] = column;
        cache.own[slot] = own;
        cache.made[slot] = made;
        return made;
    }

    @SuppressWarnings("unchecked")
    private static Holder<Biome> cast(Holder<?> holder) {
        return (Holder<Biome>) holder;
    }

    private static Holder<Biome> made(Placement p, MultiNoiseBiomeSource source, Holder<Biome> own, Kind kind, int x, int y, int z, Climate.Sampler sampler) {
        ResourceKey<Biome> key = own.unwrapKey().orElse(null);
        if (key == null) return own;
        Land land = (climate, lx, lz) -> chosen(source, climate, lx, y, lz).unwrapKey().orElse(null);
        Climates climates = new Climates() {
            @Override
            public Climate.TargetPoint surface(int cx, int cz) {
                Climate.TargetPoint t = sampler.sample(cx, y, cz);
                return new Climate.TargetPoint(t.temperature(), t.humidity(), t.continentalness(), t.erosion(), 0, t.weirdness());
            }

            @Override
            public Kind kind(ResourceKey<Biome> biome) {
                return p.biomes.get(biome).map(BiomeVariants::kindOf).orElse(Kind.LAND);
            }
        };
        ResourceKey<Biome> made = p.rules.at(key, kind, climates.surface(x, z), x, z, land, climates);
        return made.equals(key) ? own : p.biomes.get(made).<Holder<Biome>>map(h -> h).orElse(own);
    }

    /** The biome {@code source} has at a climate, with the legacy biomes in it. */
    static Holder<Biome> chosen(MultiNoiseBiomeSource source, Climate.TargetPoint climate, int x, int y, int z) {
        if (NativeMods.isLoaded("terrablender")) return org.kylebeep.legacyconnector.compat.terrablender.RegionLookup.at(source, climate, x, y, z);
        return OwnBiomePlacement.replace(source, source.getNoiseBiome(climate), climate, x, z);
    }

    /** Whether places of {@code source} are asked for a variant: a copy of its climate table does not have them. */
    public static boolean placesIn(net.minecraft.world.level.biome.BiomeSource source) {
        Placement p = placement;
        return p != null && contains(p.sources, source);
    }

    /** Whether {@code source} is one of {@code sources} or a copy of one: TerraBlender fills the land from a clone. */
    static boolean contains(List<?> sources, Object source) {
        for (Object s : sources) if (CopiedBiomeSource.same(s, source)) return true;
        return false;
    }

    private static Kind kindOf(Holder<Biome> biome) {
        if (biome.is(BiomeTags.IS_BEACH) || biome.is(Biomes.STONY_SHORE)) return Kind.SHORE;
        if (biome.is(BiomeTags.IS_RIVER)) return Kind.RIVER;
        return biome.is(Biomes.MUSHROOM_FIELDS) ? Kind.ISLAND : Kind.LAND;
    }

    /** The variants that join the running server's overworld. */
    public static Set<ResourceKey<Biome>> placed() {
        Placement p = placement;
        return p == null ? Set.of() : java.util.Collections.unmodifiableSet(p.rules.all);
    }

    static void clear() {
        placement = null;
    }

    /** Before the server's worlds are made and after the biomes are placed. The hooks are asked here: mods keep what they read in the server's registries. */
    static void bind(MinecraftServer server) {
        clear();
        Source from = source;
        try {
            if (from == null || !from.hooked() || org.kylebeep.legacyconnector.core.LegacyConfig.legacyBiomeFrequency() <= 0) return;
            Registry<Biome> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
            List<LevelStem> stems = new ArrayList<>();
            Set<ResourceKey<Biome>> parents = new LinkedHashSet<>();
            for (LevelStem stem : server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM)) {
                if (!stem.type().is(BuiltinDimensionTypes.OVERWORLD) || !(stem.generator().getBiomeSource() instanceof MultiNoiseBiomeSource s)) continue;
                stems.add(stem);
                for (Holder<Biome> h : s.possibleBiomes()) h.unwrapKey().ifPresent(parents::add);
            }
            for (BiomePlacement.Entry e : BiomePlacement.entries(biomes)) parents.add(e.biome());
            if (stems.isEmpty()) return;
            parents.removeIf(k -> !biomes.containsKey(k));
            long start = System.nanoTime();
            Rules rules = new Rules(from, parents, k -> biomes.get(k).filter(h -> h.is(BiomeTags.IS_OCEAN)).isPresent() && from.submerged(k),
                    biomes::containsKey, server.getWorldData().worldGenOptions().seed());
            if (rules.all.isEmpty()) return;
            List<MultiNoiseBiomeSource> sources = new ArrayList<>();
            Map<Holder<Biome>, Kind> concerned = new IdentityHashMap<>();
            for (LevelStem stem : stems) {
                MultiNoiseBiomeSource s = (MultiNoiseBiomeSource) stem.generator().getBiomeSource();
                Set<Holder<Biome>> possible = new LinkedHashSet<>(s.possibleBiomes());
                for (ResourceKey<Biome> key : rules.all) possible.add(biomes.getOrThrow(key));
                Set<Holder<Biome>> fixed = java.util.Collections.unmodifiableSet(possible);
                // trees, ores and structures only generate in biomes the source lists
                ((BiomeSourcePossibleBiomesAccessor) s).legacyconnector$setPossibleBiomes(() -> fixed);
                stem.generator().refreshFeaturesPerStep();
                sources.add(s);
                for (Holder<Biome> h : possible) {
                    Kind kind = kindOf(h);
                    if (h.unwrapKey().filter(k -> rules.concerns(k, kind)).isPresent()) concerned.put(h, kind);
                }
            }
            placement = new Placement(List.copyOf(sources), rules, biomes, concerned);
            LOG.info("Legacy biomes: {} hill, edge, shore, river and island biome(s) of old mods' map layers join {} biome(s) ({} ms)", rules.all.size(),
                    rules.known.size(), (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The variants old mods give biomes could not be placed; the biomes themselves stay", e);
        }
    }
}
