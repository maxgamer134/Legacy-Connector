package legacyconnector.v1_7_10.net.minecraft.world.biome;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.IntCache;

/** 1.7.10 biome provider over a GenLayer stack. Mods subclass it for their world types. */
public class WorldChunkManager {
    public GenLayer genBiomes;
    public GenLayer biomeIndexLayer;
    /** Vanilla's private {@code biomeCache} (mods read it reflectively and build {@code BiomeCache.Block}s from it: Tropicraft's world generator). */
    private final BiomeCache biomeCache = new BiomeCache(this);
    /**
     * Forge: the biomes new chunk managers let the player spawn in (mods add theirs or replace the list). A vanilla biome that has no
     * instance yet (null) is left out instead of failing every chunk of the world.
     */
    public static ArrayList<BiomeGenBase> allowedBiomes = new ArrayList<>(java.util.stream.Stream.of(BiomeGenBase.forest, BiomeGenBase.plains, BiomeGenBase.taiga,
            BiomeGenBase.taigaHills, BiomeGenBase.forestHills, BiomeGenBase.jungle, BiomeGenBase.jungleHills).filter(java.util.Objects::nonNull).toList());
    /** The biomes the player may spawn in (a copy of {@link #allowedBiomes} when the manager is made). */
    public List<BiomeGenBase> biomesToSpawnIn = mcc$allowed();

    private static List<BiomeGenBase> mcc$allowed() {
        List<BiomeGenBase> out = new ArrayList<>();
        if (allowedBiomes != null) for (BiomeGenBase b : allowedBiomes) if (b != null) out.add(b);
        return out;
    }

    /** Whether a mod's manager with its own {@link #getTemperatureAtHeight} was made: the weather is not asked about before. */
    public static volatile boolean mcc$ownTemperature;
    private static final ClassValue<Boolean> MCC_OWN_TEMPERATURE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "getTemperatureAtHeight", float.class, int.class) != WorldChunkManager.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether this manager's class answers {@link #getTemperatureAtHeight} itself. */
    public final boolean mcc$hasOwnTemperature() {
        return MCC_OWN_TEMPERATURE.get(getClass());
    }

    protected WorldChunkManager() {
        if (mcc$hasOwnTemperature()) mcc$ownTemperature = true;
    }

    public WorldChunkManager(long seed, WorldType worldType) {
        this();
        if (worldType == null) worldType = WorldType.DEFAULT;
        GenLayer[] layers = getModdedBiomeGenerators(worldType, seed, GenLayer.initializeAllBiomeGenerators(seed, worldType));
        this.genBiomes = layers[0];
        this.biomeIndexLayer = layers[1];
    }

    public WorldChunkManager(World world) {
        this(world == null ? 0L : world.getSeed(), WorldType.DEFAULT);
    }

    /**
     * Forge 1.7.10: lets mods replace the biome layers of a world type ({@code WorldTypeEvent.InitBiomeGens} on the terrain bus). A mod
     * dimension built on {@code new WorldChunkManager(seed, itsWorldType)} gets its own biomes only through this (CandyCraft's
     * TerrainCatcher swaps in its candy layers): without the event it got the overworld's biomes, their grass colours and terrain.
     */
    public GenLayer[] getModdedBiomeGenerators(WorldType worldType, long seed, GenLayer[] original) {
        return legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen.getModdedBiomeGenerators(worldType, seed, original);
    }

    public List<BiomeGenBase> getBiomesToSpawnIn() {
        return biomesToSpawnIn;
    }

    /**
     * Single-column lookups read a 16x16 block of columns computed once, like vanilla's BiomeCache did. Evaluating the layer
     * stack for one column costs about as much as for a whole block, and the modern biome source asks per 4x4 cell.
     */
    private final java.util.Map<Long, BiomeGenBase[]> mcc$columnCache = new java.util.HashMap<>();
    private static final int MCC$CACHED_BLOCKS = 2048;

    /**
     * A layer's ids, one caller at a time: layers may keep their arrays in fields, 1.7.10 asked them on the server thread only. The lock is the innermost
     * one: a layer asks other layers, never the world or the manager, so no order with the generator's locks matters. The one place that runs a manager's
     * method under it ({@link #mcc$cacheArea}) has the manager's own lock by then. A copy, since a layer may hand out its own array.
     */
    private int[] mcc$ids(GenLayer layer, int x, int z, int w, int h) {
        synchronized (mcc$columnCache) {
            return GenLayer.mcc$randoms.area(layer, mcc$columnCache, x, z, w, h, () -> layer.getInts(x, z, w, h).clone());
        }
    }

    /**
     * The biomes of a 16x16 area for a biome cache, the same whatever was asked before (a mod's manager asks its layers itself). While randoms are exchanged
     * nobody else may ask the layers: the manager's lock, then that of {@link #mcc$ids}, as a manager with synchronized methods takes them. Without randoms
     * no lock is held around the mod's method.
     */
    final BiomeGenBase[] mcc$cacheArea(int x, int z) {
        return GenLayer.mcc$randoms.area(this, this, mcc$columnCache, x, z, 16, 16, () -> getBiomeGenAt(null, x, z, 16, 16, false));
    }

    private static final ClassValue<Boolean> MCC_OWN_CHUNKS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(type, "loadBlockGeneratorData", BiomeGenBase[].class, int.class, int.class, int.class, int.class)
                    && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(type, "getBiomeGenAt", int.class, int.class);
        }
    };

    /**
     * Whether a mod's manager answers the generators itself ({@link #loadBlockGeneratorData}) and leaves the question for one column to the game. The old
     * generators wrote what they were answered into the chunk, and the world answered from the chunk: those are the biomes of its land.
     */
    public final boolean mcc$hasOwnChunks() {
        return MCC_OWN_CHUNKS.get(getClass());
    }

    /**
     * What the manager tells a generator for a chunk (index {@code z << 4 | x}); where it says nothing there, its answer for the column. The caller holds
     * the manager's lock.
     */
    public final BiomeGenBase[] mcc$chunkArea(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        BiomeGenBase[] said = GenLayer.mcc$randoms.area(this, this, mcc$columnCache, x0, z0, 16, 16, () -> loadBlockGeneratorData(new BiomeGenBase[256], x0, z0, 16, 16));
        BiomeGenBase[] out = new BiomeGenBase[256];
        for (int i = 0; i < 256; i++) {
            out[i] = said != null && i < said.length ? said[i] : null;
            if (out[i] == null) out[i] = getBiomeGenAt(x0 + (i & 15), z0 + (i >> 4));
        }
        return out;
    }

    public BiomeGenBase getBiomeGenAt(int x, int z) {
        long key = ((long) (x >> 4) << 32) | ((z >> 4) & 0xFFFFFFFFL);
        BiomeGenBase[] block;
        synchronized (mcc$columnCache) {
            block = mcc$columnCache.get(key);
            if (block == null) {
                if (mcc$columnCache.size() >= MCC$CACHED_BLOCKS) mcc$columnCache.clear();
                // through the method a mod's manager overrides, as BiomeCache asked it: a manager with layers of its own has none here
                block = getBiomeGenAt(null, x & ~15, z & ~15, 16, 16, false);
                mcc$columnCache.put(key, block);
            }
        }
        return block[(z & 15) * 16 + (x & 15)];
    }

    public BiomeGenBase[] getBiomesForGeneration(BiomeGenBase[] out, int x, int z, int w, int h) {
        IntCache.resetIntCache();
        if (out == null || out.length < w * h) out = new BiomeGenBase[w * h];
        int[] ids = mcc$ids(genBiomes, x, z, w, h);
        for (int i = 0; i < w * h; i++) out[i] = BiomeGenBase.mcc$biomeOrOcean(ids[i]);
        return out;
    }

    public BiomeGenBase[] loadBlockGeneratorData(BiomeGenBase[] out, int x, int z, int w, int h) {
        return getBiomeGenAt(out, x, z, w, h, true);
    }

    public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
        if (out == null || out.length < w * h) out = new BiomeGenBase[w * h];
        int[] ids = mcc$ids(biomeIndexLayer, x, z, w, h);
        for (int i = 0; i < w * h; i++) out[i] = BiomeGenBase.mcc$biomeOrOcean(ids[i]);
        return out;
    }

    public float[] getRainfall(float[] out, int x, int z, int w, int h) {
        if (out == null || out.length < w * h) out = new float[w * h];
        int[] ids = mcc$ids(biomeIndexLayer, x, z, w, h);
        for (int i = 0; i < w * h; i++) out[i] = Math.min(1.0F, BiomeGenBase.mcc$biomeOrOcean(ids[i]).getIntRainfall() / 65536.0F);
        return out;
    }

    /** 1.2.5 {@code getTemperatures(out, x, z, w, h)}: the base temperature of the biome of each column of the rectangle (index {@code x + z * w}), 0.0 to 2.0. */
    public float[] getTemperatures(float[] out, int x, int z, int w, int h) {
        if (out == null || out.length < w * h) out = new float[w * h];
        BiomeGenBase[] biomes = getBiomesForGeneration(null, x, z, w, h);
        for (int i = 0; i < w * h; i++) out[i] = biomes[i] == null ? 0.5F : Math.max(0.0F, Math.min(2.0F, biomes[i].temperature));
        return out;
    }

    public float getTemperatureAtHeight(float temperature, int height) {
        return temperature;
    }

    public boolean areBiomesViable(int x, int z, int radius, List<?> allowed) {
        int x0 = x - radius >> 2;
        int z0 = z - radius >> 2;
        int x1 = x + radius >> 2;
        int z1 = z + radius >> 2;
        int[] ids = mcc$ids(genBiomes, x0, z0, x1 - x0 + 1, z1 - z0 + 1);
        for (int id : ids) if (!allowed.contains(BiomeGenBase.mcc$biomeOrOcean(id))) return false;
        return true;
    }

    /**
     * A random position (y 0) within {@code range} blocks whose biome is one of {@code biomes}, sampled every 4 blocks; each
     * match replaces the previous one with probability 1/(matches so far + 1), as 1.7.10 chose village and stronghold spots.
     * Null if none matches.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findBiomePosition(int x, int z, int range, List biomes, java.util.Random random) {
        IntCache.resetIntCache();
        int x0 = x - range >> 2;
        int z0 = z - range >> 2;
        int x1 = x + range >> 2;
        int z1 = z + range >> 2;
        int w = x1 - x0 + 1;
        int h = z1 - z0 + 1;
        // without a layer stack (the world view, a mod's subclass) the biomes come from getBiomeGenAt
        int[] ids = genBiomes == null ? null : mcc$ids(genBiomes, x0, z0, w, h);
        legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition found = null;
        int matches = 0;
        for (int i = 0; i < w * h; i++) {
            BiomeGenBase biome = ids != null ? BiomeGenBase.mcc$biomeOrOcean(ids[i]) : getBiomeGenAt(x0 + i % w << 2, z0 + i / w << 2);
            if (biomes.contains(biome) && (found == null || random.nextInt(matches + 1) == 0)) {
                found = new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x0 + i % w << 2, 0, z0 + i / w << 2);
                matches++;
            }
        }
        return found;
    }

    public void cleanupCache() {
    }

    /** A world's biomes as a chunk manager (World.getWorldChunkManager): every query reads the actual biomes. Like the original manager it never asks the
     * world provider: a provider that names biomes itself asks its manager for the rest. */
    public static final class WorldView extends WorldChunkManager {
        private final World world;

        public WorldView(World world) {
            this.world = world;
        }

        @Override
        public BiomeGenBase getBiomeGenAt(int x, int z) {
            return world.getBiomeGenForCoordsBody(x, z);
        }

        @Override
        public BiomeGenBase[] getBiomesForGeneration(BiomeGenBase[] out, int x, int z, int w, int h) {
            if (out == null || out.length < w * h) out = new BiomeGenBase[w * h];
            for (int i = 0; i < h; i++) for (int j = 0; j < w; j++) out[j + i * w] = world.getBiomeGenForCoordsBody((x + j) << 2, (z + i) << 2);
            return out;
        }

        @Override
        public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
            if (out == null || out.length < w * h) out = new BiomeGenBase[w * h];
            for (int i = 0; i < h; i++) for (int j = 0; j < w; j++) out[j + i * w] = world.getBiomeGenForCoordsBody(x + j, z + i);
            return out;
        }

        @Override
        public float[] getRainfall(float[] out, int x, int z, int w, int h) {
            if (out == null || out.length < w * h) out = new float[w * h];
            BiomeGenBase[] biomes = getBiomeGenAt(null, x, z, w, h, false);
            for (int i = 0; i < w * h; i++) out[i] = Math.min(1.0F, biomes[i].getIntRainfall() / 65536.0F);
            return out;
        }

        @Override
        public boolean areBiomesViable(int x, int z, int radius, List<?> allowed) {
            for (int dx = -radius; dx <= radius; dx += 4) {
                for (int dz = -radius; dz <= radius; dz += 4) {
                    if (!allowed.contains(world.getBiomeGenForCoordsBody(x + dx, z + dz))) return false;
                }
            }
            return true;
        }
    }
}
