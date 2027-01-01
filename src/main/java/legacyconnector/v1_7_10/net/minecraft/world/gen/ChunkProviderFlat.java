package legacyconnector.v1_7_10.net.minecraft.world.gen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDungeons;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLakes;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenMineshaft;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenScatteredFeature;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStronghold;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStructure;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage;

/**
 * The superflat generator, for mod dimensions built from a flat preset ({@code "2;7,2x3,2;1;village"}, see {@link FlatGeneratorInfo}): the preset's
 * layers in every chunk, the structures it names, and its lakes, dungeons and biome decoration when populating.
 */
public class ChunkProviderFlat implements IChunkProvider {
    public World worldObj;
    public Random random;
    public Block[] cachedBlockIDs = new Block[256];
    public byte[] cachedBlockMetadata = new byte[256];
    public List structureGenerators = new ArrayList();
    public boolean hasDecoration;
    public boolean hasDungeons;
    public WorldGenLakes waterLakeGenerator;
    public WorldGenLakes lavaLakeGenerator;
    /** The parsed preset (layers, biome, features) the generator was made from. */
    public FlatGeneratorInfo flatWorldGenInfo;

    public ChunkProviderFlat(World world, long seed, boolean mapFeatures, String preset) {
        this.worldObj = world;
        this.flatWorldGenInfo = FlatGeneratorInfo.createFlatGeneratorFromString(preset);
        this.random = new Random(seed);
        Map<String, Map<String, String>> features = this.flatWorldGenInfo.getWorldFeatures();
        if (mapFeatures) {
            if (features.containsKey("village")) {
                Map<String, String> village = features.get("village");
                if (!village.containsKey("size")) village.put("size", "1");
                structureGenerators.add(new MapGenVillage(village));
            }
            if (features.containsKey("biome_1")) structureGenerators.add(new MapGenScatteredFeature(features.get("biome_1")));
            if (features.containsKey("mineshaft")) structureGenerators.add(new MapGenMineshaft(features.get("mineshaft")));
            if (features.containsKey("stronghold")) structureGenerators.add(new MapGenStronghold(features.get("stronghold")));
        }
        this.hasDecoration = features.containsKey("decoration");
        if (features.containsKey("lake")) waterLakeGenerator = new WorldGenLakes(Blocks.water);
        if (features.containsKey("lava_lake")) lavaLakeGenerator = new WorldGenLakes(Blocks.lava);
        this.hasDungeons = features.containsKey("dungeon");
        for (Object o : this.flatWorldGenInfo.getFlatLayers()) {
            FlatLayerInfo layer = (FlatLayerInfo) o;
            for (int y = layer.getMinY(); y < layer.getMinY() + layer.getLayerCount() && y < 256; y++) {
                cachedBlockIDs[y] = layer.func_151536_b();
                cachedBlockMetadata[y] = (byte) layer.getFillBlockMeta();
            }
        }
    }

    @Override
    public Chunk provideChunk(int cx, int cz) {
        Block[] blocks = new Block[65536];
        byte[] meta = new byte[65536];
        for (int y = 0; y < 256; y++) {
            Block block = cachedBlockIDs[y];
            if (block == null || block == Blocks.air) continue;
            for (int column = 0; column < 256; column++) {
                blocks[column * 256 + y] = block;
                meta[column * 256 + y] = cachedBlockMetadata[y];
            }
        }
        Chunk chunk = new Chunk(worldObj, blocks, meta, cx, cz);
        BiomeGenBase[] generated = null;
        try {
            generated = worldObj.getWorldChunkManager().loadBlockGeneratorData(null, cx * 16, cz * 16, 16, 16);
        } catch (RuntimeException ignored) {
            // the preset's biome below
        }
        for (int i = 0; i < 256; i++) {
            chunk.mcc$setBiomeId(i, generated != null && i < generated.length && generated[i] != null ? generated[i].biomeID : flatWorldGenInfo.getBiome());
        }
        // a coremod place: 1.7.10 ran it here, before the structure generators, on the filled chunk (CoremodSitesGen.FLAT_CHUNK)
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.flatChunk(this, worldObj, cx, cz, chunk);
        recreateStructures(cx, cz);
        chunk.generateSkylightMap();
        return chunk;
    }

    @Override
    public Chunk loadChunk(int cx, int cz) {
        return provideChunk(cx, cz);
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public void populate(IChunkProvider provider, int cx, int cz) {
        int x = cx * 16;
        int z = cz * 16;
        BiomeGenBase biome = worldObj.getBiomeGenForCoords(x + 16, z + 16);
        random.setSeed(worldObj.getSeed());
        long a = random.nextLong() / 2L * 2L + 1L;
        long b = random.nextLong() / 2L * 2L + 1L;
        random.setSeed(cx * a + cz * b ^ worldObj.getSeed());
        boolean village = false;
        for (Object o : structureGenerators) {
            boolean built = ((MapGenStructure) o).generateStructuresInChunk(worldObj, random, cx, cz);
            if (o instanceof MapGenVillage) village |= built;
        }
        if (waterLakeGenerator != null && !village && random.nextInt(4) == 0) {
            waterLakeGenerator.generate(worldObj, random, x + random.nextInt(16) + 8, random.nextInt(256), z + random.nextInt(16) + 8);
        }
        if (lavaLakeGenerator != null && !village && random.nextInt(8) == 0) {
            int lx = x + random.nextInt(16) + 8;
            int ly = random.nextInt(random.nextInt(248) + 8);
            int lz = z + random.nextInt(16) + 8;
            if (ly < 63 || random.nextInt(10) == 0) lavaLakeGenerator.generate(worldObj, random, lx, ly, lz);
        }
        if (hasDungeons) {
            for (int i = 0; i < 8; i++) {
                new WorldGenDungeons().generate(worldObj, random, x + random.nextInt(16) + 8, random.nextInt(256), z + random.nextInt(16) + 8);
            }
        }
        if (hasDecoration && biome != null) biome.decorate(worldObj, random, x, z);
    }

    @Override
    public boolean unloadQueuedChunks() {
        return false;
    }

    @Override
    public boolean canSave() {
        return true;
    }

    @Override
    public String makeString() {
        return "FlatLevelSource";
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }

    @Override
    public List getPossibleCreatures(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, int x, int y, int z) {
        BiomeGenBase biome = worldObj.getBiomeGenForCoords(x, z);
        return biome == null ? List.of() : biome.getSpawnableList(type);
    }

    /** The structures that reach into a chunk are laid out ({@code provideChunk}, and again for a chunk that was read from disk). */
    @Override
    public void recreateStructures(int x, int z) {
        if (worldObj == null) return;
        for (Object o : structureGenerators) ((MapGenStructure) o).generate(this, worldObj, x, z, (Block[]) null);
    }

    /** Eyes of ender: the strongholds this generator places (none in an overworld the modern game generates, which places its own). */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findClosestStructure(World world, String name, int x, int y, int z) {
        var provider = "Stronghold".equals(name) && worldObj != null ? World.mcc$get$provider(worldObj) : null;
        if (provider != null && (provider.dimensionId != 0 || org.kylebeep.legacyconnector.core.worldgen.OldStructures.in(worldObj.mcc$levelObject()))) {
            for (Object o : structureGenerators) if (o instanceof MapGenStronghold stronghold) return stronghold.mcc$nearestKnown(x, y, z);
        }
        return IChunkProvider.super.findClosestStructure(world, name, x, y, z);
    }

    @Override
    public void saveExtraData() {
    }
}
