package legacyconnector.v1_12_2.net.minecraft.world;

/** The nether: no sky light, water evaporates, brighter ambient light. */
public class WorldProviderHell extends WorldProvider {
    public WorldProviderHell() {
    }

    @Override
    public void init() {
        // 1.12's named one biome; the game's Nether has the biomes it has, only a mod that makes the land itself is asked by the world
        this.biomeProvider = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.makesTheNether(this)
                ? new legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle(legacyconnector.v1_12_2.net.minecraft.init.Biomes.HELL)
                : legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider.mcc$of(world);
        this.doesWaterVaporize = true;
        this.nether = true;
        this.hasSkyLight = false;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getFogColor(float celestialAngle, float partialTicks) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(0.2D, 0.03D, 0.03D);
    }

    @Override
    protected void generateLightBrightnessTable() {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.netherTableLeftOut()) return; // coremod hook site (no-op unless listed)
        for (int i = 0; i <= 15; i++) {
            float f1 = 1.0F - i / 15.0F;
            lightBrightnessTable[i] = (1.0F - f1) / (f1 * 3.0F + 1.0F) * 0.9F + 0.1F;
        }
    }

    @Override
    public boolean isSurfaceWorld() {
        return false;
    }

    @Override
    public boolean canCoordinateBeSpawn(int x, int z) {
        return false;
    }

    @Override
    public float calculateCelestialAngle(long worldTime, float partialTicks) {
        return 0.5F;
    }

    @Override
    public boolean canRespawnHere() {
        return false;
    }

    @Override
    public boolean doesXZShowFog(int x, int z) {
        return true;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder createWorldBorder() {
        return new legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder();
    }

    @Override
    public DimensionType getDimensionType() {
        return DimensionType.NETHER;
    }

    private legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator mcc$generator;

    /** See {@link WorldProviderSurface#createChunkGenerator}. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator createChunkGenerator() {
        if (mcc$generator == null && world != null) {
            mcc$generator = new legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorHell(world,
                    world.getWorldInfo().isMapFeaturesEnabled(), world.getSeed());
        }
        return mcc$generator;
    }
}
