package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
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
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.common.Tags;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.mixin.BiomeSourcePossibleBiomesAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The biome map of an old version (up to 1.12 a stack of layers), laid over the modern overworld: the old layers draw the mods' biomes from the climate
 * lists, with the special places, hill variants and layers of the mods, so a biome has the share of the land and the size of area it had there.
 *
 * <p>Only the start of the stack is the modern world's: which climate a cell has (hot, warm, cool, icy) comes from the modern temperature, and every
 * cell is land. Where the map then says a mod's biome and the modern place is ordinary land, the place gets it. Oceans, shores, peaks and caves stay as the
 * modern terrain has them (a mod may have its own biome for a shore or a river), and so does all land for which the map says one of the game's own biomes: that is the modern game's to choose, or
 * TerraBlender's and other mods'. What rivers, shores and unfit ground take from
 * a mod's biome is made up for on land of the game's own biomes ({@link OldBiomeShares}). This is the same with and without TerraBlender.
 */
public final class OldBiomeMap {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");

    /** The land climates of the old layers, by the numbers they use. */
    public static final int HOT = 1, WARM = 2, COOL = 3, ICY = 4;

    /** How much relief the old version gave a biome. {@code LOW}: flat as well, and below the sea's level (a swamp); the old layers asked for no low land for it. */
    public enum Relief { LOW, FLAT, ROLLING, HIGH }

    /**
     * A mod's biome the old map can have on land. {@code river}: the mod's biome a river through it becomes, null for an ordinary river; {@code shore}: the
     * one between it and the sea, null for an ordinary beach. {@code height} and {@code variation}: the two numbers the old game made its land of, NaN for none
     * ({@link OldGround}).
     */
    public record Drawn(int id, ResourceKey<Biome> biome, Relief relief, ResourceKey<Biome> river, ResourceKey<Biome> shore, float height, float variation) {
        public Drawn(int id, ResourceKey<Biome> biome, Relief relief, ResourceKey<Biome> river, ResourceKey<Biome> shore) {
            this(id, biome, relief, river, shore, Float.NaN, Float.NaN);
        }

        public Drawn(int id, ResourceKey<Biome> biome, Relief relief, ResourceKey<Biome> river) {
            this(id, biome, relief, river, null);
        }
    }

    /** The climate of a cell of the old climate layer. */
    @FunctionalInterface
    public interface Cells {
        int climate(int cellX, int cellZ);
    }

    /** The finished map without rivers, 4 blocks a number. Read by one thread at a time. */
    @FunctionalInterface
    public interface Layers {
        int[] read(int x, int z, int width, int depth);
    }

    /** An old version with mods that have biomes. */
    public interface Source {
        String version();

        /** How many numbers of the finished map one cell of the climate layer is wide. */
        int cell();

        /** The mods' biomes its land can have, as the mods are now. */
        List<Drawn> biomes();

        Layers open(long seed, Cells cells);

        /** The weights of the biomes by climate. */
        default List<ClimateList> lists() {
            return List.of();
        }
    }

    /** A climate's list: the weights of all the game's own biomes, of its swamp among them, and of the mods' biomes by id. */
    public record ClimateList(int climate, int game, int swamp, Map<Integer, Integer> mods) {
        int all() {
            int all = game;
            for (int weight : mods.values()) all += weight;
            return all;
        }
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static volatile List<World> worlds = List.of();

    private OldBiomeMap() {}

    public static void add(Source source) {
        SOURCES.add(source);
    }

    /** For tests: takes a source out again. */
    static void remove(Source source) {
        SOURCES.remove(source);
    }

    public static boolean hasSource() {
        return !SOURCES.isEmpty();
    }

    /** The entries no old map places: other versions' biomes, and those in the place of an ocean, which the map laid over the land does not have. */
    static List<BiomePlacement.Entry> uncovered(List<BiomePlacement.Entry> entries) {
        Set<ResourceKey<Biome>> covered = new java.util.HashSet<>();
        for (Source s : SOURCES) for (Drawn d : s.biomes()) covered.add(d.biome);
        if (covered.isEmpty()) return entries;
        return entries.stream().filter(e -> !covered.contains(e.biome()) || e.analog().identifier().getPath().contains("ocean")).toList();
    }

    /** Whether biomes are placed as {@code source} is asked: a copy of its climate table does not have them. */
    public static boolean placesIn(net.minecraft.world.level.biome.BiomeSource source) {
        for (World w : worlds) if (CopiedBiomeSource.same(w.source, source)) return true;
        return false;
    }

    /**
     * The old climate of a modern temperature. The borders share the land out as the old layers did: 20 % hot, 35 % warm, 36 % cool, 9 % icy (1.7.10's
     * stack over 4 seeds, 1.21's land over 8). 1.21's own temperature bands have 11 % snowy and 23 % cool land, but the old cool list also has forest and
     * plains: with those borders the biomes of the cool list were far rarer than they had been, those of the hot and warm ones more common.
     */
    static int climate(long temperature) {
        if (temperature < -4800) return ICY;
        if (temperature < -500) return COOL;
        return temperature < 3100 ? WARM : HOT;
    }

    /** The climates of a world's cells, asked once each: all maps of a source go by the same ones. */
    private static final class KnownCells implements Cells {
        private final Cells world;
        private final Map<Long, Integer> known = new ConcurrentHashMap<>();

        KnownCells(Cells world) {
            this.world = world;
        }

        @Override
        public int climate(int x, int z) {
            if (known.size() > 1 << 16) known.clear();
            return known.computeIfAbsent(Laid.key(x, z), k -> world.climate(x, z));
        }
    }

    /** One old map over one world. */
    static final class Laid {
        /** Width of the squares it is read and kept in. */
        static final int TILE = 32;
        /** Tiles kept, of 4 KB: 16 MB for the map that counts, 4 MB (4 km a side) for each further one. */
        static final int KEPT = 4096, KEPT_FURTHER = 1024;
        private final int kept;
        private final String version;
        private final Layers layers;
        private final int cell;
        private final Cells cells;
        final Map<Integer, Drawn> biomes = new HashMap<>();
        private final Map<Long, int[]> tiles = new ConcurrentHashMap<>();
        private volatile boolean failed;
        private final List<ClimateList> swamps;
        private final BiomeAreas swampAreas;

        Laid(Source source, long seed, Cells modern) {
            this(source, seed, modern, KEPT);
        }

        Laid(Source source, long seed, Cells modern, int kept) {
            version = source.version();
            cell = source.cell();
            cells = modern instanceof KnownCells ? modern : new KnownCells(modern);
            this.kept = kept;
            for (Drawn d : source.biomes()) biomes.putIfAbsent(d.id, d);
            layers = source.open(seed, cells);
            swampAreas = new BiomeAreas(BiomeAreas.mix(seed ^ 0x5357414D50L));
            swamps = OldBiomeShares.swampLists(source.lists(), source.biomes());
        }

        /** The mod's biome of a place, or null. */
        Drawn at(int x, int z) {
            if (failed) return null;
            int tx = Math.floorDiv(x, TILE), tz = Math.floorDiv(z, TILE);
            int[] tile = tiles.get(key(tx, tz));
            if (tile == null) tile = read(tx, tz);
            return tile == null ? null : biomes.get(tile[Math.floorMod(x, TILE) + Math.floorMod(z, TILE) * TILE]);
        }

        /** The mod's swamp that has a modern swamp the map says nothing about, or null: an area goes to the mods' swamps and to the game's own by their weights. */
        Drawn swamp(int climate, int x, int z, OldBiomeShares shares, double frequency) {
            ClimateList list = OldBiomeShares.swampList(swamps, climate);
            if (list == null) return null;
            double at = BiomeAreas.fraction(BiomeAreas.mix(swampAreas.at(x, z) ^ list.climate)) * list.all();
            for (var e : list.mods.entrySet()) {
                Drawn d = biomes.get(e.getKey());
                if (d != null && at >= 0 && at < e.getValue() * shares.swamps(d.biome) * Math.min(1, frequency)) return d;
                at -= e.getValue();
            }
            return null;
        }

        /** The climate the map went by at a place. */
        int climate(int x, int z) {
            return cells.climate(Math.floorDiv(x, cell), Math.floorDiv(z, cell));
        }

        /** The layers keep their random numbers in fields, and a mod's layer may keep anything: one thread at a time. */
        private synchronized int[] read(int tx, int tz) {
            int[] tile = tiles.get(key(tx, tz));
            if (tile != null || failed) return tile;
            try {
                tile = java.util.Arrays.copyOf(layers.read(tx * TILE, tz * TILE, TILE, TILE), TILE * TILE); // the old games hand out pooled arrays
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                LOG.error("The {} biome map failed at {} {}: its mods' biomes do not generate in new land", version, tx * TILE * 4, tz * TILE * 4, e);
                return null;
            }
            if (tiles.size() >= kept) tiles.clear();
            tiles.put(key(tx, tz), tile);
            return tile;
        }

        int tiles() {
            return tiles.size();
        }

        private static long key(int x, int z) {
            return (long) x << 32 | z & 0xFFFFFFFFL;
        }
    }

    /** {@code SWAMP}: land with one of the game's own swamps. */
    enum Kind { STAYS, RIVER, SHORE, PEAK, SLOPE, LAND, SWAMP }

    /**
     * What a place gets, or null when it keeps its biome.
     *
     * @param kind what the modern biome there is
     * @param climate the place's own climate
     * @param ownGround whether old biomes bring their ground along in this world
     */
    static ResourceKey<Biome> choose(List<Laid> maps, Kind kind, Climate.TargetPoint climate, int x, int z, boolean ownGround) {
        return choose(maps, kind, climate, x, z, d -> true, d -> stands(d, kind, climate, ownGround));
    }

    private static ResourceKey<Biome> choose(List<Laid> maps, Kind kind, Climate.TargetPoint climate, int x, int z,
            java.util.function.Predicate<Drawn> taken, java.util.function.Predicate<Drawn> suits) {
        if (kind == Kind.STAYS) return null;
        for (Laid map : maps) {
            Drawn d = map.at(x, z);
            if (d == null || !taken.test(d)) continue;
            if (kind == Kind.RIVER) return d.river;
            if (kind == Kind.SHORE) return d.shore;
            // a cell has one climate, the modern one changes inside it: next to each other yes, a snowy biome in the desert no
            if (Math.abs(climate(climate.temperature()) - map.climate(x, z)) > 1) continue;
            // the modern terrain does not follow the biome: a flat biome only where it is flat (#339), and the steep slopes for high ones
            if (suits.test(d)) return d.biome;
        }
        return null;
    }

    /** Whether the modern ground suits a biome of the map. {@code ownGround}: old biomes bring theirs along ({@link OldGround}) and need no land like it. */
    static boolean stands(Drawn d, Kind kind, Climate.TargetPoint climate, boolean ownGround) {
        return switch (kind) {
            case STAYS -> false;
            case RIVER -> d.biome.equals(d.river);
            case SHORE -> d.biome.equals(d.shore);
            // a high biome that brings its ground along takes the summit with the slopes: left alone it was a needle in the middle of the old land
            case PEAK -> ownGround && !Float.isNaN(d.height) && d.relief == Relief.HIGH;
            case SLOPE, LAND, SWAMP -> (ownGround && !Float.isNaN(d.height) || d.relief != Relief.FLAT || flat(climate))
                    && (kind != Kind.SLOPE || d.relief == Relief.HIGH);
        };
    }

    /** The rule for worlds from before old biomes had their ground ({@link Overlay#before}): a swamp only on low land. */
    static boolean stoodBefore(Drawn d, Kind kind, Climate.TargetPoint climate) {
        return switch (d.relief) {
            case FLAT -> kind != Kind.SLOPE && flat(climate);
            case LOW -> kind != Kind.SLOPE && low(climate);
            case ROLLING -> kind != Kind.SLOPE;
            case HIGH -> true;
        };
    }

    /**
     * Low ground for a swamp: flat land also near the coast, where the modern swamps are too (OverworldBiomeBuilder: near inland to far inland), and short of
     * the far inland the next erosion band as well.
     */
    private static boolean low(Climate.TargetPoint c) {
        return c.continentalness() >= NEAR_INLAND
                && c.erosion() >= (c.continentalness() < FAR_INLAND ? ROLLING_EROSION_MIN : BiomePlacement.FLAT_EROSION_MIN);
    }

    /** Where 1.21's near inland begins, -0.11, its far inland, 0.3, and the erosion band below the flat one, -0.2225. */
    private static final long NEAR_INLAND = -1100, FAR_INLAND = 3000, ROLLING_EROSION_MIN = -2225;

    /** The old maps of one world, first the one that counts, then those that make up for what the modern land takes from it. */
    static final class Overlay {
        private final List<List<Laid>> rounds = new ArrayList<>();
        private final double frequency;
        private final OldBiomeShares shares;
        /** This world's old biomes bring their ground along; another world's may not. */
        private final boolean ownGround;
        /** What part of the land a map is asked for, in small areas for a frequency below 1; the further maps in wide ones, which cut few of their biomes' areas. */
        private final BiomeAreas areas, wide;
        /** A world from before old biomes had their ground: every place gets the biome it got then, so that new land goes on with the explored. */
        private final boolean before;

        /** The maps of a world from before. */
        static Overlay before(List<Source> sources, long seed, double frequency, Climate.Sampler sampler) {
            return new Overlay(sources, seed, frequency, sampler, OldBiomeShares.NONE, false, true);
        }

        Overlay(List<Source> sources, long seed, double frequency, Climate.Sampler sampler, OldBiomeShares shares, boolean ownGround) {
            this(sources, seed, frequency, sampler, shares, ownGround, false);
        }

        private Overlay(List<Source> sources, long seed, double frequency, Climate.Sampler sampler, OldBiomeShares shares, boolean ownGround, boolean before) {
            this.before = before;
            this.ownGround = ownGround;
            this.frequency = frequency;
            this.shares = shares;
            areas = new BiomeAreas(seed);
            wide = new BiomeAreas(BiomeAreas.mix(seed), 4 * BiomeAreas.SIZE);
            List<Cells> climates = new ArrayList<>();
            for (Source s : sources) {
                int cell = s.cell();
                climates.add(new KnownCells((x, z) -> OldBiomeMap.climate(sampler.sample(x * cell + cell / 2, 16, z * cell + cell / 2).temperature())));
            }
            for (int i = 0; i < frequency * (1 + shares.most()); i++) {
                List<Laid> maps = new ArrayList<>();
                for (int s = 0; s < sources.size(); s++) {
                    maps.add(new Laid(sources.get(s), i == 0 ? seed : BiomeAreas.mix(seed + i), climates.get(s), i == 0 ? Laid.KEPT : Laid.KEPT_FURTHER));
                }
                rounds.add(maps);
            }
        }

        /** {@code game}: the place has one of the game's own biomes, which alone give land away beyond the first map. */
        ResourceKey<Biome> at(Kind kind, boolean game, int x, int z, java.util.function.Supplier<Climate.TargetPoint> climates) {
            if (kind == Kind.STAYS) return null;
            if (before) return before(kind, x, z, climates);
            Climate.TargetPoint climate = null;
            for (int i = 0; i < rounds.size(); i++) {
                List<Laid> maps = rounds.get(i);
                double all = frequency - i, most = game ? frequency * (1 + shares.most()) - i : all;
                if (most <= 0) break;
                boolean any = false;
                for (Laid map : maps) any |= map.at(x, z) != null;
                if (any) {
                    double roll = all >= 1 ? 0 : BiomeAreas.fraction(BiomeAreas.mix((i == 0 ? areas : wide).at(x, z) ^ i));
                    if (roll < most) {
                        if (climate == null) climate = climates.get();
                        int round = i;
                        ResourceKey<Biome> biome = choose(maps, kind, climate, x, z,
                                d -> roll < all || game && roll < frequency * (1 + shares.maps(d.biome)) - round, stands(kind, climate));
                        if (biome != null) return biome;
                    }
                }
                if (i > 0 || kind != Kind.SWAMP || !game || any) continue;
                for (Laid map : maps) {
                    if (map.swamps.isEmpty()) continue;
                    if (climate == null) climate = climates.get();
                    Drawn d = map.swamp(OldBiomeMap.climate(climate.temperature()), x, z, shares, frequency);
                    if (d != null) return d.biome;
                }
            }
            return null;
        }

        private java.util.function.Predicate<Drawn> stands(Kind kind, Climate.TargetPoint climate) {
            return d -> OldBiomeMap.stands(d, kind, climate, ownGround);
        }

        private ResourceKey<Biome> before(Kind kind, int x, int z, java.util.function.Supplier<Climate.TargetPoint> climates) {
            if (kind == Kind.PEAK) return null;
            Climate.TargetPoint climate = null;
            for (int i = 0; i < rounds.size(); i++) {
                double chance = frequency - i;
                if (chance < 1 && BiomeAreas.fraction(BiomeAreas.mix(areas.at(x, z) ^ i)) >= chance) continue;
                List<Laid> maps = rounds.get(i);
                boolean any = false;
                for (Laid map : maps) any |= map.at(x, z) != null;
                if (!any) continue;
                if (climate == null) climate = climates.get();
                Climate.TargetPoint there = climate;
                ResourceKey<Biome> biome = choose(maps, kind, there, x, z, d -> true, d -> stoodBefore(d, kind, there));
                if (biome != null) return biome;
            }
            return null;
        }
    }

    private static boolean flat(Climate.TargetPoint c) {
        return c.erosion() >= BiomePlacement.FLAT_EROSION_MIN && c.continentalness() >= BiomePlacement.FLAT_CONTINENTALNESS_MIN;
    }

    private record World(MultiNoiseBiomeSource source, Overlay maps, Map<ResourceKey<Biome>, Holder<Biome>> holders,
            Map<Holder<Biome>, Kind> kinds, NoiseGeneratorSettings settings, Map<ResourceKey<Biome>, ResourceKey<Biome>> shores, NearSea nearSea,
            java.util.function.UnaryOperator<NoiseGeneratorSettings> ground) {}

    /** The settings a level's noise is made of: with the old biomes' ground in them where this generator has an old map, else {@code own}. */
    public static NoiseGeneratorSettings settings(net.minecraft.world.level.chunk.ChunkGenerator generator, NoiseGeneratorSettings own) {
        for (World w : worlds) if (w.settings != null && CopiedBiomeSource.same(w.source, generator.getBiomeSource())) return w.settings;
        return own;
    }

    /** Settings somebody made of this generator's own, to draw its land another way: with the old biomes' ground in them where the generator's land has it. */
    public static NoiseGeneratorSettings withGround(net.minecraft.world.level.chunk.ChunkGenerator generator, NoiseGeneratorSettings made) {
        for (World w : worlds) {
            if (w.settings == null || !CopiedBiomeSource.same(w.source, generator.getBiomeSource())) continue;
            NoiseGeneratorSettings with = w.ground.apply(made);
            return with == null ? made : with;
        }
        return made;
    }

    /** Whether this generator's land has the old biomes' ground in it. */
    public static boolean shapes(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return settings(generator, null) != null;
    }

    /** Asked where C2ME's OpenCL module reads whether a world it cannot translate may go to the processor ({@code OpenClFallback}): a world with old ground may. */
    public static boolean mayLeaveToProcessor(boolean allowed, net.minecraft.server.level.ChunkMap map) {
        return allowed || shapes(((org.kylebeep.legacyconnector.mixin.ChunkMapWorldGenContextAccess) map).legacyconnector$worldGenContext().generator());
    }

    /** The surface's biomes for {@link OldGround}, asked of the source itself, so that whoever changes its answers is heard. */
    private static OldGround.Places places(MultiNoiseBiomeSource source, Climate.Sampler sampler, List<Source> sources) {
        Map<ResourceKey<Biome>, OldGround.Place> old = new HashMap<>();
        for (Source s : sources) for (Drawn d : s.biomes()) if (!Float.isNaN(d.height)) old.putIfAbsent(d.biome, new OldGround.Place(d.height, d.variation));
        Map<Holder<Biome>, OldGround.Place> known = new ConcurrentHashMap<>();
        // no depth: the biome where the ground ends, wherever that is
        var surface = new Climate.Sampler(sampler.temperature(), sampler.humidity(), sampler.continentalness(), sampler.erosion(), DensityFunctions.zero(), sampler.weirdness(),
                sampler.spawnTarget());
        return (x, z) -> known.computeIfAbsent(source.getNoiseBiome(x, 16, z, surface), h -> old.getOrDefault(h.unwrapKey().orElse(null), OldGround.Place.LAND));
    }

    /** The biome at a quart position: the old map's where it has a mod's biome that fits there, else {@code own}. */
    public static Holder<Biome> replace(MultiNoiseBiomeSource source, Holder<Biome> own, int x, int y, int z, Climate.Sampler sampler) {
        for (World w : worlds) {
            if (!CopiedBiomeSource.same(w.source, source)) continue;
            Kind kind = w.kinds.get(own);
            if (kind == null) w.kinds.put(own, kind = kindOf(own));
            if (kind == Kind.STAYS) return own;
            ResourceKey<Biome> biome = w.maps.at(kind, games(own), x, z, () -> sampler.sample(x, y, z));
            // the modern coast is often without a beach: a biome with a shore of its own has it there too, also at the mouth of a river it lets not in
            ResourceKey<Biome> shore = biome == null ? null : w.shores.get(biome);
            if (shore != null && w.nearSea.beside(x, z)) biome = shore;
            Holder<Biome> holder = biome == null ? null : w.holders.get(biome);
            return holder == null ? own : holder;
        }
        return own;
    }

    /** The shores of the biomes that have one of their own, other than themselves. */
    static Map<ResourceKey<Biome>, ResourceKey<Biome>> shores(List<Source> sources, java.util.function.Predicate<ResourceKey<Biome>> exists) {
        Map<ResourceKey<Biome>, ResourceKey<Biome>> out = new HashMap<>();
        for (Source s : sources) for (Drawn d : s.biomes()) if (d.shore != null && !d.shore.equals(d.biome) && exists.test(d.shore)) out.putIfAbsent(d.biome, d.shore);
        return out;
    }

    /** The modern world's oceans, as they are at the surface without the old maps. */
    private static NearSea nearSea(MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        return new NearSea((x, z) -> {
            Climate.TargetPoint t = sampler.sample(x, 16, z);
            var surface = new Climate.TargetPoint(t.temperature(), t.humidity(), t.continentalness(), t.erosion(), 0, t.weirdness());
            return BiomeVariants.chosen(source, surface, x, 16, z).is(BiomeTags.IS_OCEAN);
        });
    }

    private static boolean games(Holder<Biome> own) {
        return own.unwrapKey().map(k -> k.identifier().getNamespace().equals("minecraft")).orElse(false);
    }

    private static Kind kindOf(Holder<Biome> own) {
        if (own.is(BiomeTags.IS_RIVER)) return Kind.RIVER;
        if (own.is(BiomeTags.IS_BEACH) || own.is(Biomes.STONY_SHORE)) return Kind.SHORE;
        if (own.is(BiomeTags.IS_OCEAN) || own.is(Biomes.MUSHROOM_FIELDS) || own.is(Tags.Biomes.IS_UNDERGROUND) || own.is(Tags.Biomes.IS_CAVE)) return Kind.STAYS;
        if (own.is(Tags.Biomes.IS_MOUNTAIN_PEAK)) return Kind.PEAK;
        if (own.is(Biomes.SWAMP) || own.is(Biomes.MANGROVE_SWAMP)) return Kind.SWAMP;
        return own.is(Tags.Biomes.IS_MOUNTAIN_SLOPE) ? Kind.SLOPE : Kind.LAND;
    }

    /** Whether a world of the running server has an old map. */
    public static boolean active() {
        return !worlds.isEmpty();
    }

    static void clear() {
        worlds = List.of();
    }

    private static String dimension(MinecraftServer server, LevelStem stem) {
        return server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getKey(stem).toString();
    }

    private static java.nio.file.Path folder(MinecraftServer server, LevelStem stem) {
        var key = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getResourceKey(stem).orElseThrow();
        return net.minecraft.world.level.dimension.DimensionType.getStorageFolder(Registries.levelStemToLevel(key), world(server));
    }

    private static java.nio.file.Path world(MinecraftServer server) {
        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

    /** The chunks from before the old biomes' ground: it goes over into the game's land beside them. */
    private static ExploredLand explored(MinecraftServer server, LevelStem stem) {
        try {
            var explored = ExploredLand.enter(world(server), dimension(server, stem), folder(server, stem));
            if (explored.size() > 0) LOG.info("Legacy biomes: {} chunk(s) of {} are from before the old biomes' ground; it goes over into the game's land beside them", explored.size(), dimension(server, stem));
            return explored;
        } catch (java.io.IOException | RuntimeException e) {
            LOG.error("The explored land of {} could not be read; old biomes can have a step at its edge", dimension(server, stem), e);
            return ExploredLand.NONE;
        }
    }

    /** Whether old biomes have their ground and their share of the land in a world. {@code begunWithIt}: it was created with them. */
    static boolean oldLand(LegacyConfig.OldBiomeGround setting, boolean begunWithIt) {
        return setting == LegacyConfig.OldBiomeGround.ALL || setting == LegacyConfig.OldBiomeGround.NEW && begunWithIt;
    }

    /** {@link #oldLand(LegacyConfig.OldBiomeGround, boolean)} for the world that opens; one that is being created gets its mark here. */
    private static boolean oldLand(MinecraftServer server) {
        var setting = LegacyConfig.oldBiomeGround();
        boolean begun = false;
        try {
            // a new world has no spawn yet; a lost level.dat over land that is there does not make one
            boolean created = setting != LegacyConfig.OldBiomeGround.OFF && !server.getWorldData().overworldData().isInitialized()
                    && ExploredLand.scan(net.minecraft.world.level.dimension.DimensionType.getStorageFolder(net.minecraft.world.level.Level.OVERWORLD, world(server))).isEmpty();
            begun = ExploredLand.begunWithIt(world(server), created);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.error("Whether the world was created with the old biomes' ground could not be read or noted; it counts as one from before", e);
        }
        return oldLand(setting, begun);
    }

    private static void leaveGround(MinecraftServer server) {
        for (LevelStem stem : server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM)) leaveGround(server, stem);
    }

    /** This run makes the game's own land in that dimension. */
    private static void leaveGround(MinecraftServer server, LevelStem stem) {
        try {
            ExploredLand.leave(world(server), dimension(server, stem), folder(server, stem));
        } catch (java.io.IOException | RuntimeException e) {
            LOG.error("The explored land of {} could not be noted; old biomes can have a step at its edge later", dimension(server, stem), e);
        }
    }

    /** Before the server's worlds are made, after TerraBlender has set up its regions. */
    static void bind(MinecraftServer server) {
        clear();
        boolean oldLand = oldLand(server);
        double frequency = LegacyConfig.legacyBiomeFrequency();
        if (SOURCES.isEmpty() || frequency <= 0) {
            leaveGround(server);
            return;
        }
        try {
            Registry<Biome> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
            Map<ResourceKey<Biome>, Holder<Biome>> holders = new HashMap<>();
            List<Source> sources = new ArrayList<>();
            for (Source s : SOURCES) {
                boolean some = false;
                for (Drawn d : s.biomes()) {
                    var holder = biomes.get(d.biome);
                    if (holder.isEmpty()) continue;
                    holders.put(d.biome, holder.get());
                    if (d.river != null) biomes.get(d.river).ifPresent(h -> holders.put(d.river, h));
                    if (d.shore != null) biomes.get(d.shore).ifPresent(h -> holders.put(d.shore, h));
                    some = true;
                }
                if (some) sources.add(s);
            }
            if (sources.isEmpty()) {
                leaveGround(server);
                return;
            }
            long seed = server.getWorldData().worldGenOptions().seed();
            List<World> made = new ArrayList<>();
            for (LevelStem stem : server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM)) {
                if (!stem.type().is(BuiltinDimensionTypes.OVERWORLD) || !(stem.generator() instanceof NoiseBasedChunkGenerator generator)
                        || !(generator.getBiomeSource() instanceof MultiNoiseBiomeSource source)) continue;
                NoiseGeneratorSettings settings = generator.generatorSettings().value();
                Climate.Sampler sampler = RandomState.create(settings, server.registryAccess().lookupOrThrow(Registries.NOISE), seed).sampler();
                NoiseGeneratorSettings shaped = null;
                java.util.function.UnaryOperator<NoiseGeneratorSettings> wire = s -> null;
                if (oldLand) {
                    var functions = server.registryAccess().lookupOrThrow(Registries.DENSITY_FUNCTION);
                    double high = sampler.depth().compute(new DensityFunction.SinglePointContext(0, 128, 0)), low = sampler.depth().compute(new DensityFunction.SinglePointContext(0, 0, 0));
                    // a height of 128 blocks is 1 in the game's land; a pack that measures it otherwise keeps its own
                    if (Math.abs(low - high - 1) < 0.001) {
                        var ground = new OldGround(seed, OldGround.amplified(settings, functions), places(source, sampler, sources), explored(server, stem));
                        wire = s -> OldGround.wire(s, functions, ground);
                        shaped = wire.apply(settings);
                    }
                    if (shaped == null) LOG.info("Legacy biomes: the land of {} is a data pack's own; old biomes lie on it as it is", stem.type().unwrapKey().map(k -> k.identifier().toString()).orElse("?"));
                }
                if (shaped == null) leaveGround(server, stem);
                Overlay maps;
                if (oldLand) {
                    // the biome of the ground, high enough to be in no cave; its climate at the sea's level, as the maps' cells
                    OldBiomeShares shares = OldBiomeShares.measure(sources, (x, z) -> {
                        Holder<Biome> own = source.getNoiseBiome(x, 64, z, sampler);
                        return new OldBiomeShares.Ground(kindOf(own), sampler.sample(x, 16, z), !own.is(BiomeTags.IS_OCEAN) && !own.is(Biomes.MUSHROOM_FIELDS));
                    }, (x, z) -> climate(sampler.sample(x, 16, z).temperature()), shaped != null);
                    LOG.info("Legacy biomes: what the land of {} takes from them is made up for on the game's own land: {}", stem.type().unwrapKey().map(k -> k.identifier().toString()).orElse("?"), shares);
                    maps = new Overlay(sources, seed, frequency, sampler, shares, shaped != null);
                } else {
                    maps = Overlay.before(sources, seed, frequency, sampler);
                }
                Set<Holder<Biome>> all = new LinkedHashSet<>(source.possibleBiomes());
                all.addAll(holders.values());
                Set<Holder<Biome>> fixed = java.util.Collections.unmodifiableSet(all);
                // trees, ores and structures only generate in biomes the source lists
                ((BiomeSourcePossibleBiomesAccessor) source).legacyconnector$setPossibleBiomes(() -> fixed);
                generator.refreshFeaturesPerStep();
                made.add(new World(source, maps, holders, new ConcurrentHashMap<>(), shaped, oldLand ? shores(sources, holders::containsKey) : Map.of(), nearSea(source, sampler), wire));
            }
            worlds = List.copyOf(made);
            if (!oldLand) LOG.info("Legacy biomes: this world's new land has the ground and the biome map it had before worldgen.oldBiomeGround ({})", LegacyConfig.oldBiomeGround());
            LOG.info("Legacy biomes: {} biome(s) placed by the biome map of {} in {} dimension(s)", holders.size(), sources.stream().map(Source::version).toList(), made.size());
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The old biome map could not be laid over the overworld; its mods' biomes do not generate in new land", e);
        }
    }
}
