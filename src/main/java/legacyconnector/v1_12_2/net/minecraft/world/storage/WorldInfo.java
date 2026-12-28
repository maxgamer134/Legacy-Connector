package legacyconnector.v1_12_2.net.minecraft.world.storage;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameRules;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;

/**
 * 1.12.2 world properties. For a modern level it is a view over the level's data (time, weather, spawn, game mode, rules are the
 * live values); a WorldInfo a mod builds itself keeps its own values.
 */
public class WorldInfo {
    private final net.minecraft.world.level.Level level;
    /** True for the info of a level itself, false for one that was read, copied or made by a mod. */
    private boolean ownView;

    private long randomSeed;
    private WorldType terrainType = WorldType.DEFAULT;
    private String generatorOptions = "";
    private int spawnX;
    private int spawnY = 64;
    private int spawnZ;
    private long totalTime;
    private long worldTime;
    private String levelName = "MpServer";
    private int saveVersion = 19133;
    private int cleanWeatherTime;
    private boolean raining;
    private int rainTime;
    private boolean thundering;
    private int thunderTime;
    private GameType gameType = GameType.SURVIVAL;
    private boolean mapFeaturesEnabled = true;
    private boolean hardcore;
    private boolean allowCommands;
    private boolean initialized;
    private EnumDifficulty difficulty = EnumDifficulty.NORMAL;
    private boolean difficultyLocked;
    private GameRules gameRules;
    private final java.util.Map<Integer, NBTTagCompound> dimensionData = new java.util.HashMap<>();

    protected WorldInfo() {
        this.level = null;
    }

    public WorldInfo(NBTTagCompound nbt) {
        this.level = null;
        if (nbt == null) return;
        randomSeed = nbt.getLong("RandomSeed");
        WorldType t = WorldType.byName(nbt.getString("generatorName"));
        if (t != null) terrainType = t;
        generatorOptions = nbt.getString("generatorOptions");
        gameType = GameType.getByID(nbt.getInteger("GameType"));
        mapFeaturesEnabled = !nbt.hasKey("MapFeatures") || nbt.getBoolean("MapFeatures");
        spawnX = nbt.getInteger("SpawnX");
        spawnY = nbt.getInteger("SpawnY");
        spawnZ = nbt.getInteger("SpawnZ");
        totalTime = nbt.getLong("Time");
        worldTime = nbt.hasKey("DayTime") ? nbt.getLong("DayTime") : totalTime;
        levelName = nbt.getString("LevelName");
        raining = nbt.getBoolean("raining");
        rainTime = nbt.getInteger("rainTime");
        thundering = nbt.getBoolean("thundering");
        thunderTime = nbt.getInteger("thunderTime");
        hardcore = nbt.getBoolean("hardcore");
        allowCommands = nbt.getBoolean("allowCommands");
        initialized = !nbt.hasKey("initialized") || nbt.getBoolean("initialized");
        if (nbt.hasKey("Difficulty")) difficulty = EnumDifficulty.byId(nbt.getByte("Difficulty"));
        difficultyLocked = nbt.getBoolean("DifficultyLocked");
        NBTTagCompound dimensions = nbt.getCompoundTag("DimensionData");
        for (String id : dimensions.getKeySet()) {
            try {
                dimensionData.put(Integer.parseInt(id), dimensions.getCompoundTag(id));
            } catch (NumberFormatException e) {
                // not a dimension's
            }
        }
        if (nbt.hasKey("BorderCenterX")) mcc$borderCenterX = nbt.getDouble("BorderCenterX");
        if (nbt.hasKey("BorderCenterZ")) mcc$borderCenterZ = nbt.getDouble("BorderCenterZ");
        if (nbt.hasKey("BorderSize")) mcc$borderSize = nbt.getDouble("BorderSize");
        if (nbt.hasKey("BorderSizeLerpTime")) mcc$borderLerpTime = nbt.getLong("BorderSizeLerpTime");
        if (nbt.hasKey("BorderSizeLerpTarget")) mcc$borderLerpTarget = nbt.getDouble("BorderSizeLerpTarget");
        if (nbt.hasKey("BorderSafeZone")) mcc$borderSafeZone = nbt.getDouble("BorderSafeZone");
        if (nbt.hasKey("BorderDamagePerBlock")) mcc$borderDamagePerBlock = nbt.getDouble("BorderDamagePerBlock");
        if (nbt.hasKey("BorderWarningBlocks")) mcc$borderWarningDistance = nbt.getInteger("BorderWarningBlocks");
        if (nbt.hasKey("BorderWarningTime")) mcc$borderWarningTime = nbt.getInteger("BorderWarningTime");
    }

    public WorldInfo(WorldInfo other) {
        this.level = other.level;
        copyFrom(other);
    }

    public WorldInfo(legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings, String name) {
        this.level = null;
        populateFromWorldSettings(settings);
        this.levelName = name;
    }

    private WorldInfo(net.minecraft.world.level.Level level) {
        this.level = level;
        this.ownView = true;
    }

    private static final java.util.Map<net.minecraft.world.level.Level, WorldInfo> VIEWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The info of a modern level (one per level). */
    public static WorldInfo mcc$of(net.minecraft.world.level.Level level) {
        if (level == null) return new WorldInfo();
        return org.kylebeep.legacyconnector.core.LevelReleases.view(VIEWS, level, WorldInfo::new);
    }

    static {
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level instanceof net.minecraft.world.level.Level l) org.kylebeep.legacyconnector.core.LevelReleases.release(VIEWS, l);
        });
    }

    private void copyFrom(WorldInfo o) {
        randomSeed = o.getSeed();
        terrainType = o.getTerrainType();
        generatorOptions = o.getGeneratorOptions();
        spawnX = o.getSpawnX();
        spawnY = o.getSpawnY();
        spawnZ = o.getSpawnZ();
        totalTime = o.getWorldTotalTime();
        worldTime = o.getWorldTime();
        levelName = o.getWorldName();
        raining = o.isRaining();
        rainTime = o.getRainTime();
        thundering = o.isThundering();
        thunderTime = o.getThunderTime();
        gameType = o.getGameType();
        hardcore = o.isHardcoreModeEnabled();
        difficulty = o.getDifficulty();
        mcc$borderCenterX = o.mcc$borderCenterX;
        mcc$borderCenterZ = o.mcc$borderCenterZ;
        mcc$borderSize = o.mcc$borderSize;
        mcc$borderLerpTime = o.mcc$borderLerpTime;
        mcc$borderLerpTarget = o.mcc$borderLerpTarget;
        mcc$borderSafeZone = o.mcc$borderSafeZone;
        mcc$borderDamagePerBlock = o.mcc$borderDamagePerBlock;
        mcc$borderWarningDistance = o.mcc$borderWarningDistance;
        mcc$borderWarningTime = o.mcc$borderWarningTime;
    }

    private net.minecraft.world.level.storage.ServerLevelData server() {
        return level != null && level.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData s ? s : null;
    }

    public void populateFromWorldSettings(legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings) {
        if (settings == null) return;
        randomSeed = settings.getSeed();
        gameType = settings.getGameType();
        mapFeaturesEnabled = settings.isMapFeaturesEnabled();
        hardcore = settings.getHardcoreEnabled();
        terrainType = settings.getTerrainType();
        generatorOptions = settings.getGeneratorOptions();
        allowCommands = settings.areCommandsAllowed();
    }

    public long getSeed() {
        if (level instanceof net.minecraft.server.level.ServerLevel s) return s.getSeed();
        return randomSeed;
    }

    public int getSpawnX() {
        return level != null ? level.getLevelData().getRespawnData().pos().getX() : spawnX;
    }

    public int getSpawnY() {
        return level != null ? level.getLevelData().getRespawnData().pos().getY() : spawnY;
    }

    public int getSpawnZ() {
        return level != null ? level.getLevelData().getRespawnData().pos().getZ() : spawnZ;
    }

    public long getWorldTotalTime() {
        return level != null ? level.getGameTime() : totalTime;
    }

    public long getWorldTime() {
        return level != null ? level.getDayTime() : worldTime;
    }

    public long getSizeOnDisk() {
        return 0L;
    }

    public NBTTagCompound getPlayerNBTTagCompound() {
        return null;
    }

    public void setSpawnX(int x) {
        setSpawn(new BlockPos(x, getSpawnY(), getSpawnZ()));
    }

    public void setSpawnY(int y) {
        setSpawn(new BlockPos(getSpawnX(), y, getSpawnZ()));
    }

    public void setSpawnZ(int z) {
        setSpawn(new BlockPos(getSpawnX(), getSpawnY(), z));
    }

    public void setWorldTotalTime(long time) {
        var s = server();
        if (s != null) s.setGameTime(time);
        else totalTime = time;
    }

    public void setWorldTime(long time) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl) sl.setDayTime(time);
        else worldTime = time;
    }

    public void setSpawn(BlockPos pos) {
        if (level != null && level.getLevelData() instanceof net.minecraft.world.level.storage.WritableLevelData w) {
            w.setSpawn(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), w.getRespawnData().yaw());
            return;
        }
        spawnX = pos.getX();
        spawnY = pos.getY();
        spawnZ = pos.getZ();
    }

    public String getWorldName() {
        var s = server();
        return s != null ? s.getLevelName() : levelName;
    }

    public void setWorldName(String name) {
        levelName = name;
    }

    public int getSaveVersion() {
        return saveVersion;
    }

    public void setSaveVersion(int version) {
        saveVersion = version;
    }

    public long getLastTimePlayed() {
        return System.currentTimeMillis();
    }

    public int getCleanWeatherTime() {
        var s = server();
        return s != null ? s.getClearWeatherTime() : cleanWeatherTime;
    }

    public void setCleanWeatherTime(int time) {
        var s = server();
        if (s != null) s.setClearWeatherTime(time);
        else cleanWeatherTime = time;
    }

    public boolean isThundering() {
        return level != null ? level.getLevelData().isThundering() : thundering;
    }

    public void setThundering(boolean value) {
        var s = server();
        if (s != null) s.setThundering(value);
        else thundering = value;
    }

    public int getThunderTime() {
        var s = server();
        return s != null ? s.getThunderTime() : thunderTime;
    }

    public void setThunderTime(int time) {
        var s = server();
        if (s != null) s.setThunderTime(time);
        else thunderTime = time;
    }

    public boolean isRaining() {
        return level != null ? level.getLevelData().isRaining() : raining;
    }

    public void setRaining(boolean value) {
        if (level != null && level.getLevelData() instanceof net.minecraft.world.level.storage.WritableLevelData w) w.setRaining(value);
        else raining = value;
    }

    public int getRainTime() {
        var s = server();
        return s != null ? s.getRainTime() : rainTime;
    }

    public void setRainTime(int time) {
        var s = server();
        if (s != null) s.setRainTime(time);
        else rainTime = time;
    }

    public GameType getGameType() {
        var s = server();
        return s != null ? GameType.mcc$of(s.getGameType()) : gameType;
    }

    public boolean isMapFeaturesEnabled() {
        if (level instanceof net.minecraft.server.level.ServerLevel sl) return sl.getServer().getWorldData().worldGenOptions().generateStructures();
        return mapFeaturesEnabled;
    }

    public void setMapFeaturesEnabled(boolean enabled) {
        mapFeaturesEnabled = enabled;
    }

    public void setGameType(GameType type) {
        var s = server();
        if (s != null && type.mcc$modern() != null) s.setGameType(type.mcc$modern());
        else gameType = type;
    }

    public boolean isHardcoreModeEnabled() {
        return level != null ? level.getLevelData().isHardcore() : hardcore;
    }

    public void setHardcore(boolean value) {
        hardcore = value;
    }

    public WorldType getTerrainType() {
        return level != null ? WorldType.mcc$of(level) : terrainType;
    }

    public void setTerrainType(WorldType type) {
        terrainType = type;
    }

    public String getGeneratorOptions() {
        if ((generatorOptions == null || generatorOptions.isEmpty()) && level instanceof net.minecraft.server.level.ServerLevel s) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122.of(s.getServer());
        }
        return generatorOptions == null ? "" : generatorOptions;
    }

    public boolean areCommandsAllowed() {
        var s = server();
        return s != null ? s.isAllowCommands() : allowCommands;
    }

    public void setAllowCommands(boolean allow) {
        allowCommands = allow;
    }

    public boolean isInitialized() {
        var s = server();
        return s != null ? s.isInitialized() : initialized;
    }

    public void setServerInitialized(boolean value) {
        var s = server();
        if (s != null) s.setInitialized(value);
        else initialized = value;
    }

    public GameRules getGameRulesInstance() {
        if (level != null) return GameRules.mcc$of(org.kylebeep.legacyconnector.core.OldRules.of(level), level.getServer());
        if (gameRules == null) gameRules = new GameRules();
        return gameRules;
    }

    public EnumDifficulty getDifficulty() {
        return level != null ? EnumDifficulty.mcc$of(level.getDifficulty()) : difficulty;
    }

    public void setDifficulty(EnumDifficulty value) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && value != null) sl.getServer().setDifficulty(value.mcc$modern(), true);
        else difficulty = value;
    }

    public boolean isDifficultyLocked() {
        return level != null ? level.getLevelData().isDifficultyLocked() : difficultyLocked;
    }

    public void setDifficultyLocked(boolean locked) {
        difficultyLocked = locked;
    }

    /*
     * The border settings. The info of a running server level is a view of that level's border; any other info (read from a tag, a copy, a mod's
     * own subclass for its dimension) keeps what was set on it, null until then.
     */
    private Double mcc$borderCenterX;
    private Double mcc$borderCenterZ;
    private Double mcc$borderSize;
    private Double mcc$borderSafeZone;
    private Double mcc$borderDamagePerBlock;
    private Integer mcc$borderWarningDistance;
    private Integer mcc$borderWarningTime;
    private Double mcc$borderLerpTarget;
    private Long mcc$borderLerpTime;

    private net.minecraft.world.level.border.WorldBorder liveBorder() {
        return ownView && level instanceof net.minecraft.server.level.ServerLevel ? level.getWorldBorder() : null;
    }

    public double getBorderCenterX() {
        if (mcc$borderCenterX != null) return mcc$borderCenterX;
        return level != null ? level.getWorldBorder().getCenterX() : 0.0D;
    }

    public double getBorderCenterZ() {
        if (mcc$borderCenterZ != null) return mcc$borderCenterZ;
        return level != null ? level.getWorldBorder().getCenterZ() : 0.0D;
    }

    public double getBorderSize() {
        if (mcc$borderSize != null) return mcc$borderSize;
        return level != null ? level.getWorldBorder().getSize() : 6.0E7D;
    }

    public double getBorderSafeZone() {
        if (mcc$borderSafeZone != null) return mcc$borderSafeZone;
        return level != null ? level.getWorldBorder().getDamageSafeZone() : 5.0D;
    }

    public double getBorderDamagePerBlock() {
        if (mcc$borderDamagePerBlock != null) return mcc$borderDamagePerBlock;
        return level != null ? level.getWorldBorder().getDamagePerBlock() : 0.2D;
    }

    public int getBorderWarningDistance() {
        if (mcc$borderWarningDistance != null) return mcc$borderWarningDistance;
        return level != null ? level.getWorldBorder().getWarningBlocks() : 5;
    }

    public int getBorderWarningTime() {
        if (mcc$borderWarningTime != null) return mcc$borderWarningTime;
        return level != null ? level.getWorldBorder().getWarningTime() : 15;
    }

    public double getBorderLerpTarget() {
        if (mcc$borderLerpTarget != null) return mcc$borderLerpTarget;
        return level != null ? level.getWorldBorder().getLerpTarget() : getBorderSize();
    }

    public long getBorderLerpTime() {
        if (mcc$borderLerpTime != null) return mcc$borderLerpTime;
        return level != null ? level.getWorldBorder().getLerpTime() : 0L;
    }

    /** 1.12's setter of the border's centre; its MCP name is get, with a value. */
    public void getBorderCenterX(double value) {
        var border = liveBorder();
        if (border != null) border.setCenter(value, border.getCenterZ());
        else mcc$borderCenterX = value;
    }

    /** 1.12's setter of the border's centre; its MCP name is get, with a value. */
    public void getBorderCenterZ(double value) {
        var border = liveBorder();
        if (border != null) border.setCenter(border.getCenterX(), value);
        else mcc$borderCenterZ = value;
    }

    /** The border's width now; a border on its way to another width carries on from here. */
    public void setBorderSize(double value) {
        var border = liveBorder();
        if (border == null) mcc$borderSize = value;
        else if (border.getLerpTime() > 0L) border.lerpSizeBetween(value, border.getLerpTarget(), border.getLerpTime());
        else border.setSize(value);
    }

    /** The width the border moves to, over {@link #setBorderLerpTime}: both are needed, in either order, before a live border starts to move. */
    public void setBorderLerpTarget(double value) {
        mcc$borderLerpTarget = value;
        startLerp();
    }

    public void setBorderLerpTime(long value) {
        mcc$borderLerpTime = value;
        startLerp();
    }

    private void startLerp() {
        var border = liveBorder();
        if (border == null) return;
        double target = mcc$borderLerpTarget != null ? mcc$borderLerpTarget : border.getLerpTarget();
        long time = mcc$borderLerpTime != null ? mcc$borderLerpTime : border.getLerpTime();
        if (time > 0L && target != border.getSize()) border.lerpSizeBetween(border.getSize(), target, time);
        else if (mcc$borderLerpTarget == null || mcc$borderLerpTime == null) return; // the other half is still to come
        mcc$borderLerpTarget = null;
        mcc$borderLerpTime = null;
    }

    public void setBorderSafeZone(double value) {
        var border = liveBorder();
        if (border != null) border.setSafeZone(value);
        else mcc$borderSafeZone = value;
    }

    public void setBorderDamagePerBlock(double value) {
        var border = liveBorder();
        if (border != null) border.setDamagePerBlock(value);
        else mcc$borderDamagePerBlock = value;
    }

    public void setBorderWarningDistance(int value) {
        var border = liveBorder();
        if (border != null) border.setWarningBlocks(value);
        else mcc$borderWarningDistance = value;
    }

    public void setBorderWarningTime(int value) {
        var border = liveBorder();
        if (border != null) border.setWarningTime(value);
        else mcc$borderWarningTime = value;
    }

    /** What the coremods' containers found in the level.dat of the running server's world ({@code WorldAccessContainer.readData}). */
    public static volatile java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase> mcc$properties;
    private java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase> additionalProperties;

    /** Forge: only the first map given is taken. */
    public void setAdditionalProperties(java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase> properties) {
        if (additionalProperties == null) additionalProperties = properties;
    }

    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase getAdditionalProperty(String name) {
        var properties = additionalProperties == null && mcc$saved() ? mcc$properties : additionalProperties;
        return properties == null ? null : properties.get(name);
    }

    private boolean mcc$saved() {
        return level instanceof net.minecraft.server.level.ServerLevel;
    }

    /** Per-dimension data kept in level.dat (by dimension id), one table for all worlds of the server. The tag is the one that is saved. */
    public synchronized NBTTagCompound getDimensionData(int dimension) {
        if (mcc$saved()) {
            var saved = org.kylebeep.legacyconnector.core.WorldNotes.dimension(dimension);
            return saved == null ? new NBTTagCompound() : new NBTTagCompound(saved);
        }
        NBTTagCompound tag = dimensionData.get(dimension);
        return tag == null ? new NBTTagCompound() : tag;
    }

    public synchronized void setDimensionData(int dimension, NBTTagCompound tag) {
        if (mcc$saved()) org.kylebeep.legacyconnector.core.WorldNotes.dimension(dimension, tag == null ? null : tag.mcc$modern());
        else dimensionData.put(dimension, tag);
    }

    public NBTTagCompound getDimensionData(legacyconnector.v1_12_2.net.minecraft.world.DimensionType type) {
        return getDimensionData(type.getId());
    }

    public void setDimensionData(legacyconnector.v1_12_2.net.minecraft.world.DimensionType type, NBTTagCompound tag) {
        setDimensionData(type.getId(), tag);
    }

    public int getVersionId() {
        return 1343;
    }

    public boolean isVersionSnapshot() {
        return false;
    }

    public String getVersionName() {
        return "1.12.2";
    }

    /** Forge: a copy of the level.dat data compound with the player tag. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound cloneNBTCompound(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound playerNbt) {
        legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setString("LevelName", getWorldName() == null ? "" : getWorldName());
        tag.setLong("RandomSeed", getSeed());
        tag.setLong("Time", getWorldTotalTime());
        tag.setLong("DayTime", getWorldTime());
        tag.setLong("LastPlayed", getLastTimePlayed());
        tag.setBoolean("hardcore", isHardcoreModeEnabled());
        tag.setBoolean("allowCommands", areCommandsAllowed());
        tag.setString("generatorName", getTerrainType() == null ? "default" : getTerrainType().getName());
        tag.setString("generatorOptions", getGeneratorOptions() == null ? "" : getGeneratorOptions());
        tag.setDouble("BorderCenterX", getBorderCenterX());
        tag.setDouble("BorderCenterZ", getBorderCenterZ());
        tag.setDouble("BorderSize", getBorderSize());
        tag.setLong("BorderSizeLerpTime", getBorderLerpTime());
        tag.setDouble("BorderSizeLerpTarget", getBorderLerpTarget());
        tag.setDouble("BorderSafeZone", getBorderSafeZone());
        tag.setDouble("BorderDamagePerBlock", getBorderDamagePerBlock());
        tag.setInteger("BorderWarningBlocks", getBorderWarningDistance());
        tag.setInteger("BorderWarningTime", getBorderWarningTime());
        if (playerNbt != null) tag.setTag("Player", playerNbt);
        return tag;
    }
}
