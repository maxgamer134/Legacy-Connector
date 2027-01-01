package legacyconnector.v1_7_10.net.minecraft.world.gen;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDungeons;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenLakes;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.InitMapGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent.Populate.EventType;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;

/**
 * Vanilla's overworld terrain generator: the 5x33x5 density noise interpolated to 4x8x4 cells, the biome blend, the
 * surface pass, caves and ravines, the structures, and what populates a chunk. Dimensions of mods that build "an overworld" instantiate it directly.
 */
public class ChunkProviderGenerate implements IChunkProvider {
    private final Random rand;
    private NoiseGeneratorOctaves field_147431_j;
    private NoiseGeneratorOctaves field_147432_k;
    private NoiseGeneratorOctaves field_147429_l;
    private NoiseGeneratorPerlin field_147430_m;
    public NoiseGeneratorOctaves noiseGen5;
    public NoiseGeneratorOctaves noiseGen6;
    public NoiseGeneratorOctaves mobSpawnerNoise;
    private final World worldObj;
    private final boolean mapFeaturesEnabled;
    private final double[] field_147434_q = new double[825];
    private final float[] parabolicField = new float[25];
    private double[] stoneNoise = new double[256];
    private double[] field_147427_d;
    private double[] field_147428_e;
    private double[] field_147425_f;
    private double[] field_147426_g;
    private BiomeGenBase[] biomesForGeneration;
    private MapGenBase caveGenerator = new MapGenCaves();
    /**
     * The structure generators (mods read them, ChromatiCraft's structure map reads the strongholds). In the overworld the modern game places
     * the structures and the stronghold generator answers with the modern stronghold positions; elsewhere they place 1.7.10's.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStronghold strongholdGenerator =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStronghold();
    public legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage villageGenerator =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage();
    public legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenMineshaft mineshaftGenerator =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenMineshaft();
    public legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenScatteredFeature scatteredFeatureGenerator =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenScatteredFeature();
    public MapGenBase ravineGenerator = new MapGenRavine();

    {
        // Forge asks the terrain event bus for each carver and structure generator before the constructor body runs
        caveGenerator = TerrainGen.getModdedMapGen(caveGenerator, InitMapGenEvent.EventType.CAVE);
        strongholdGenerator = TerrainGen.getModdedMapGen(strongholdGenerator, InitMapGenEvent.EventType.STRONGHOLD);
        villageGenerator = TerrainGen.getModdedMapGen(villageGenerator, InitMapGenEvent.EventType.VILLAGE);
        mineshaftGenerator = TerrainGen.getModdedMapGen(mineshaftGenerator, InitMapGenEvent.EventType.MINESHAFT);
        scatteredFeatureGenerator = TerrainGen.getModdedMapGen(scatteredFeatureGenerator, InitMapGenEvent.EventType.SCATTERED_FEATURE);
        ravineGenerator = TerrainGen.getModdedMapGen(ravineGenerator, InitMapGenEvent.EventType.RAVINE);
    }

    public ChunkProviderGenerate(World world, long seed, boolean mapFeaturesEnabled) {
        this.worldObj = world;
        legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStructure.mcc$of(world, strongholdGenerator, villageGenerator, mineshaftGenerator,
                scatteredFeatureGenerator);
        this.mapFeaturesEnabled = mapFeaturesEnabled;
        this.rand = new Random(seed);
        this.field_147431_j = new NoiseGeneratorOctaves(rand, 16);
        this.field_147432_k = new NoiseGeneratorOctaves(rand, 16);
        this.field_147429_l = new NoiseGeneratorOctaves(rand, 8);
        this.field_147430_m = new NoiseGeneratorPerlin(rand, 4);
        this.noiseGen5 = new NoiseGeneratorOctaves(rand, 10);
        this.noiseGen6 = new NoiseGeneratorOctaves(rand, 16);
        this.mobSpawnerNoise = new NoiseGeneratorOctaves(rand, 8);
        for (int j = -2; j <= 2; j++) {
            for (int k = -2; k <= 2; k++) parabolicField[j + 2 + (k + 2) * 5] = 10.0F / (float) Math.sqrt(j * j + k * k + 0.2F);
        }
        NoiseGenerator[] gens = {field_147431_j, field_147432_k, field_147429_l, field_147430_m, noiseGen5, noiseGen6, mobSpawnerNoise};
        gens = TerrainGen.getModdedNoiseGenerators(world, rand, gens);
        this.field_147431_j = (NoiseGeneratorOctaves) gens[0];
        this.field_147432_k = (NoiseGeneratorOctaves) gens[1];
        this.field_147429_l = (NoiseGeneratorOctaves) gens[2];
        this.field_147430_m = (NoiseGeneratorPerlin) gens[3];
        this.noiseGen5 = (NoiseGeneratorOctaves) gens[4];
        this.noiseGen6 = (NoiseGeneratorOctaves) gens[5];
        this.mobSpawnerNoise = (NoiseGeneratorOctaves) gens[6];
    }

    @Override
    public Chunk provideChunk(int cx, int cz) {
        rand.setSeed(cx * 341873128712L + cz * 132897987541L);
        Block[] blocks = new Block[65536];
        byte[] meta = new byte[65536];
        func_147424_a(cx, cz, blocks);
        biomesForGeneration = worldObj.getWorldChunkManager().loadBlockGeneratorData(biomesForGeneration, cx * 16, cz * 16, 16, 16);
        replaceBlocksForBiome(cx, cz, blocks, meta, biomesForGeneration);
        caveGenerator.generate(this, worldObj, cx, cz, blocks);
        ravineGenerator.generate(this, worldObj, cx, cz, blocks);
        mcc$structures(cx, cz, blocks);
        Chunk chunk = new Chunk(worldObj, blocks, meta, cx, cz);
        for (int i = 0; i < 256; i++) chunk.mcc$setBiomeId(i, biomesForGeneration[i].biomeID);
        chunk.generateSkylightMap();
        return chunk;
    }

    /** The structures that reach into a chunk are laid out ({@code provideChunk}, and again for a chunk that was read from disk). */
    private void mcc$structures(int cx, int cz, Block[] blocks) {
        if (!mapFeaturesEnabled) return;
        mineshaftGenerator.generate(this, worldObj, cx, cz, blocks);
        villageGenerator.generate(this, worldObj, cx, cz, blocks);
        strongholdGenerator.generate(this, worldObj, cx, cz, blocks);
        scatteredFeatureGenerator.generate(this, worldObj, cx, cz, blocks);
    }

    @Override
    public void recreateStructures(int cx, int cz) {
        if (worldObj != null) mcc$structures(cx, cz, null);
    }

    /** Witches in the huts this generator built, else the biome's list. */
    @Override
    public java.util.List getPossibleCreatures(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, int x, int y, int z) {
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.monster && scatteredFeatureGenerator.func_143030_a(x, y, z)) {
            return scatteredFeatureGenerator.getScatteredFeatureSpawnList();
        }
        BiomeGenBase biome = worldObj.getBiomeGenForCoords(x, z);
        return biome == null ? java.util.List.of() : biome.getSpawnableList(type);
    }

    /** Whether the strongholds of the dimension are this generator's (not in an overworld the modern game generates, which places its own). */
    public boolean mcc$ownStrongholds() {
        if (!mapFeaturesEnabled || worldObj == null) return false;
        var provider = World.mcc$get$provider(worldObj);
        return provider != null && (provider.dimensionId != 0 || org.kylebeep.legacyconnector.core.worldgen.OldStructures.in(worldObj.mcc$levelObject()));
    }

    /** Eyes of ender: the strongholds this generator places. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findClosestStructure(World world, String name, int x, int y, int z) {
        if ("Stronghold".equals(name) && mcc$ownStrongholds()) return strongholdGenerator.mcc$nearestKnown(x, y, z);
        return IChunkProvider.super.findClosestStructure(world, name, x, y, z);
    }

    public void func_147424_a(int cx, int cz, Block[] blocks) {
        final int seaLevel = 63;
        biomesForGeneration = worldObj.getWorldChunkManager().getBiomesForGeneration(biomesForGeneration, cx * 4 - 2, cz * 4 - 2, 10, 10);
        func_147423_a(cx * 4, 0, cz * 4);
        for (int cellX = 0; cellX < 4; cellX++) {
            int l = cellX * 5;
            int i1 = (cellX + 1) * 5;
            for (int cellZ = 0; cellZ < 4; cellZ++) {
                int j1 = (l + cellZ) * 33;
                int k1 = (l + cellZ + 1) * 33;
                int l1 = (i1 + cellZ) * 33;
                int i2 = (i1 + cellZ + 1) * 33;
                for (int cellY = 0; cellY < 32; cellY++) {
                    double d1 = field_147434_q[j1 + cellY];
                    double d2 = field_147434_q[k1 + cellY];
                    double d3 = field_147434_q[l1 + cellY];
                    double d4 = field_147434_q[i2 + cellY];
                    double d5 = (field_147434_q[j1 + cellY + 1] - d1) * 0.125D;
                    double d6 = (field_147434_q[k1 + cellY + 1] - d2) * 0.125D;
                    double d7 = (field_147434_q[l1 + cellY + 1] - d3) * 0.125D;
                    double d8 = (field_147434_q[i2 + cellY + 1] - d4) * 0.125D;
                    for (int dy = 0; dy < 8; dy++) {
                        double d10 = d1;
                        double d11 = d2;
                        double d12 = (d3 - d1) * 0.25D;
                        double d13 = (d4 - d2) * 0.25D;
                        int y = cellY * 8 + dy;
                        for (int dx = 0; dx < 4; dx++) {
                            double d15 = (d11 - d10) * 0.25D;
                            double d16 = d10 - d15;
                            int x = cellX * 4 + dx;
                            for (int dz = 0; dz < 4; dz++) {
                                int z = cellZ * 4 + dz;
                                int index = (x * 16 + z) * 256 + y;
                                if ((d16 += d15) > 0.0D) blocks[index] = Blocks.stone;
                                else if (y < seaLevel) blocks[index] = Blocks.water;
                            }
                            d10 += d12;
                            d11 += d13;
                        }
                        d1 += d5;
                        d2 += d6;
                        d3 += d7;
                        d4 += d8;
                    }
                }
            }
        }
    }

    public void replaceBlocksForBiome(int cx, int cz, Block[] blocks, byte[] meta, BiomeGenBase[] biomes) {
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent.ReplaceBiomeBlocks(this, cx, cz, blocks, meta, biomes, worldObj);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        event.mcc$syncIds();
        if (event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY) return;
        double d0 = 0.03125D;
        stoneNoise = field_147430_m.func_151599_a(stoneNoise, cx * 16, cz * 16, 16, 16, d0 * 2.0D, d0 * 2.0D, 1.0D);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BiomeGenBase biome = biomes[z + x * 16];
                biome.genTerrainBlocks(worldObj, rand, blocks, meta, cx * 16 + x, cz * 16 + z, stoneNoise[z + x * 16]);
            }
        }
    }

    public void func_147423_a(int x, int y, int z) {
        field_147426_g = noiseGen6.generateNoiseOctaves(field_147426_g, x, z, 5, 5, 200.0D, 200.0D, 0.5D);
        double d0 = 684.412D;
        double d1 = 684.412D;
        field_147427_d = field_147429_l.generateNoiseOctaves(field_147427_d, x, y, z, 5, 33, 5, d0 / 80.0D, d1 / 160.0D, d0 / 80.0D);
        field_147428_e = field_147431_j.generateNoiseOctaves(field_147428_e, x, y, z, 5, 33, 5, d0, d1, d0);
        field_147425_f = field_147432_k.generateNoiseOctaves(field_147425_f, x, y, z, 5, 33, 5, d0, d1, d0);
        int l = 0;
        int i1 = 0;
        for (int j1 = 0; j1 < 5; j1++) {
            for (int k1 = 0; k1 < 5; k1++) {
                float variation = 0.0F;
                float root = 0.0F;
                float weights = 0.0F;
                BiomeGenBase center = biomesForGeneration[j1 + 2 + (k1 + 2) * 10];
                for (int l1 = -2; l1 <= 2; l1++) {
                    for (int i2 = -2; i2 <= 2; i2++) {
                        BiomeGenBase b = biomesForGeneration[j1 + l1 + 2 + (k1 + i2 + 2) * 10];
                        float f3 = b.rootHeight;
                        float f4 = b.heightVariation;
                        float f5 = parabolicField[l1 + 2 + (i2 + 2) * 5] / (f3 + 2.0F);
                        if (b.rootHeight > center.rootHeight) f5 /= 2.0F;
                        variation += f4 * f5;
                        root += f3 * f5;
                        weights += f5;
                    }
                }
                variation /= weights;
                root /= weights;
                variation = variation * 0.9F + 0.1F;
                root = (root * 4.0F - 1.0F) / 8.0F;
                double d12 = field_147426_g[i1] / 8000.0D;
                if (d12 < 0.0D) d12 = -d12 * 0.3D;
                d12 = d12 * 3.0D - 2.0D;
                if (d12 < 0.0D) {
                    d12 /= 2.0D;
                    if (d12 < -1.0D) d12 = -1.0D;
                    d12 /= 1.4D;
                    d12 /= 2.0D;
                } else {
                    if (d12 > 1.0D) d12 = 1.0D;
                    d12 /= 8.0D;
                }
                i1++;
                double d13 = root;
                double d14 = variation;
                d13 += d12 * 0.2D;
                d13 = d13 * 8.5D / 8.0D;
                double d5 = 8.5D + d13 * 4.0D;
                for (int j2 = 0; j2 < 33; j2++) {
                    double d6 = (j2 - d5) * 12.0D * 128.0D / 256.0D / d14;
                    if (d6 < 0.0D) d6 *= 4.0D;
                    double d7 = field_147428_e[l] / 512.0D;
                    double d8 = field_147425_f[l] / 512.0D;
                    double d9 = (field_147427_d[l] / 10.0D + 1.0D) / 2.0D;
                    double d10 = (d9 < 0.0D ? d7 : d9 > 1.0D ? d8 : d7 + (d8 - d7) * d9) - d6;
                    if (j2 > 29) {
                        double d11 = (j2 - 29) / 3.0F;
                        d10 = d10 * (1.0D - d11) + -10.0D * d11;
                    }
                    field_147434_q[l] = d10;
                    l++;
                }
            }
        }
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public void populate(IChunkProvider provider, int cx, int cz) {
        int k = cx * 16;
        int l = cz * 16;
        BiomeGenBase biome = worldObj.getBiomeGenForCoords(k + 16, l + 16);
        rand.setSeed(worldObj.getSeed());
        long i1 = rand.nextLong() / 2L * 2L + 1L;
        long j1 = rand.nextLong() / 2L * 2L + 1L;
        rand.setSeed(cx * i1 + cz * j1 ^ worldObj.getSeed());
        boolean village = false;
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(provider, worldObj, rand, cx, cz, village));
        if (mapFeaturesEnabled) {
            mineshaftGenerator.generateStructuresInChunk(worldObj, rand, cx, cz);
            village = villageGenerator.generateStructuresInChunk(worldObj, rand, cx, cz);
            strongholdGenerator.generateStructuresInChunk(worldObj, rand, cx, cz);
            scatteredFeatureGenerator.generateStructuresInChunk(worldObj, rand, cx, cz);
        }
        if (biome != BiomeGenBase.desert && biome != BiomeGenBase.desertHills && !village && rand.nextInt(4) == 0
                && TerrainGen.populate(provider, worldObj, rand, cx, cz, village, EventType.LAKE)) {
            int x = k + rand.nextInt(16) + 8;
            int y = rand.nextInt(256);
            int z = l + rand.nextInt(16) + 8;
            new WorldGenLakes(Blocks.water).generate(worldObj, rand, x, y, z);
        }
        if (TerrainGen.populate(provider, worldObj, rand, cx, cz, village, EventType.LAVA) && !village && rand.nextInt(8) == 0) {
            int x = k + rand.nextInt(16) + 8;
            int y = rand.nextInt(rand.nextInt(248) + 8);
            int z = l + rand.nextInt(16) + 8;
            if (y < 63 || rand.nextInt(10) == 0) new WorldGenLakes(Blocks.lava).generate(worldObj, rand, x, y, z);
        }
        boolean doGen = TerrainGen.populate(provider, worldObj, rand, cx, cz, village, EventType.DUNGEON);
        for (int i = 0; doGen && i < 8; i++) {
            int x = k + rand.nextInt(16) + 8;
            int y = rand.nextInt(256);
            int z = l + rand.nextInt(16) + 8;
            new WorldGenDungeons().generate(worldObj, rand, x, y, z);
        }
        // coremod places (CoremodSitesGen): a hook may run the biome decorator in the game's stead, and answer where ice and snow form
        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.biomeDecorator(biome, worldObj, rand, k, l)) biome.decorate(worldObj, rand, k, l);
        if (TerrainGen.populate(provider, worldObj, rand, cx, cz, village, EventType.ANIMALS)) {
            legacyconnector.v1_7_10.net.minecraft.world.SpawnerAnimals.performWorldGenSpawning(worldObj, biome, k + 8, l + 8, 16, 16, rand);
        }
        k += 8;
        l += 8;
        boolean iceHook = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.ICE_ON_GEN.active();
        doGen = TerrainGen.populate(provider, worldObj, rand, cx, cz, village, EventType.ICE);
        for (int x = 0; doGen && x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int bx = k + x, bz = l + z;
                int top = worldObj.getPrecipitationHeight(bx, bz);
                if (iceHook) {
                    // 1.7.10's own pass: World.isBlockFreezable below the top and World.func_147478_e at it, each answered by the hook
                    if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.iceOnGen(worldObj, bx, top - 1, bz)) {
                        worldObj.setBlock(bx, top - 1, bz, Blocks.ice, 0, 2);
                    }
                } else if (top > 0 && top < 255 && biome.getFloatTemperature(bx, top, bz) < 0.15F && worldObj.getBlock(bx, top, bz) == Blocks.air
                        && worldObj.getBlock(bx, top - 1, bz) == Blocks.water) {
                    worldObj.setBlock(bx, top - 1, bz, Blocks.ice, 0, 2);
                }
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.snowOnGen(worldObj, bx, top, bz, true)) {
                    worldObj.setBlock(bx, top, bz, Blocks.snow_layer, 0, 2);
                }
            }
        }
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(provider, worldObj, rand, cx, cz, village));
    }

    @Override
    public String makeString() {
        return "RandomLevelSource";
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }
}
