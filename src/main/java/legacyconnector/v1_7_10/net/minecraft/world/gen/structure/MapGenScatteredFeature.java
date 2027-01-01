package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

/**
 * Desert temples, jungle temples and witch huts for the dimensions whose terrain a mod's chunk provider makes, and for a mod's own generator that extends
 * this one. The overworld's are the modern game's, so there this one places none.
 */
public class MapGenScatteredFeature extends MapGenStructure {
    public MapGenScatteredFeature() {
    }

    private int maxDistanceBetweenScatteredFeatures = 32;
    private int minDistanceBetweenScatteredFeatures = 8;

    /** {@code distance} (between them, in chunks), as the superflat settings give it. */
    public MapGenScatteredFeature(java.util.Map options) {
        if (options != null && options.get("distance") instanceof String s) {
            maxDistanceBetweenScatteredFeatures = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.parseIntWithDefaultAndMax(s, maxDistanceBetweenScatteredFeatures,
                    minDistanceBetweenScatteredFeatures + 1);
        }
    }

    /** Witches spawn in swamp huts. */
    private final java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> scatteredFeatureSpawnList = new java.util.ArrayList<>();

    {
        MapGenNetherBridge.mcc$spawn(scatteredFeatureSpawnList, "Witch", 1, 1, 1);
    }

    public java.util.List getScatteredFeatureSpawnList() {
        return scatteredFeatureSpawnList;
    }

    /** Whether the position is inside a swamp hut of this generator (chunk providers spawn witches there). */
    public boolean func_143030_a(int x, int y, int z) {
        StructureStart start = func_143028_c(x, y, z);
        if (start == null && mcc$gamesHere()) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.inPiece(this.worldObj, org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.HUT,
                    new net.minecraft.core.BlockPos(x, y, z));
        }
        if (start == null || start.getComponents().isEmpty()) return false;
        return start.getComponents().get(0).getClass().getSimpleName().equals("SwampHut");
    }

    @Override
    public String getStructureName() {
        return "Temple";
    }

    @Override
    protected boolean canSpawnStructureAtCoords(int x, int z) {
        if (mcc$gamesOwn(MapGenScatteredFeature.class, 0)) return false;
        int apart = maxDistanceBetweenScatteredFeatures;
        int gx = (x < 0 ? x - (apart - 1) : x) / apart;
        int gz = (z < 0 ? z - (apart - 1) : z) / apart;
        java.util.Random random = this.worldObj.setRandomSeed(gx, gz, 14357617);
        gx = gx * apart + random.nextInt(apart - minDistanceBetweenScatteredFeatures);
        gz = gz * apart + random.nextInt(apart - minDistanceBetweenScatteredFeatures);
        if (x != gx || z != gz) return false;
        var biome = this.worldObj.getWorldChunkManager().getBiomeGenAt(x * 16 + 8, z * 16 + 8);
        return biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desert || biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desertHills
                || biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.jungle || biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.jungleHills
                || biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.swampland;
    }

    @Override
    protected StructureStart getStructureStart(int x, int z) {
        return mcc$gamesOwn(MapGenScatteredFeature.class, 0) ? null : new Start(this.worldObj, this.rand, x, z);
    }

    /** One temple by the biome of the chunk's middle, for a mod's own generator: a jungle temple, a witch hut in the swamp, else a desert temple. */
    public static class Start extends StructureStart {
        public Start() {
        }

        public Start(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random rand, int chunkX, int chunkZ) {
            super(chunkX, chunkZ);
            var biome = world.getBiomeGenForCoords(chunkX * 16 + 8, chunkZ * 16 + 8);
            if (biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.jungle || biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.jungleHills) {
                this.components.add(new ComponentScatteredFeaturePieces.JunglePyramid(rand, chunkX * 16, chunkZ * 16));
            } else if (biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.swampland) {
                this.components.add(new ComponentScatteredFeaturePieces.SwampHut(rand, chunkX * 16, chunkZ * 16));
            } else {
                this.components.add(new ComponentScatteredFeaturePieces.DesertPyramid(rand, chunkX * 16, chunkZ * 16));
            }
            this.updateBoundingBox();
        }
    }
}
