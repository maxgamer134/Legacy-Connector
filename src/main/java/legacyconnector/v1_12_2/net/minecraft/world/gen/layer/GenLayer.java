package legacyconnector.v1_12_2.net.minecraft.world.gen.layer;

import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;

/**
 * 1.12.2 biome layer: produces an int map (biome ids, or climate/land codes in early layers) for an area, from its parent layer and
 * a deterministic per-position random (the same LCG as vanilla, so mods' layer stacks give the same maps). Mods build their
 * world shapes by chaining these.
 */
public abstract class GenLayer {
    private static final long MUL = 6364136223846793005L;
    private static final long ADD = 1442695040888963407L;

    /** For the layers of mods that go on drawing from a random of their own (LayerRandoms). */
    public static final org.kylebeep.legacyconnector.core.worldgen.LayerRandoms mcc$randoms = new org.kylebeep.legacyconnector.core.worldgen.LayerRandoms(
            GenLayer.class, l -> ((GenLayer) l).worldGenSeed * 31 + ((GenLayer) l).baseSeed);

    private long worldGenSeed;
    protected GenLayer parent;
    /**
     * The layer's position random, per thread: 1.12 sampled the biome layers on the server thread only, and a layer shared by
     * generation threads (parallel chunk generation, biome lookups) must not mix their sequences. Mods reach it only through
     * {@link #initChunkSeed}, {@link #nextInt} and {@link #nextLong}.
     */
    private final ThreadLocal<ChunkSeed> mcc$chunkSeed = ThreadLocal.withInitial(ChunkSeed::new);
    /** The one of the thread that asked last: mostly the same thread again, and looking a thread local up was half the time of reading a map. */
    private ChunkSeed mcc$lastSeed;

    private static final class ChunkSeed {
        final Thread thread = Thread.currentThread();
        long value;
    }

    private ChunkSeed mcc$chunkSeed() {
        ChunkSeed last = mcc$lastSeed; // another thread may set it at any time: read once
        if (last != null && last.thread == Thread.currentThread()) return last;
        return mcc$lastSeed = mcc$chunkSeed.get();
    }
    protected long baseSeed;

    public GenLayer(long seed) {
        this.baseSeed = seed;
        for (int i = 0; i < 3; i++) {
            baseSeed *= baseSeed * MUL + ADD;
            baseSeed += seed;
        }
    }

    /** A biome's 1.12 numeric id (vanilla's ids for the vanilla biomes). */
    protected static int id(Biome biome) {
        return Biome.getIdForBiome(biome);
    }

    /**
     * The vanilla 1.12 overworld biome stack: index 0 is the 1:4 biome map (generation), 1 the per-block map; Forge's
     * InitBiomeGens event may replace them (mod world types call this and pass their own biome layer through the world type).
     */
    public static GenLayer[] initializeAllBiomeGenerators(long seed, WorldType worldType,
            legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorSettings settings) {
        return mcc$stack(seed, worldType, settings, null, null);
    }

    /**
     * The same stack with its beginning and its rivers from outside, for the old biome map over the modern overworld (core/worldgen/OldBiomeMap).
     *
     * @param mcc$climates the land and climate cells in the place of all layers before the climate edges, null for the original ones
     * @param mcc$rivers the river map laid over the biomes, null for the original one
     */
    public static GenLayer[] mcc$stack(long seed, WorldType worldType, legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorSettings settings,
            GenLayer mcc$climates, GenLayer mcc$rivers) {
        GenLayer layer = new GenLayerIsland(1L);
        layer = new GenLayerFuzzyZoom(2000L, layer);
        layer = new GenLayerAddIsland(1L, layer);
        layer = new GenLayerZoom(2001L, layer);
        layer = new GenLayerAddIsland(2L, layer);
        layer = new GenLayerAddIsland(50L, layer);
        layer = new GenLayerAddIsland(70L, layer);
        layer = new GenLayerRemoveTooMuchOcean(2L, layer);
        layer = new GenLayerAddSnow(2L, layer);
        layer = new GenLayerAddIsland(3L, layer);
        if (mcc$climates != null) layer = mcc$climates;
        layer = new GenLayerEdge(2L, layer, GenLayerEdge.Mode.COOL_WARM);
        layer = new GenLayerEdge(2L, layer, GenLayerEdge.Mode.HEAT_ICE);
        layer = new GenLayerEdge(3L, layer, GenLayerEdge.Mode.SPECIAL);
        layer = new GenLayerZoom(2002L, layer);
        layer = new GenLayerZoom(2003L, layer);
        layer = new GenLayerAddIsland(4L, layer);
        layer = new GenLayerAddMushroomIsland(5L, layer);
        layer = new GenLayerDeepOcean(4L, layer);
        GenLayer land = GenLayerZoom.magnify(1000L, layer, 0);
        int biomeSize = 4;
        int riverSize = biomeSize;
        if (settings != null) {
            biomeSize = settings.biomeSize;
            riverSize = settings.riverSize;
        }
        if (worldType == WorldType.LARGE_BIOMES) biomeSize = 6;
        biomeSize = getModdedBiomeSize(worldType, biomeSize);
        GenLayer riverInit = GenLayerZoom.magnify(1000L, land, 0);
        riverInit = new GenLayerRiverInit(100L, riverInit);
        GenLayer biomes = worldType.getBiomeLayer(seed, land, settings);
        GenLayer hillsInput = GenLayerZoom.magnify(1000L, riverInit, 2);
        GenLayer hills = new GenLayerHills(1000L, biomes, hillsInput);
        GenLayer rivers = GenLayerZoom.magnify(1000L, riverInit, 2);
        rivers = GenLayerZoom.magnify(1000L, rivers, riverSize);
        rivers = new GenLayerRiver(1L, rivers);
        rivers = new GenLayerSmooth(1000L, rivers);
        hills = new GenLayerRareBiome(1001L, hills);
        for (int k = 0; k < biomeSize; ++k) {
            hills = new GenLayerZoom(1000 + k, hills);
            if (k == 0) hills = new GenLayerAddIsland(3L, hills);
            if (k == 1 || biomeSize == 1) hills = new GenLayerShore(1000L, hills);
        }
        GenLayer smooth = new GenLayerSmooth(1000L, hills);
        GenLayer mix = new GenLayerRiverMix(100L, smooth, mcc$rivers != null ? mcc$rivers : rivers);
        GenLayer voronoi = new GenLayerVoronoiZoom(10L, mix);
        mix.initWorldGenSeed(seed);
        voronoi.initWorldGenSeed(seed);
        if (mcc$rivers != null) riverInit.initWorldGenSeed(seed); // the hills' noise, which the original river map seeds
        return new GenLayer[] {mix, voronoi, mix};
    }

    /** Forge's WorldTypeEvent.BiomeSize hook: the zoom count of the biome layers (mods' own stacks call it too). */
    public static int getModdedBiomeSize(WorldType worldType, int original) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.WorldTypeEvent.BiomeSize(worldType, original);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
        return event.getNewSize();
    }

    /** The kinds of the layers from this one up, to tell whether a map is still made the same way. */
    public java.util.List<Class<?>> mcc$layers() {
        java.util.List<Class<?>> out = new java.util.ArrayList<>();
        for (GenLayer layer = this; layer != null && out.size() < 1000; layer = layer.parent) out.add(layer.getClass());
        return out;
    }

    public void initWorldGenSeed(long seed) {
        this.worldGenSeed = seed;
        if (parent != null) parent.initWorldGenSeed(seed);
        for (int i = 0; i < 3; i++) {
            worldGenSeed *= worldGenSeed * MUL + ADD;
            worldGenSeed += baseSeed;
        }
    }

    public void initChunkSeed(long x, long z) {
        ChunkSeed seed = mcc$chunkSeed();
        long chunkSeed = worldGenSeed;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += x;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += z;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += x;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += z;
        seed.value = chunkSeed;
    }

    protected int nextInt(int bound) {
        if (bound <= 0) return 0; // an empty weighted list (a mod whose biomes failed to register) must not fail every chunk with / by zero
        ChunkSeed seed = mcc$chunkSeed();
        long chunkSeed = seed.value;
        int i = (int) ((chunkSeed >> 24) % bound);
        if (i < 0) i += bound;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += worldGenSeed;
        seed.value = chunkSeed;
        return i;
    }

    /** Forge: {@link #nextInt} for a long bound (weighted picks over a large total weight). */
    protected long nextLong(long bound) {
        ChunkSeed seed = mcc$chunkSeed();
        long chunkSeed = seed.value;
        long l = (chunkSeed >> 24) % bound;
        if (l < 0) l += bound;
        chunkSeed *= chunkSeed * MUL + ADD;
        chunkSeed += worldGenSeed;
        seed.value = chunkSeed;
        return l;
    }

    public abstract int[] getInts(int x, int z, int width, int depth);

    /** Whether two biome ids are the same kind of biome, by their classes; the mesa plateaus are only like each other. */
    protected static boolean biomesEqualOrMesaPlateau(int a, int b) {
        if (a == b) return true;
        Biome ba = Biome.getBiome(a);
        Biome bb = Biome.getBiome(b);
        if (ba == null || bb == null) return false;
        Biome plateau = legacyconnector.v1_12_2.net.minecraft.init.Biomes.MESA_ROCK;
        Biome plateauClear = legacyconnector.v1_12_2.net.minecraft.init.Biomes.MESA_CLEAR_ROCK;
        if (ba == plateau || ba == plateauClear) return bb == plateau || bb == plateauClear;
        return ba == bb || ba.getBiomeClass() == bb.getBiomeClass();
    }

    protected static boolean isBiomeOceanic(int id) {
        Biome b = Biome.getBiome(id);
        return b == legacyconnector.v1_12_2.net.minecraft.init.Biomes.OCEAN || b == legacyconnector.v1_12_2.net.minecraft.init.Biomes.DEEP_OCEAN
                || b == legacyconnector.v1_12_2.net.minecraft.init.Biomes.FROZEN_OCEAN;
    }

    protected int selectRandom(int... choices) {
        return choices[nextInt(choices.length)];
    }

    protected int selectModeOrRandom(int a, int b, int c, int d) {
        if (b == c && c == d) return b;
        if (a == b && a == c) return a;
        if (a == b && a == d) return a;
        if (a == c && a == d) return a;
        if (a == b && c != d) return a;
        if (a == c && b != d) return a;
        if (a == d && b != c) return a;
        if (b == c && a != d) return b;
        if (b == d && a != c) return b;
        if (c == d && a != b) return c;
        return selectRandom(a, b, c, d);
    }
}
