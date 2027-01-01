package legacyconnector.v1_12_2.net.minecraft.world.storage;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameRules;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;

/**
 * 1.12.2 world properties. For a modern level it is a view over the level's data (time, weather, spawn, game mode, rules are the
 * live values); a WorldInfo a mod builds or copies itself keeps its own values.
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
    /* The "Version" compound of a level.dat. A running level's info answers 1.12.2's own. */
    private String versionName;
    private int versionId;
    private boolean versionSnapshot;
    /** The dimension the saved player is in; no getter, mods reach it by reflection. */
    private int dimension;
    /* What a saved level.dat says about its last play. A running level's info has none of it. */
    private long lastTimePlayed;
    private long sizeOnDisk;
    private NBTTagCompound playerTag;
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
        if (nbt.hasKey("Version", 10)) {
            NBTTagCompound version = nbt.getCompoundTag("Version");
            versionName = version.getString("Name");
            versionId = version.getInteger("Id");
            versionSnapshot = version.getBoolean("Snapshot");
        }
        randomSeed = nbt.getLong("RandomSeed");
        if (nbt.hasKey("generatorName", 8)) { // the options are read only beside a generator's name
            WorldType t = WorldType.byName(nbt.getString("generatorName"));
            if (t == null) t = WorldType.DEFAULT;
            else if (t.isVersioned()) t = t.getWorldTypeForGeneratorVersion(nbt.hasKey("generatorVersion", 99) ? nbt.getInteger("generatorVersion") : 0);
            terrainType = t;
            if (nbt.hasKey("generatorOptions", 8)) generatorOptions = nbt.getString("generatorOptions");
        }
        gameType = GameType.getByID(nbt.getInteger("GameType"));
        mapFeaturesEnabled = !nbt.hasKey("MapFeatures") || nbt.getBoolean("MapFeatures");
        spawnX = nbt.getInteger("SpawnX");
        spawnY = nbt.getInteger("SpawnY");
        spawnZ = nbt.getInteger("SpawnZ");
        totalTime = nbt.getLong("Time");
        worldTime = nbt.hasKey("DayTime") ? nbt.getLong("DayTime") : totalTime;
        levelName = nbt.getString("LevelName");
        saveVersion = nbt.getInteger("version");
        raining = nbt.getBoolean("raining");
        rainTime = nbt.getInteger("rainTime");
        thundering = nbt.getBoolean("thundering");
        thunderTime = nbt.getInteger("thunderTime");
        hardcore = nbt.getBoolean("hardcore");
        allowCommands = nbt.hasKey("allowCommands") ? nbt.getBoolean("allowCommands") : gameType == GameType.CREATIVE;
        lastTimePlayed = nbt.getLong("LastPlayed");
        sizeOnDisk = nbt.getLong("SizeOnDisk");
        cleanWeatherTime = nbt.getInteger("clearWeatherTime");
        if (nbt.hasKey("Player", 10)) {
            playerTag = nbt.getCompoundTag("Player");
            dimension = playerTag.getInteger("Dimension");
        }
        if (nbt.hasKey("GameRules", 10)) {
            gameRules = new GameRules();
            gameRules.readFromNBT(nbt.getCompoundTag("GameRules"));
        }
        initialized = !nbt.hasKey("initialized") || nbt.getBoolean("initialized");
        difficulty = nbt.hasKey("Difficulty", 99) ? EnumDifficulty.byId(nbt.getByte("Difficulty")) : null; // none saved: none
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

    /**
     * An info of its own with what {@code other} shows now, also when that is a running level's: nothing set on the copy reaches the level.
     * As in 1.12.2 the rules object is the same one, and the clear weather time, version and dimension data are not taken over.
     */
    public WorldInfo(WorldInfo other) {
        this.level = null;
        copyFrom(other);
    }

    public WorldInfo(legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings, String name) {
        this.level = null;
        populateFromWorldSettings(settings);
        this.levelName = name;
        this.spawnY = 0;
        this.saveVersion = 0;
    }

    /** An info of a level.dat the game itself wrote: to a 1.12.2 mod that world is a 1.12.2 one, whatever newer version the file names. */
    public static WorldInfo mcc$ofHostSave(NBTTagCompound data) {
        WorldInfo info = new WorldInfo(data);
        if (info.versionId > 1343) {
            info.versionName = "1.12.2";
            info.versionId = 1343;
            info.versionSnapshot = false;
        }
        return info;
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
        lastTimePlayed = o.getLastTimePlayed();
        sizeOnDisk = o.getSizeOnDisk();
        playerTag = o.getPlayerNBTTagCompound();
        dimension = o.dimension;
        saveVersion = o.getSaveVersion();
        mapFeaturesEnabled = o.isMapFeaturesEnabled();
        allowCommands = o.areCommandsAllowed();
        initialized = o.isInitialized();
        difficultyLocked = o.isDifficultyLocked();
        gameRules = o.getGameRulesInstance();
        mcc$borderCenterX = o.getBorderCenterX();
        mcc$borderCenterZ = o.getBorderCenterZ();
        mcc$borderSize = o.getBorderSize();
        mcc$borderLerpTime = o.getBorderLerpTime();
        mcc$borderLerpTarget = o.getBorderLerpTarget();
        mcc$borderSafeZone = o.getBorderSafeZone();
        mcc$borderDamagePerBlock = o.getBorderDamagePerBlock();
        mcc$borderWarningDistance = o.getBorderWarningDistance();
        mcc$borderWarningTime = o.getBorderWarningTime();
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
        return level != null ? level.getLevelData().getSpawnPos().getX() : spawnX;
    }

    public int getSpawnY() {
        return level != null ? level.getLevelData().getSpawnPos().getY() : spawnY;
    }

    public int getSpawnZ() {
        return level != null ? level.getLevelData().getSpawnPos().getZ() : spawnZ;
    }

    public long getWorldTotalTime() {
        return level != null ? level.getGameTime() : totalTime;
    }

    public long getWorldTime() {
        return level != null ? level.getDayTime() : worldTime;
    }

    public long getSizeOnDisk() {
        return sizeOnDisk;
    }

    /** The player saved with the world (a single player world's owner), or null. */
    public NBTTagCompound getPlayerNBTTagCompound() {
        return playerTag;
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
        if (level instanceof net.minecraft.server.level.ServerLevel sl) org.kylebeep.legacyconnector.core.LevelClocks.itself(() -> sl.setDayTime(time));
        else worldTime = time;
    }

    public void setSpawn(BlockPos pos) {
        if (level != null && level.getLevelData() instanceof net.minecraft.world.level.storage.WritableLevelData w) {
            w.setSpawn(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), w.getSpawnAngle());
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

    /** When a saved world was last played; a running one is being played now. */
    public long getLastTimePlayed() {
        return level != null ? System.currentTimeMillis() : lastTimePlayed;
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
        if (level != null && level.isClientSide && type != null) {
            org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.set("1.12.2", level, type.getName());
        }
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
        if (level != null) return GameRules.mcc$of(level.getGameRules(), level.getServer());
        if (gameRules == null) gameRules = new GameRules();
        return gameRules;
    }

    public EnumDifficulty getDifficulty() {
        return level != null ? EnumDifficulty.mcc$of(level.getDifficulty()) : difficulty;
    }

    public void setDifficulty(EnumDifficulty value) {
        // the info of another dimension is 1.12.2's DerivedWorldInfo, whose setter does nothing: a server has one difficulty
        if (level instanceof net.minecraft.server.level.ServerLevel other && other.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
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
        return level != null ? level.getWorldBorder().getLerpTarget() : 0.0D;
    }

    public long getBorderLerpTime() {
        if (mcc$borderLerpTime != null) return mcc$borderLerpTime;
        return level != null ? level.getWorldBorder().getLerpRemainingTime() : 0L;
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
        else if (border.getLerpRemainingTime() > 0L) border.lerpSizeBetween(value, border.getLerpTarget(), border.getLerpRemainingTime());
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
        long time = mcc$borderLerpTime != null ? mcc$borderLerpTime : border.getLerpRemainingTime();
        if (time > 0L && target != border.getSize()) border.lerpSizeBetween(border.getSize(), target, time);
        else if (mcc$borderLerpTarget == null || mcc$borderLerpTime == null) return; // the other half is still to come
        mcc$borderLerpTarget = null;
        mcc$borderLerpTime = null;
    }

    public void setBorderSafeZone(double value) {
        var border = liveBorder();
        if (border != null) border.setDamageSafeZone(value);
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
        return level != null ? 1343 : versionId;
    }

    public boolean isVersionSnapshot() {
        return level == null && versionSnapshot;
    }

    public String getVersionName() {
        return level != null ? "1.12.2" : versionName;
    }

    /** The level.dat data compound 1.12.2 writes, with the given player compound, or else the saved one, under {@code Player}. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound cloneNBTCompound(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound playerNbt) {
        NBTTagCompound tag = new NBTTagCompound();
        updateTagCompound(tag, playerNbt != null ? playerNbt : playerTag);
        return tag;
    }

    private void updateTagCompound(NBTTagCompound tag, NBTTagCompound player) {
        NBTTagCompound version = new NBTTagCompound();
        version.setString("Name", "1.12.2");
        version.setInteger("Id", 1343);
        version.setBoolean("Snapshot", false);
        tag.setTag("Version", version);
        tag.setInteger("DataVersion", 1343);
        tag.setLong("RandomSeed", getSeed());
        WorldType type = getTerrainType() == null ? WorldType.DEFAULT : getTerrainType();
        tag.setString("generatorName", type.getName());
        tag.setInteger("generatorVersion", type.getVersion());
        tag.setString("generatorOptions", getGeneratorOptions());
        tag.setInteger("GameType", getGameType().getID());
        tag.setBoolean("MapFeatures", isMapFeaturesEnabled());
        tag.setInteger("SpawnX", getSpawnX());
        tag.setInteger("SpawnY", getSpawnY());
        tag.setInteger("SpawnZ", getSpawnZ());
        tag.setLong("Time", getWorldTotalTime());
        tag.setLong("DayTime", getWorldTime());
        tag.setLong("SizeOnDisk", getSizeOnDisk());
        tag.setLong("LastPlayed", System.currentTimeMillis()); // 1.12.2 stamped the time of the copy, not of the last play
        tag.setString("LevelName", getWorldName() == null ? "" : getWorldName());
        tag.setInteger("version", getSaveVersion());
        tag.setInteger("clearWeatherTime", getCleanWeatherTime());
        tag.setInteger("rainTime", getRainTime());
        tag.setBoolean("raining", isRaining());
        tag.setInteger("thunderTime", getThunderTime());
        tag.setBoolean("thundering", isThundering());
        tag.setBoolean("hardcore", isHardcoreModeEnabled());
        tag.setBoolean("allowCommands", areCommandsAllowed());
        tag.setBoolean("initialized", isInitialized());
        tag.setDouble("BorderCenterX", getBorderCenterX());
        tag.setDouble("BorderCenterZ", getBorderCenterZ());
        tag.setDouble("BorderSize", getBorderSize());
        tag.setLong("BorderSizeLerpTime", getBorderLerpTime());
        tag.setDouble("BorderSafeZone", getBorderSafeZone());
        tag.setDouble("BorderDamagePerBlock", getBorderDamagePerBlock());
        tag.setDouble("BorderSizeLerpTarget", getBorderLerpTarget());
        tag.setDouble("BorderWarningBlocks", getBorderWarningDistance());
        tag.setDouble("BorderWarningTime", getBorderWarningTime());
        legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer.INSTANCE.writeVersionData(tag);
        EnumDifficulty difficultyNow = getDifficulty();
        if (difficultyNow != null) tag.setByte("Difficulty", (byte) difficultyNow.getId());
        tag.setBoolean("DifficultyLocked", isDifficultyLocked());
        tag.setTag("GameRules", getGameRulesInstance().writeToNBT());
        tag.setTag("DimensionData", mcc$dimensions());
        if (player != null) tag.setTag("Player", player);
    }

    /** Every dimension's data that is not empty, under its id. */
    private synchronized NBTTagCompound mcc$dimensions() {
        NBTTagCompound out = new NBTTagCompound();
        if (mcc$saved()) {
            var saved = org.kylebeep.legacyconnector.core.WorldNotes.dimensions(); // a copy
            for (String id : saved.getAllKeys()) {
                if (!saved.getCompound(id).isEmpty()) out.setTag(id, new NBTTagCompound(saved.getCompound(id)));
            }
        } else {
            dimensionData.forEach((id, data) -> {
                if (data != null && !data.isEmpty()) out.setTag(String.valueOf(id), data);
            });
        }
        return out;
    }
}
