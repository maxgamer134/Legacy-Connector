package org.kylebeep.legacyconnector.core.worldgen;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.kylebeep.legacyconnector.core.terrain.ModernTerrainShaper;

/**
 * The ground under old mods' biomes has the height and the relief the old game gave them. Up to 1.12 a biome's own two numbers made its land: a swamp of -0.2
 * lay half under water, hills of 1.1 stood at y 82. Today the land comes from the climate and a biome only lies on it.
 *
 * <p>The game's density still has the old shape, {@code 4 * min(d, d / 4) + noise} with {@code d = (offset + (128 - y) / 128) * factor} and the same noise, so
 * the old numbers are an offset and a factor: the old generator's surface y as {@code offset = (y - 128) / 128}, and {@code factor = 0.75 / variation}. They
 * take the place of the game's where an old biome lies. At its border the two meet as two biomes met in the old game (ChunkProviderGenerate of 1.7.10,
 * ChunkGeneratorOverworld of 1.12.2 with its default settings, the same formula): the weighted mean over the 5x5 quarts around, in which the game's own land,
 * its rivers and its seas count with the height and the relief they have. All that follows from the land (caves, water, the height that structures and distant
 * terrain ask for) follows by itself. Land with no old biome within those two quarts is as it was, and so is the land beside chunks from before
 * ({@link ExploredLand}).
 */
public final class OldGround {
    /** What lies on a place: {@code height} is NaN where the game's own land is. */
    public record Place(float height, float variation) {
        static final Place LAND = new Place(Float.NaN, 0);

        boolean old() {
            return !Float.isNaN(height);
        }
    }

    /** The biome of the surface at a quart position. */
    @FunctionalInterface
    public interface Places {
        Place at(int x, int z);
    }

    /** Quarts a side of the squares that are kept. */
    static final int TILE = 16;
    private static final int KEPT = 2048;
    /** Quarts the old generator's mean looks to each side. */
    static final int REACH = 2;
    /** In {@link #tiles}: no old biome near, the land is the game's. */
    private static final Cell GAME = new Cell(null, null, 0, false);
    private static final double MIN_OFFSET = -1, MAX_OFFSET = 1.5, MIN_FACTOR = 0.1, MAX_FACTOR = 20;
    /** The lowest ground of the old game, its deep ocean: the mean's weights have no lower one. */
    private static final double LOWEST = -1.8;

    private final Places places;
    private final boolean amplified;
    private final ExploredLand explored;
    private final PerlinNoise depth;
    private final Map<Long, Place[]> read = new ConcurrentHashMap<>();
    private final Map<Long, Cell[]> tiles = new ConcurrentHashMap<>();

    public OldGround(long seed, boolean amplified, Places places) {
        this(seed, amplified, places, ExploredLand.NONE);
    }

    OldGround(long seed, boolean amplified, Places places, ExploredLand explored) {
        this.explored = explored;
        this.places = places;
        this.amplified = amplified;
        depth = PerlinNoise.createLegacyForBlendedNoise(new XoroshiroRandomSource(seed ^ 0x67726F756E64L), IntStream.rangeClosed(-15, 0));
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static int in(int x, int z) {
        return Math.floorMod(z, TILE) * TILE + Math.floorMod(x, TILE);
    }

    /** The square with a quart; its places are filled one by one as they are asked for, by any thread: two that fill the same one put in the same. */
    private static <T> T[] tile(Map<Long, T[]> all, int x, int z, IntFunction<T[]> empty) {
        Long key = key(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE));
        T[] tile = all.get(key);
        if (tile != null) return tile;
        if (all.size() >= KEPT) all.clear();
        tile = empty.apply(TILE * TILE);
        T[] other = all.putIfAbsent(key, tile);
        return other != null ? other : tile;
    }

    private Place read(int x, int z) {
        return read(tile(read, x, z, Place[]::new), x, z);
    }

    private Place read(Place[] tile, int x, int z) {
        Place place = tile[in(x, z)];
        if (place == null) tile[in(x, z)] = place = places.at(x, z);
        return place;
    }

    /** What the land is made of at one place; {@code old}: how much of it is an old biome's, 0 to 1. */
    record Land(double old, double offset, double factor) {}

    /**
     * A quart with an old biome in reach. {@code near}: the 5x5 places, null when all are old and {@code land} is known; {@code noise}: the old generator's
     * depth noise there.
     */
    record Cell(Land land, Place[] near, double noise, boolean amplified) {
        /** {@code offset}, {@code factor}: the game's own land here. */
        Land with(double offset, double factor) {
            return land != null ? land : mean(near, noise, amplified, offset, factor);
        }
    }

    /** Null where the land is the game's own. */
    Cell at(int x, int z) {
        Cell[] tile = tile(tiles, x, z, Cell[]::new);
        Cell cell = tile[in(x, z)];
        if (cell == null) tile[in(x, z)] = cell = make(x, z);
        return cell == GAME ? null : cell;
    }

    /** The ground as if the place's own biome lay all around it, null for the game's land: {@link #forLookups}. */
    private Cell alone(int x, int z) {
        Place place = read(x, z);
        if (!place.old()) return null;
        var five = new Place[25];
        java.util.Arrays.fill(five, place);
        double noise = ModernTerrainShaper.depthNoise(depth, x * 4, z * 4);
        return new Cell(mean(five, noise, amplified, 0, 1), null, noise, amplified);
    }

    /**
     * The depth that single biome lookups go by ({@code RandomState}'s sampler: /locate, the biome check of structures). They lie far apart and ask for the depth
     * only to tell the biomes of caves from those above, so the biome of the place itself has to do: the mean's 25 biomes a lookup would make a long search take
     * minutes. Land, and the biomes of a chunk, are made with the mean.
     */
    public static DensityFunction forLookups(DensityFunction depth) {
        boolean[] found = {false};
        var lone = depth.mapAll(f -> {
            if (!(f instanceof Mixed m)) return f;
            found[0] = true;
            return new Mixed(m.own, m.offset, m.factor, m.part, m.ground, true, m.blend);
        });
        return found[0] ? lone : depth;
    }

    /** Reads only the 25 places of the mean: the height of the land is asked for at places far apart too. */
    private Cell make(int x, int z) {
        int inX = Math.floorMod(x, TILE), inZ = Math.floorMod(z, TILE);
        Place[] one = inX >= REACH && inZ >= REACH && inX < TILE - REACH && inZ < TILE - REACH ? tile(read, x, z, Place[]::new) : null;
        var five = new Place[25];
        int old = 0;
        for (int k = 0; k < 25; k++) {
            int px = x + k % 5 - REACH, pz = z + k / 5 - REACH;
            if ((five[k] = one != null ? read(one, px, pz) : read(px, pz)).old()) old++;
        }
        if (old == 0) return GAME;
        double noise = ModernTerrainShaper.depthNoise(depth, x * 4, z * 4);
        return old == 25 ? new Cell(mean(five, noise, amplified, 0, 1), null, noise, amplified) : new Cell(null, five, noise, amplified);
    }

    /**
     * The old generator's mean over the 5x5 quarts around a place: near ones and low ones count more, higher ones than the place's own half. The game's land counts
     * with its height here, as a number of the old kind.
     */
    private static Land mean(Place[] near, double noise, boolean amplified, double offset, double factor) {
        double zero = ModernTerrainShaper.centre(0, noise), one = ModernTerrainShaper.centre(1, noise) - zero;
        double modern = Math.max(LOWEST, ((offset * 128 + 128) / 8 - zero) / one);
        double here = near[12].old() ? height(near[12], amplified) : modern;
        double heights = 0, relief = 0, olds = 0, all = 0;
        for (int k = 0; k < 25; k++) {
            Place p = near[k];
            double h = p.old() ? height(p, amplified) : modern;
            int dx = k % 5 - 2, dz = k / 5 - 2;
            double weight = 10 / Math.sqrt(dx * dx + dz * dz + 0.2) / (Math.max(LOWEST, h) + 2);
            if (h > here) weight /= 2;
            all += weight;
            if (!p.old()) continue;
            double v = amplified && p.height > 0 ? 1 + p.variation * 4 : p.variation;
            olds += weight;
            heights += weight * h;
            relief += weight * (v * 0.9 + 0.1);
        }
        double old = olds / all, own = 1 - old;
        double mine = Mth.clamp(((zero + heights / olds * one) * 8 - 128) / 128, MIN_OFFSET, MAX_OFFSET);
        double narrow = relief / all + own * 0.75 / factor;
        return new Land(old, old * mine + own * offset, Mth.clamp(0.75 / Math.max(0.01, narrow), MIN_FACTOR, Math.max(MAX_FACTOR, factor)));
    }

    private static double height(Place p, boolean amplified) {
        return amplified && p.height > 0 ? 1 + p.height * 2 : p.height;
    }

    // ------------------------------------------------------------------ the game's density

    private enum Part { OFFSET, FACTOR, JAGGEDNESS }

    /**
     * One of the three functions the game's land is made of, with the old ground in it; {@code offset} and {@code factor}: the game's own; {@code alone}: {@link #forLookups};
     * {@code blend}: the game's blend_alpha, which a chunk replaces by its own. The context cannot be asked for it: the flat cache fills itself without a blender.
     */
    private record Mixed(DensityFunction own, DensityFunction offset, DensityFunction factor, Part part, OldGround ground, boolean alone, DensityFunction blend) implements DensityFunction {
        @Override
        public double compute(FunctionContext at) {
            int x = at.blockX() >> 2, z = at.blockZ() >> 2;
            Cell cell = alone ? ground.alone(x, z) : ground.at(x, z);
            double part = cell == null ? 0 : ground.explored.part(x, z);
            if (part == 0) return own.compute(at);
            Land land = cell.land != null ? cell.land : cell.with(offset.compute(at), factor.compute(at));
            double mine = own.compute(at);
            // beside chunks of a world from before 1.18 the game leads its land over to theirs
            double alpha = blend.compute(at);
            return Mth.lerp(alpha * part, mine, switch (this.part) {
                case OFFSET -> land.offset;
                case FACTOR -> land.factor;
                case JAGGEDNESS -> mine * (1 - land.old);
            });
        }

        @Override
        public void fillArray(double[] array, ContextProvider provider) {
            provider.fillAllDirectly(array, this);
        }

        @Override
        public DensityFunction mapAll(Visitor visitor) {
            return visitor.apply(new Mixed(own.mapAll(visitor), offset.mapAll(visitor), factor.mapAll(visitor), part, ground, alone, blend.mapAll(visitor)));
        }

        @Override
        public double minValue() {
            return Math.min(own.minValue(), part == Part.OFFSET ? MIN_OFFSET : part == Part.FACTOR ? MIN_FACTOR : 0);
        }

        @Override
        public double maxValue() {
            return Math.max(own.maxValue(), part == Part.OFFSET ? MAX_OFFSET : part == Part.FACTOR ? MAX_FACTOR : 0);
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return own.codec();
        }
    }

    /** Whether the settings' land is the amplified one, which the old game had too. */
    static boolean amplified(NoiseGeneratorSettings settings, HolderGetter<DensityFunction> functions) {
        return new Wiring(functions, "overworld_amplified", null).in(settings);
    }

    /** The settings with the old ground in their land; null for land that is not made of the game's own offset and factor (a data pack's). */
    public static NoiseGeneratorSettings wire(NoiseGeneratorSettings settings, HolderGetter<DensityFunction> functions, OldGround ground) {
        for (String land : new String[] {"overworld", "overworld_large_biomes", "overworld_amplified"}) {
            var wiring = new Wiring(functions, land, ground);
            var router = settings.noiseRouter().mapAll(wiring);
            if (!wiring.found.contains(Part.OFFSET) || !wiring.found.contains(Part.FACTOR)) continue;
            return new NoiseGeneratorSettings(settings.noiseSettings(), settings.defaultBlock(), settings.defaultFluid(), router, settings.surfaceRule(), settings.spawnTarget(),
                    settings.seaLevel(), settings.disableMobGeneration(), settings.aquifersEnabled(), settings.oreVeinsEnabled(), settings.useLegacyRandomSource());
        }
        return null;
    }

    /** Puts {@link Mixed} around the registered offset, factor and jaggedness, wherever the router names them. */
    private static final class Wiring implements DensityFunction.Visitor {
        final java.util.Set<Part> found = java.util.EnumSet.noneOf(Part.class);
        private final Map<DensityFunction, Part> parts = new HashMap<>();
        private final OldGround ground;

        Wiring(HolderGetter<DensityFunction> functions, String land, OldGround ground) {
            this.ground = ground;
            boolean clear = true;
            for (Part part : Part.values()) {
                var name = Identifier.withDefaultNamespace(land + "/" + part.name().toLowerCase(java.util.Locale.ROOT));
                // a router's functions are rebuilt from the inside as they are visited: the registered one is compared in the same form
                var f = functions.get(ResourceKey.create(Registries.DENSITY_FUNCTION, name));
                clear &= part == Part.JAGGEDNESS && f.isEmpty() || f.isPresent() && parts.putIfAbsent(f.get().value().mapAll(d -> d), part) == null;
            }
            // one of them missing, or two alike (a data pack's constants), which cannot be told apart in the router: the pack's own land
            if (!clear) parts.clear();
        }

        private DensityFunction of(Part part) {
            for (var e : parts.entrySet()) if (e.getValue() == part) return e.getKey();
            throw new IllegalStateException("no " + part);
        }

        boolean in(NoiseGeneratorSettings settings) {
            settings.noiseRouter().mapAll(this);
            return found.contains(Part.OFFSET);
        }

        @Override
        public DensityFunction apply(DensityFunction f) {
            if (!(f instanceof DensityFunctions.HolderHolder holder)) return f;
            Part part = parts.get(holder.function().value());
            if (part == null) return f;
            found.add(part);
            return ground == null ? f : DensityFunctions.flatCache(DensityFunctions.cache2d(new Mixed(holder.function().value(), of(Part.OFFSET), of(Part.FACTOR), part, ground, false,
                    DensityFunctions.blendAlpha())));
        }
    }
}
