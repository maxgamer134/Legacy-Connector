package legacyconnector.v1_7_10.net.minecraft.world;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Dimension facts. 1.7.10 numeric dimension ids: 0 overworld, -1 nether, 1 end, others hashed. Mods subclass it
 * for their own dimensions (no-arg constructor + {@link #setDimension}); those are not registered as modern
 * dimensions yet, but the classes load and their logic can be called.
 */
public class WorldProvider {
    /** A mod set a sky, cloud or weather renderer on some provider: the level renderer asks the game's own dimensions as well (LevelRendererProviderHandlersMixin). */
    public static volatile boolean mcc$anyRenderer;
    public int dimensionId;
    public boolean hasNoSky;
    public boolean isHellWorld;
    public World worldObj;
    public WorldType terrainType = WorldType.DEFAULT;
    /** The generator options of the world type (1.7.10: field_82913_c). */
    public String field_82913_c = "";
    /** The biome provider of this dimension (mods assign it in registerWorldChunkManager). */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager worldChunkMgr;
    private String mcc$name;
    /** Light level to brightness (1.7.10: filled by {@link #generateLightBrightnessTable}; mods override that to light their dimension). */
    public float[] lightBrightnessTable = new float[16];

    public WorldProvider() {
        this.mcc$name = getClass().getSimpleName();
    }

    /** Whether the bottom of the world has dark particles and close fog: with a sky, and as the world type says. Asked for mods' dimensions (VoidFog1710). */
    public boolean getWorldHasVoidParticles() {
        return (terrainType == null ? WorldType.DEFAULT : terrainType).hasVoidParticles(hasNoSky);
    }

    /** The world's spawn point. */
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getSpawnPoint() {
        return worldObj == null ? new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(0, 64, 0) : worldObj.getSpawnPoint();
    }

    /** The spawn point of a new player: the world's, spread over the world type's spawn fuzz (not in adventure mode or a world without sky). */
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getRandomizedSpawnPoint() {
        var c = new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(getSpawnPoint());
        if (worldObj == null || terrainType == null) return c;
        int fuzz = terrainType.getSpawnFuzz();
        if (fuzz > 1 && !hasNoSky && worldObj.getWorldInfo().getGameType() != WorldSettings.GameType.ADVENTURE) {
            java.util.Random rand = worldObj.rand;
            int x = c.posX + rand.nextInt(fuzz) - fuzz / 2;
            int z = c.posZ + rand.nextInt(fuzz) - fuzz / 2;
            c.posX = x;
            c.posZ = z;
            c.posY = worldObj.getTopSolidOrLiquidBlock(x, z);
        }
        return c;
    }

    /** Moves the world's spawn point (1.7.10 {@code WorldProvider.setSpawnPoint}; the world info keeps it). */
    public void setSpawnPoint(int x, int y, int z) {
        if (worldObj != null) worldObj.getWorldInfo().setSpawnPosition(x, y, z);
    }

    public boolean isDaytime() {
        return worldObj == null || worldObj.mcc$isDaytime();
    }

    public final void registerWorld(World world) {
        this.worldObj = world;
        try {
            var info = world.getWorldInfo();
            if (info != null && info.getTerrainType() != null) this.terrainType = info.getTerrainType();
            if (info != null && info.getGeneratorOptions() != null) this.field_82913_c = info.getGeneratorOptions();
        } catch (RuntimeException | LinkageError ignored) {
            // generation regions have no world info yet: the default world type applies
        }
        boolean overTheGamesLand = mcc$overTheGamesLand(); // asked first: the Nether's and the End's class set their own id below, whatever dimension it is
        registerWorldChunkManager();
        // the class of the game's Nether and End names one biome for the whole world; the real ones have the biomes they have
        if (mcc$ofLevel && !(this instanceof WorldProviderSurface) || overTheGamesLand) worldChunkMgr = null;
        // the old base class always gave a provider its manager, and mods ask the field without a look: where the land is the game's, the world's own biomes
        if (worldChunkMgr == null && mcc$onTheGamesLand(overTheGamesLand)) worldChunkMgr = new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView(world);
        generateLightBrightnessTable();
    }

    private boolean mcc$ofLevel;

    /** Whether the game or a modern mod makes the land here; a mod's own world without a manager has none on purpose, or its class assigns it later. */
    private boolean mcc$onTheGamesLand(boolean overTheGamesLand) {
        if (mcc$typeMakesTheLand()) return false;
        if (mcc$ofLevel || overTheGamesLand || getClass() == WorldProvider.class) return true;
        return dimensionId == 0 && !mcc$makesItsLand() && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "registerWorldChunkManager");
    }

    /** A mod's provider of the Nether or the End that makes neither its terrain nor its biomes: the land is the game's, with the biomes it has. */
    private boolean mcc$overTheGamesLand() {
        return (dimensionId == -1 && getClass() == org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedNether.provider()
                && org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedNether.terrainProvider() == null
                || dimensionId == 1 && getClass() == org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedEnd.provider()
                && org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedEnd.terrainProvider() == null)
                && !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "registerWorldChunkManager");
    }

    /**
     * The provider of a level no mod made. Forge's {@code DimensionManager.init} gives the overworld, the Nether and the End a class each, and mods ask
     * for it ({@code world.provider instanceof WorldProviderSurface}: generate in the overworld only). A world of another modern mod has the plain one.
     */
    public static WorldProvider mcc$forLevel(ResourceKey<Level> key, boolean hasSkyLight, boolean ultraWarm) {
        WorldProvider p = key == Level.OVERWORLD ? new WorldProviderSurface() : key == Level.NETHER ? new WorldProviderHell()
                : key == Level.END ? new WorldProviderEnd() : null;
        if (p == null) return new WorldProvider(key, hasSkyLight, ultraWarm);
        p.mcc$ofLevel = true;
        p.dimensionId = dimensionId(key);
        p.hasNoSky = !hasSkyLight;
        p.isHellWorld = ultraWarm;
        p.generateLightBrightnessTable();
        return p;
    }

    protected void registerWorldChunkManager() {
        // 1.7.10: worldChunkMgr = terrainType.getChunkManager(worldObj). The overworld of a world type with its own terrain generator (ATG, Planetoid,
        // ...) must have the type's manager (its generator casts it); the plain vanilla types keep the actual biomes of the world (WorldView). A mod's
        // provider that took the overworld or the Nether over with a generator of its own has the type's as well: no modern biomes lie under its land.
        if (terrainType != null && worldObj != null && worldChunkMgr == null
                && (mcc$typeMakesTheLand() || mcc$makesItsLand())) {
            try {
                worldChunkMgr = terrainType.getChunkManager(worldObj);
            } catch (RuntimeException | LinkageError e) {
                // the type's manager could not be built: the world's biomes stay
            }
        }
    }

    /** Whether the land here is the world type's own: of the overworld only. Another dimension's is its provider's, the game's or a modern mod's. */
    private boolean mcc$typeMakesTheLand() {
        if (terrainType == null || !org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyWorldPresets.hasOwnGenerator(terrainType)) return false;
        Level level = worldObj == null ? null : worldObj.mcc$homeLevel();
        return level == null || level.dimension() == Level.OVERWORLD;
    }

    private boolean mcc$makesItsLand() {
        return dimensionId == 0 && legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$replacedGeneratorProvider(0) == getClass()
                || dimensionId == -1 && org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedNether.terrainProvider() == getClass()
                || dimensionId == 1 && org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedEnd.terrainProvider() == getClass();
    }

    /** 1.7.10's curve with no ambient light (the Nether's class lifts it by 0.1); index 0 is the brightness of complete darkness. */
    protected void generateLightBrightnessTable() {
        mcc$brightnessTable(0.0F);
    }

    final void mcc$brightnessTable(float ambient) {
        for (int i = 0; i <= 15; i++) {
            float f = 1.0F - i / 15.0F;
            lightBrightnessTable[i] = (1.0F - f) / (f * 3.0F + 1.0F) * (1.0F - ambient) + ambient;
        }
    }

    /**
     * The dimension's ambient light as a modern dimension type states it: the brightness at light 0 of the provider's table
     * (1.7.10's curve is the modern one, lifted by the ambient level). Witchery's mirror world lifts it to 0.1 like the nether.
     */
    public float mcc$ambientLight() {
        try {
            generateLightBrightnessTable();
            float a = lightBrightnessTable != null && lightBrightnessTable.length > 0 ? lightBrightnessTable[0] : 0.0F;
            return Float.isFinite(a) ? Math.max(0.0F, Math.min(1.0F, a)) : 0.0F;
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    /** The chunk generator of the dimension (null: the dimension is generated by the default terrain). */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider createChunkGenerator() {
        return worldObj == null ? null : terrainType.getChunkGenerator(worldObj, field_82913_c);
    }

    /** Sets the id as the dimension's mod sees it: a hidden id (two mods registered the same id, see DimensionIds) becomes the mod's own. */
    public void setDimension(int dim) {
        this.dimensionId = org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.legacyOf(dim);
    }

    public WorldProvider(ResourceKey<Level> key, boolean hasSkyLight, boolean ultraWarm) {
        this.dimensionId = dimensionId(key);
        this.hasNoSky = !hasSkyLight;
        this.isHellWorld = ultraWarm;
        this.mcc$name = key.location().getPath();
        generateLightBrightnessTable();
    }

    /** The id mods see for a level (a dimension two mods share reports its own mod's id, see DimensionIds). */
    public static int dimensionId(ResourceKey<Level> key) {
        return org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionIds.DIMENSIONS.legacyOf(mcc$internalId(key));
    }

    /** The layer's id of a level: a hidden id for the second mod of a shared id (DimensionIds), else what mods see. */
    public static int mcc$internalId(ResourceKey<Level> key) {
        if (key == Level.OVERWORLD) return 0;
        if (key == Level.NETHER) return -1;
        if (key == Level.END) return 1;
        Integer legacy = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(key.location());
        if (legacy != null) return legacy;
        return 2 + Math.floorMod(key.location().toString().hashCode(), 1 << 20);
    }

    public String getDimensionName() {
        return switch (dimensionId) {
            case 0 -> "Overworld";
            case -1 -> "Nether";
            case 1 -> "The End";
            default -> mcc$name;
        };
    }

    /** 1.7.10: true unless overridden (the nether and the end said false); also decides whether sky and clouds are drawn. */
    public boolean isSurfaceWorld() {
        return dimensionId != -1 && dimensionId != 1;
    }

    public boolean canRespawnHere() {
        return dimensionId != -1 && dimensionId != 1;
    }

    public int getAverageGroundLevel() {
        return terrainType == null ? 64 : terrainType.getMinimumSpawnHeight(worldObj); // 4 in a flat world
    }

    public int getActualHeight() {
        return hasNoSky ? 128 : 256;
    }

    // ------------------------------------------------------------------ client: sky, fog and clouds (see LegacyDimensionEffects)

    private legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler mcc$skyRenderer;
    private legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler mcc$cloudRenderer;
    private legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler mcc$weatherRenderer;

    public legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler getSkyRenderer() {
        return mcc$skyRenderer;
    }

    public void setSkyRenderer(legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler renderer) {
        this.mcc$skyRenderer = renderer;
        if (renderer != null) mcc$anyRenderer = true;
    }

    public legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler getCloudRenderer() {
        return mcc$cloudRenderer;
    }

    public void setCloudRenderer(legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler renderer) {
        this.mcc$cloudRenderer = renderer;
        if (renderer != null) mcc$anyRenderer = true;
    }

    public legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler getWeatherRenderer() {
        return mcc$weatherRenderer;
    }

    public void setWeatherRenderer(legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler renderer) {
        this.mcc$weatherRenderer = renderer;
        if (renderer != null) mcc$anyRenderer = true;
    }

    /** The time of day as a 0..1 angle (vanilla's curve: the sun lingers near the horizon). */
    public float calculateCelestialAngle(long worldTime, float partialTicks) {
        int i = (int) (worldTime % 24000L);
        float f1 = ((float) i + partialTicks) / 24000.0F - 0.25F;
        if (f1 < 0.0F) f1 += 1.0F;
        if (f1 > 1.0F) f1 -= 1.0F;
        float f2 = f1;
        f1 = 1.0F - (float) ((Math.cos((double) f1 * Math.PI) + 1.0D) / 2.0D);
        return f2 + (f1 - f2) / 3.0F;
    }

    /** Forge: how full the moon is over this dimension. */
    public float getCurrentMoonPhaseFactor() {
        return worldObj.getCurrentMoonPhaseFactorBody();
    }

    public int getMoonPhase(long worldTime) {
        return (int) (worldTime / 24000L % 8L + 8L) % 8;
    }

    /** Vanilla's fog colour for a time of day: pale blue-grey, darker at night. */
    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getFogColor(float celestialAngle, float partialTicks) {
        float f = (float) Math.cos(celestialAngle * (float) Math.PI * 2.0F) * 2.0F + 0.5F;
        f = Math.max(0.0F, Math.min(1.0F, f));
        float r = 0.7529412F * (f * 0.94F + 0.06F);
        float g = 0.84705883F * (f * 0.94F + 0.06F);
        float b = 1.0F * (f * 0.91F + 0.09F);
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(r, g, b);
    }

    /** How many blocks of this dimension one block of the overworld is when travelling through a portal (the nether is 8). */
    public double getMovementFactor() {
        // the original asks the class; a plain provider with the Nether's id counts as well
        return this instanceof WorldProviderHell || getClass() == WorldProvider.class && dimensionId == -1 ? 8.0D : 1.0D;
    }

    public long getSeed() {
        return worldObj == null ? 0L : worldObj.mcc$levelSeed();
    }

    public long getWorldTime() {
        return worldObj == null ? 0L : worldObj.mcc$levelTime();
    }

    /** The world's height (see the shim World's getHeight: the modern top where players act, 256 during generation). */
    public int getHeight() {
        return worldObj == null ? 256 : worldObj.getHeight();
    }

    public float[] calcSunriseSunsetColors(float celestialAngle, float partialTicks) {
        float f2 = (float) Math.cos(celestialAngle * (float) Math.PI * 2.0F);
        if (f2 >= -0.4F && f2 <= 0.4F) {
            float f3 = f2 / 0.4F * 0.5F + 0.5F;
            float f4 = 1.0F - (1.0F - (float) Math.sin(f3 * (float) Math.PI)) * 0.99F;
            f4 *= f4;
            return new float[] {f3 * 0.3F + 0.7F, f3 * f3 * 0.7F + 0.2F, f3 * f3 * 0.0F + 0.2F, f4};
        }
        return null;
    }

    public boolean isSkyColored() {
        return true;
    }

    /** Forge: the world type's. */
    public float getCloudHeight() {
        return terrainType == null ? 128.0F : terrainType.getCloudHeight();
    }

    public boolean doesXZShowFog(int x, int z) {
        return false;
    }

    public double getVoidFogYFactor() {
        return (terrainType == null ? WorldType.DEFAULT : terrainType).voidFadeMagnitude();
    }

    public String getSaveFolder() {
        return dimensionId == 0 ? null : "DIM" + dimensionId;
    }

    public void updateWeather() {
        if (worldObj != null) worldObj.updateWeatherBody();
    }

    // ------------------------------------------------------------------ Forge's provider hooks: the defaults ask the world's *Body methods

    /** The daylight factor of the world (Forge hook; mods' providers override it). */
    public float getSunBrightnessFactor(float partialTicks) {
        return worldObj == null ? 1.0F : worldObj.getSunBrightnessFactor(partialTicks);
    }

    /** A new provider for a dimension id (the registered provider class of that dimension). */
    public static WorldProvider getProviderForDimension(int dimension) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.createProviderFor(dimension);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getSkyColor(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, float partialTicks) {
        return worldObj == null ? legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(0.47D, 0.65D, 1.0D)
                : worldObj.getSkyColorBody(entity, partialTicks);
    }

    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 drawClouds(float partialTicks) {
        return worldObj == null ? legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(1.0D, 1.0D, 1.0D) : worldObj.drawCloudsBody(partialTicks);
    }

    public float getStarBrightness(float partialTicks) {
        return worldObj == null ? 0.0F : worldObj.getStarBrightnessBody(partialTicks);
    }

    public float getSunBrightness(float partialTicks) {
        return worldObj == null ? 1.0F : worldObj.getSunBrightnessBody(partialTicks);
    }

    /** The height the horizon is drawn at: the world type's (63, flat worlds 0). */
    /** Forge: whether a map's marker turns at random here instead of pointing. */
    public boolean shouldMapSpin(String entity, double x, double y, double z) {
        return dimensionId < 0;
    }

    public double getHorizon() {
        return terrainType == null ? 63.0D : terrainType.getHorizon(worldObj);
    }

    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return worldObj == null ? legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains : worldObj.getBiomeGenForCoordsBody(x, z);
    }

    public boolean isBlockHighHumidity(int x, int y, int z) {
        var biome = getBiomeGenForCoords(x, z);
        return biome != null && biome.isHighHumidity();
    }

    public boolean canBlockFreeze(int x, int y, int z, boolean byWater) {
        return worldObj != null && worldObj.canBlockFreezeBody(x, y, z, byWater);
    }

    public boolean canSnowAt(int x, int y, int z, boolean checkLight) {
        return worldObj != null && worldObj.canSnowAtBody(x, y, z, checkLight);
    }

    public boolean canMineBlock(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z) {
        return worldObj == null || worldObj.canMineBlockBody(player, x, y, z);
    }

    public void calculateInitialWeather() {
        if (worldObj != null) worldObj.calculateInitialWeatherBody();
    }

    /** Clears the weather (sleeping through the night). */
    public void resetRainAndThunder() {
        if (worldObj == null) return;
        var info = worldObj.getWorldInfo();
        info.setRainTime(0);
        info.setRaining(false);
        info.setThunderTime(0);
        info.setThundering(false);
    }

    /** Sets the time of day of this dimension's world. */
    public void setWorldTime(long time) {
        if (worldObj != null) worldObj.getWorldInfo().setWorldTime(time);
    }

    /** Where entities arrive from the end portal (the obsidian platform of the End; none elsewhere). */
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getEntrancePortalLocation() {
        return dimensionId == 1 ? new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(100, 50, 0) : null;
    }

    /** Forge: whether hostile and peaceful mobs spawn naturally in this dimension (it also stops the spawner of a matching world). */
    public void setAllowedSpawnTypes(boolean allowHostile, boolean allowPeaceful) {
        if (worldObj != null) worldObj.mcc$applySpawnTypes(allowHostile, allowPeaceful);
    }

    /** Forge: whether a player may be placed here at the column (the overworld wants grass on top). */
    public boolean canCoordinateBeSpawn(int x, int z) {
        return worldObj != null && worldObj.getTopBlock(x, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass;
    }

    /** Forge: whether lightning may strike in the chunk. */
    public boolean canDoLightning(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk) {
        return true;
    }

    /** Forge: whether rain and snow may form ice and snow layers in the chunk. */
    public boolean canDoRainSnowIce(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk) {
        return true;
    }

    /** Forge: the message shown when entering the dimension (the Nether and the End have one). */
    public String getWelcomeMessage() {
        return this instanceof WorldProviderEnd ? "Entering the End" : this instanceof WorldProviderHell ? "Entering the Nether" : null;
    }

    /** Forge: the message shown when leaving the dimension. */
    public String getDepartMessage() {
        return this instanceof WorldProviderEnd ? "Leaving the End" : this instanceof WorldProviderHell ? "Leaving the Nether" : null;
    }

    /** Forge: the dimension a player who dies here respawns in (the overworld). */
    public int getRespawnDimension(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player) {
        return 0;
    }

    /** Phantom field {@code unnatural} (1.0 and 1.1 {@code isAlternateDimension}): true in dimensions without a day, where beds, clocks and compasses do not work. */
    public static boolean mcc$get$mcc125$unnatural(WorldProvider p) {
        return !p.isSurfaceWorld();
    }

    /** Dropped: a mod's own dimension that sets it is still judged by its isSurfaceWorld(). */
    public static void mcc$set$mcc125$unnatural(WorldProvider p, boolean v) {
    }
}
