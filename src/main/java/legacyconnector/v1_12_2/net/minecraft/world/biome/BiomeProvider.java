package legacyconnector.v1_12_2.net.minecraft.world.biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * 1.12.2 biome source. The provider of a modern world answers from the world's own biome source (the biomes the modern generator
 * places, as their 1.12 counterparts); a mod's own subclass overrides what it computes itself.
 */
public class BiomeProvider {
    /** The biomes the first spawn point is looked for in; mods add and remove some ({@code BiomeManager.addSpawnBiome}) or edit the list themselves. */
    public static List<Biome> allowedBiomes = new ArrayList<>(java.util.stream.Stream.of(legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST,
            legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA,
            legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA_HILLS, legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST_HILLS,
            legacyconnector.v1_12_2.net.minecraft.init.Biomes.JUNGLE, legacyconnector.v1_12_2.net.minecraft.init.Biomes.JUNGLE_HILLS)
            .filter(java.util.Objects::nonNull).toList());

    private final legacyconnector.v1_12_2.net.minecraft.world.World world;
    private final List<Biome> biomesToSpawnIn = new ArrayList<>();
    /** The 1:4 and per-block biome layers of a mod's layer-based provider (null: answered from the world or the subclass). */
    protected legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer genBiomes;
    protected legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer biomeIndexLayer;
    protected final BiomeCache biomeCache = new BiomeCache(this);
    /** The customized world settings the layers were built with (null for other world types). */
    private legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorSettings settings;

    /** Whether a mod's manager with its own {@link #getTemperatureAtHeight} was made: the weather is not asked about before. */
    public static volatile boolean mcc$ownTemperature;
    private static final ClassValue<Boolean> MCC_OWN_TEMPERATURE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return Declared.publicOwner(type, "getTemperatureAtHeight", float.class, int.class) != BiomeProvider.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether this manager's class answers {@link #getTemperatureAtHeight} itself. */
    public final boolean mcc$hasOwnTemperature() {
        return MCC_OWN_TEMPERATURE.get(getClass());
    }

    protected BiomeProvider() {
        if (mcc$hasOwnTemperature()) mcc$ownTemperature = true;
        this.world = null;
        biomesToSpawnIn.addAll(allowedBiomes);
    }

    /** A layer-based provider of a world type, as 1.12 built it (mod world types extend this). */
    public BiomeProvider(legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo info) {
        this(info == null ? 0L : info.getSeed(), info == null ? legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEFAULT : info.getTerrainType(),
                info == null ? "" : info.getGeneratorOptions());
    }

    /** Private in 1.12, public in 1.8. */
    public BiomeProvider(long seed, legacyconnector.v1_12_2.net.minecraft.world.WorldType worldType, String options) {
        this();
        try {
            var settings = worldType == legacyconnector.v1_12_2.net.minecraft.world.WorldType.CUSTOMIZED && options != null && !options.isEmpty()
                    ? legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorSettings.Factory.jsonToFactory(options).build() : null;
            this.settings = settings;
            var type = worldType == null ? legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEFAULT : worldType;
            var layers = legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer.initializeAllBiomeGenerators(seed, type, settings);
            layers = getModdedBiomeGenerators(type, seed, layers);
            this.genBiomes = layers[0];
            this.biomeIndexLayer = layers[1];
        } catch (RuntimeException | LinkageError e) {
            // no layers: answered like a provider without a world (plains)
        }
    }

    private BiomeProvider(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        this.world = world;
        biomesToSpawnIn.addAll(allowedBiomes);
    }

    /** Whether this provider only repeats what its world's modern generator says. */
    public boolean mcc$asksItsWorld() {
        return world != null;
    }

    /** The provider of a world (its biomes come from the modern generator). */
    public static BiomeProvider mcc$of(legacyconnector.v1_12_2.net.minecraft.world.World world) {
        return new BiomeProvider(world);
    }

    public List<Biome> getBiomesToSpawnIn() {
        return biomesToSpawnIn;
    }

    public Biome getBiome(BlockPos pos) {
        return getBiome(pos, null);
    }

    public Biome getBiome(BlockPos pos, Biome defaultBiome) {
        if (world == null && (biomeIndexLayer != null || overrides("getBiomes", Biome[].class, int.class, int.class, int.class, int.class, boolean.class))) {
            // 1.12: biomeCache.getBiome -> getBiomes(..., false), which a mod's provider overrides (The Midnight samples its own layers there)
            synchronized (this) {
                return biomeCache.getBiome(pos.getX(), pos.getZ(), defaultBiome);
            }
        }
        if (world == null && overrides("getBiomesForGeneration", Biome[].class, int.class, int.class, int.class, int.class)) {
            Biome[] one = getBiomesForGeneration(new Biome[1], pos.getX() >> 2, pos.getZ() >> 2, 1, 1);
            if (one != null && one.length > 0 && one[0] != null) return one[0];
        }
        Biome b = world == null ? null : world.mcc$generatorBiome(pos.getX(), world.getSeaLevel(), pos.getZ());
        return b != null ? b : defaultBiome != null ? defaultBiome : legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS;
    }

    private final java.util.Map<String, Boolean> mcc$overrides = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether a subclass (a mod's provider) overrides the named method of this class. */
    private boolean overrides(String name, Class<?>... params) {
        return mcc$overrides.computeIfAbsent(name, n -> {
            try {
                return Declared.publicOwner(getClass(), n, params) != BiomeProvider.class;
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        });
    }

    /**
     * A layer's ids, one caller at a time: layers may keep their arrays in fields (TerraFirmaCraft's river mix), 1.12 asked them on the server thread only.
     * The biome source holds the same lock. A copy, since such a layer hands out its own array.
     */
    private synchronized int[] mcc$ids(legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer layer, int x, int z, int width, int length) {
        return legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer.mcc$randoms.area(layer, this, x, z, width, length,
                () -> layer.getInts(x, z, width, length).clone());
    }

    /** 1.8: the rainfall (0 to 1) of each block of an area. */
    public float[] getRainfall(float[] listToReuse, int x, int z, int width, int length) {
        if (listToReuse == null || listToReuse.length < width * length) listToReuse = new float[width * length];
        Biome[] biomes = getBiomes(null, x, z, width, length, false);
        for (int i = 0; i < width * length; i++) listToReuse[i] = biomes[i] == null ? 0.0F : Math.min(1.0F, biomes[i].getRainfall());
        return listToReuse;
    }

    public float getTemperatureAtHeight(float temperature, int height) {
        return temperature;
    }

    public Biome[] getBiomesForGeneration(Biome[] biomes, int x, int z, int width, int height) {
        // the 1:4 scale grid generators sample terrain with
        if (biomes == null || biomes.length < width * height) biomes = new Biome[width * height];
        if (world == null && genBiomes != null) {
            int[] ids = mcc$ids(genBiomes, x, z, width, height);
            for (int i = 0; i < width * height; i++) biomes[i] = Biome.getBiome(ids[i], legacyconnector.v1_12_2.net.minecraft.init.Biomes.DEFAULT);
            return biomes;
        }
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) biomes[j * width + i] = getBiome(new BlockPos((x + i) << 2, 0, (z + j) << 2));
        }
        return biomes;
    }

    public Biome[] getBiomes(Biome[] oldBiomeList, int x, int z, int width, int depth) {
        return getBiomes(oldBiomeList, x, z, width, depth, true);
    }

    public Biome[] getBiomes(Biome[] listToReuse, int x, int z, int width, int length, boolean cacheFlag) {
        if (listToReuse == null || listToReuse.length < width * length) listToReuse = new Biome[width * length];
        if (world == null && biomeIndexLayer != null) {
            if (cacheFlag && width == 16 && length == 16 && (x & 15) == 0 && (z & 15) == 0) {
                synchronized (this) {
                    System.arraycopy(biomeCache.getCachedBiomes(x, z), 0, listToReuse, 0, width * length);
                }
                return listToReuse;
            }
            int[] ids = mcc$ids(biomeIndexLayer, x, z, width, length);
            for (int i = 0; i < width * length; i++) listToReuse[i] = Biome.getBiome(ids[i], legacyconnector.v1_12_2.net.minecraft.init.Biomes.DEFAULT);
            return listToReuse;
        }
        for (int j = 0; j < length; j++) {
            for (int i = 0; i < width; i++) listToReuse[j * width + i] = getBiome(new BlockPos(x + i, 0, z + j));
        }
        return listToReuse;
    }

    /** Whether every biome within {@code radius} blocks, sampled every 4 blocks, is one of {@code allowed}. */
    public boolean areBiomesViable(int x, int z, int radius, List<Biome> allowed) {
        int x0 = x - radius >> 2;
        int z0 = z - radius >> 2;
        int width = (x + radius >> 2) - x0 + 1;
        int length = (z + radius >> 2) - z0 + 1;
        Biome[] here = getBiomesForGeneration(null, x0, z0, width, length);
        for (int i = 0; i < width * length; ++i) if (!allowed.contains(here[i])) return false;
        return true;
    }

    /** A random one of the places within {@code range} blocks, sampled every 4 blocks row by row, whose biome is one of {@code biomes}; null when none is. */
    public BlockPos findBiomePosition(int x, int z, int range, List<Biome> biomes, Random random) {
        int x0 = x - range >> 2;
        int z0 = z - range >> 2;
        int width = (x + range >> 2) - x0 + 1;
        int length = (z + range >> 2) - z0 + 1;
        Biome[] here = getBiomesForGeneration(null, x0, z0, width, length);
        BlockPos found = null;
        int count = 0;
        for (int i = 0; i < width * length; ++i) {
            if (biomes.contains(here[i]) && (found == null || random.nextInt(count + 1) == 0)) {
                found = new BlockPos(x0 + i % width << 2, 0, z0 + i / width << 2);
                count++;
            }
        }
        return found;
    }

    public void cleanupCache() {
        biomeCache.cleanupCache();
    }

    /** Forge: lets mods replace the biome layers of a world type (WorldTypeEvent.InitBiomeGens on the terrain bus). */
    public legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer[] getModdedBiomeGenerators(legacyconnector.v1_12_2.net.minecraft.world.WorldType worldType,
            long seed, legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer[] original) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.WorldTypeEvent.InitBiomeGens(worldType, seed, original);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
        return event.getNewBiomeGens();
    }

    /** Whether the customized world has one biome everywhere. */
    public boolean isFixedBiome() {
        return settings != null && settings.fixedBiome >= 0;
    }

    public Biome getFixedBiome() {
        return isFixedBiome() ? Biome.getBiomeForId(settings.fixedBiome) : null;
    }
}
