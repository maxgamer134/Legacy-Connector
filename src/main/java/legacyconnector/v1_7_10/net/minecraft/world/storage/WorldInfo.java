package legacyconnector.v1_7_10.net.minecraft.world.storage;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import net.minecraft.world.level.Level;

/** Read-mostly view of a modern level's data in the legacy shape. */
public class WorldInfo {
    /** World type legacy code sees on the server (a mod's own type, e.g. BIOMESOP, when its biomes are placed). */
    public static volatile WorldType mcc$overworldType = WorldType.DEFAULT;

    private final World world;

    /** 1.7.10's empty info, what a mod's own subclass may start from: values of its own, Java's defaults. */
    protected WorldInfo() {
        this.world = null;
        this.mcc$nbt = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        mcc$nbt.setBoolean("MapFeatures", false);
        mcc$nbt.setBoolean("initialized", false);
    }

    public WorldInfo(World world) {
        this.world = world;
    }

    /** The level.dat data of a detached view (see {@link #WorldInfo(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound)}); null for a view of a world. */
    private legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound mcc$nbt;

    /** A standalone info read from level.dat style data (seed, name, times, spawn, flags): what mods build to inspect a saved world. */
    public WorldInfo(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound nbt) {
        this.world = null;
        this.mcc$nbt = nbt == null ? new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()
                : (legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound) nbt.copy(); // 1.7.10 read it; its own changes never reached it
        if (!mcc$nbt.hasKey("generatorName", 8)) mcc$nbt.removeTag("generatorOptions"); // read only beside a generator's name
    }

    /** A standalone info for new world settings (what a mod's own save handler builds before the first save). */
    public WorldInfo(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings, String name) {
        this.world = null;
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setLong("RandomSeed", settings.getSeed());
        tag.setString("LevelName", name);
        tag.setInteger("GameType", settings.getGameType() == null ? 0 : settings.getGameType().getID());
        tag.setBoolean("MapFeatures", settings.isMapFeaturesEnabled());
        tag.setBoolean("hardcore", settings.getHardcoreEnabled());
        tag.setBoolean("allowCommands", settings.areCommandsAllowed());
        if (settings.getTerrainType() != null) {
            tag.setString("generatorName", settings.getTerrainType().getWorldTypeName());
            tag.setInteger("generatorVersion", settings.getTerrainType().getGeneratorVersion()); // without it "default" reads as 1.1's
        }
        tag.setString("generatorOptions", settings.field_82751_h == null ? "" : settings.field_82751_h);
        tag.setBoolean("initialized", false);
        this.mcc$nbt = tag;
    }

    /** A copy that goes its own way: what a mod's own info of a dimension starts from. As in 1.7.10 the rules object is the same one. */
    public WorldInfo(WorldInfo other) {
        this(other.getNBTTagCompound());
        mcc$nbt.setLong("LastPlayed", other.getLastTimePlayed()); // the tag is stamped with now
        mcc$rules = other.getGameRulesInstance();
    }

    /** Changes the game mode: on a live world the server's default mode, on a detached info its saved data. */
    public void setGameType(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType type) {
        if (type == null || type.getID() < 0) return;
        if (saved() != null) {
            saved().setInteger("GameType", type.getID());
            return;
        }
        if (derived()) return;
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (current != null) current.setDefaultGameType(net.minecraft.world.level.GameType.byId(type.getID()));
    }

    /** The field of the game mode, which mods read and write by reflection (NEI 1.0.5 switches the mode with it). */
    public static legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType mcc$get$theGameType(WorldInfo self) {
        return self.getGameType();
    }

    public static void mcc$set$theGameType(WorldInfo self, legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType type) {
        self.setGameType(type);
    }

    private int mcc$saveVersion = 19133;

    /** Records the save format version (a detached info keeps it in its data; a live world is always saved in the host's format). */
    public void setSaveVersion(int version) {
        mcc$saveVersion = version;
        if (saved() != null) saved().setInteger("version", version);
    }

    /** The detached data when this is not a view of a world, else null. */
    private legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound saved() {
        return world == null ? mcc$nbt : null;
    }

    private Level level() {
        return world == null ? null : world.mcc$homeLevel();
    }

    /** The info of a server's other dimension: 1.7.10's DerivedWorldInfo, whose setters do nothing (one server has one spawn, game type and world type). */
    private boolean derived() {
        return level() instanceof net.minecraft.server.level.ServerLevel s && s.dimension() != Level.OVERWORLD;
    }

    public long getSeed() {
        if (saved() != null) return saved().getLong("RandomSeed");
        Level level = level();
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            return serverLevel.getSeed();
        }
        if (level != null && level.getServer() != null) {
            return level.getServer().getWorldData().worldGenOptions().seed();
        }
        return 0L;
    }

    public WorldType getTerrainType() {
        if (saved() != null) {
            WorldType type = saved().hasKey("generatorName", 8) ? WorldType.parseWorldType(saved().getString("generatorName")) : null;
            if (type == null) return WorldType.DEFAULT;
            return type.isVersioned() ? type.getWorldTypeForGeneratorVersion(saved().hasKey("generatorVersion", 99) ? saved().getInteger("generatorVersion") : 0) : type;
        }
        Level level = level();
        // one world has one type: the info of another dimension answered the overworld's
        return level != null && level.isClientSide ? WorldType.mcc$onClient(level) : mcc$overworldType;
    }

    public void setTerrainType(WorldType type) {
        if (type == null) return;
        if (saved() != null) {
            saved().setString("generatorName", type.getWorldTypeName());
            saved().setInteger("generatorVersion", type.getGeneratorVersion());
        } else if (level() != null && level().isClientSide) {
            org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.set("1.7.10", level(), type.getWorldTypeName());
        } else if (!derived()) mcc$overworldType = type;
    }

    public String getGeneratorOptions() {
        if (saved() != null) return saved().getString("generatorOptions");
        return level() instanceof net.minecraft.server.level.ServerLevel s ? org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122.of(s.getServer()) : "";
    }

    /** The dimension a world with a modded provider uses for its vanilla fields: always the overworld here. */
    public int getVanillaDimension() {
        return saved() != null ? saved().getCompoundTag("Player").getInteger("Dimension") : 0; // a read info: where its player was saved
    }

    private String mcc$worldNameOverride;

    /** Renames the world as legacy code sees it ({@link #getWorldName} and the saved {@code LevelName}); the modern level settings keep their own. */
    public void setWorldName(String name) {
        if (saved() != null) saved().setString("LevelName", name == null ? "" : name);
        else this.mcc$worldNameOverride = name;
    }

    public String getWorldName() {
        if (mcc$worldNameOverride != null) return mcc$worldNameOverride;
        if (saved() != null) return saved().getString("LevelName");
        Level level = level();
        return level != null && level.getServer() != null ? level.getServer().getWorldData().getLevelName() : "world";
    }

    public long getWorldTime() {
        if (saved() != null) return saved().hasKey("DayTime", 99) ? saved().getLong("DayTime") : saved().getLong("Time");
        Level level = level();
        return level == null ? 0L : level.getDayTime();
    }

    public long getWorldTotalTime() {
        if (saved() != null) return saved().getLong("Time");
        Level level = level();
        return level == null ? 0L : level.getGameTime();
    }

    /** Sets the world's total tick count (1.7.10's {@code incrementTotalWorldTime}; the game time of the level). */
    public void incrementTotalWorldTime(long time) {
        if (saved() != null) {
            saved().setLong("Time", time);
            return;
        }
        data(d -> d.setGameTime(time));
    }

    public boolean isRaining() {
        if (saved() != null) return saved().getBoolean("raining");
        Level level = level();
        return level != null && level.isRaining();
    }

    public boolean isThundering() {
        if (saved() != null) return saved().getBoolean("thundering");
        Level level = level();
        return level != null && level.isThundering();
    }

    private void weather(java.util.function.Consumer<net.minecraft.server.level.ServerLevel> change) {
        Level level = level();
        if (level instanceof net.minecraft.server.level.ServerLevel server && !org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.late(server, () -> change.accept(server))) change.accept(server);
    }

    /**
     * Each setter changes only its own field, as in 1.7.10, and the write goes through the level's OWN data: the overworld's for the
     * overworld, a legacy mod dimension's weather of its own (core/DimensionWeather) for that dimension, and for other secondary
     * dimensions a derived view whose setters do nothing, as 1.7.10's DerivedWorldInfo ignored them. Writing the overworld's data from every dimension let a mod
     * dimension's own weather cycle (its provider's updateWeather, called every tick) start the overworld's rain every minute or so, even
     * with doWeatherCycle off and right after /weather clear.
     */
    private void data(java.util.function.Consumer<net.minecraft.world.level.storage.ServerLevelData> change) {
        weather(l -> {
            if (l.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData own) change.accept(own);
        });
    }

    public void setRaining(boolean raining) {
        if (saved() != null) {
            saved().setBoolean("raining", raining);
            return;
        }
        data(d -> {
            d.setRaining(raining);
            if (!raining) d.setClearWeatherTime(0);
        });
    }

    public void setThundering(boolean thundering) {
        if (saved() != null) {
            saved().setBoolean("thundering", thundering);
            return;
        }
        data(d -> d.setThundering(thundering));
    }

    public void setRainTime(int ticks) {
        if (saved() != null) {
            saved().setInteger("rainTime", ticks);
            return;
        }
        data(d -> {
            d.setRainTime(ticks);
            if (ticks > 0) d.setClearWeatherTime(0);
        });
    }

    public void setThunderTime(int ticks) {
        if (saved() != null) {
            saved().setInteger("thunderTime", ticks);
            return;
        }
        data(d -> d.setThunderTime(ticks));
    }

    public int getRainTime() {
        if (saved() != null) return saved().getInteger("rainTime");
        Level level = level();
        return level instanceof net.minecraft.server.level.ServerLevel l && l.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData own ? mcc$until(own.getRainTime(), own.isRaining(), own.getClearWeatherTime()) : 0;
    }

    public int getThunderTime() {
        if (saved() != null) return saved().getInteger("thunderTime");
        Level level = level();
        return level instanceof net.minecraft.server.level.ServerLevel l && l.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData own ? mcc$until(own.getThunderTime(), own.isThundering(), own.getClearWeatherTime()) : 0;
    }

    /** Ticks until the weather changes: a dry spell the modern game holds apart (its own counter rests at 0 or 1 meanwhile) was one number in 1.7.10. */
    static int mcc$until(int counter, boolean active, int clear) {
        return active ? counter : counter + clear;
    }

    public void setWorldTime(long time) {
        if (saved() != null) {
            saved().setLong("DayTime", time);
            return;
        }
        weather(l -> org.kylebeep.legacyconnector.core.LevelClocks.itself(() -> l.setDayTime(time)));
    }

    public boolean isHardcoreModeEnabled() {
        if (saved() != null) return saved().getBoolean("hardcore");
        Level level = level();
        return level != null && level.getLevelData().isHardcore();
    }

    public boolean areCommandsAllowed() {
        if (saved() != null) return saved().hasKey("allowCommands", 99) ? saved().getBoolean("allowCommands")
                : getGameType() == legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.CREATIVE;
        return true;
    }

    public boolean isMapFeaturesEnabled() {
        if (saved() != null) return !saved().hasKey("MapFeatures") || saved().getBoolean("MapFeatures");
        Level level = level();
        return level == null || level.getServer() == null || level.getServer().getWorldData().worldGenOptions().generateStructures();
    }

    public int getSpawnX() {
        if (saved() != null) return saved().getInteger("SpawnX");
        Level level = level();
        return level == null ? 0 : level.getSharedSpawnPos().getX();
    }

    public int getSpawnY() {
        if (saved() != null) return saved().getInteger("SpawnY");
        Level level = level();
        return level == null ? 64 : level.getSharedSpawnPos().getY();
    }

    public int getSpawnZ() {
        if (saved() != null) return saved().getInteger("SpawnZ");
        Level level = level();
        return level == null ? 0 : level.getSharedSpawnPos().getZ();
    }

    public legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType getGameType() {
        if (saved() != null) return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.getByID(saved().getInteger("GameType"));
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (current != null) return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.getByID(current.getDefaultGameType().getId());
        return legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.SURVIVAL;
    }

    /** The save format version of level.dat: 19133, the Anvil format every 1.7.10 world was saved in. */
    public int getSaveVersion() {
        if (saved() != null) return saved().getInteger("version");
        return mcc$saveVersion;
    }

    private boolean mcc$initialized;

    /** Whether the world finished its first setup (spawn chosen): a loaded level always has; a mod's own world once it says so. */
    public boolean isInitialized() {
        if (saved() != null) return !saved().hasKey("initialized", 99) || saved().getBoolean("initialized");
        return level() != null || mcc$initialized;
    }

    public void setServerInitialized(boolean initialized) {
        if (saved() != null) saved().setBoolean("initialized", initialized);
        this.mcc$initialized = initialized;
    }

    /** A detached info's own rules. */
    private legacyconnector.v1_7_10.net.minecraft.world.GameRules mcc$rules;

    public legacyconnector.v1_7_10.net.minecraft.world.GameRules getGameRulesInstance() {
        if (saved() != null) {
            if (mcc$rules == null) {
                mcc$rules = new legacyconnector.v1_7_10.net.minecraft.world.GameRules();
                if (saved().hasKey("GameRules", 10)) mcc$rules.readGameRulesFromNBT(saved().getCompoundTag("GameRules"));
            }
            return mcc$rules;
        }
        return legacyconnector.v1_7_10.net.minecraft.world.GameRules.mcc$of(level());
    }

    /** Moves the world spawn (the server's shared spawn point). */
    public void setSpawnPosition(int x, int y, int z) {
        if (saved() != null) {
            saved().setInteger("SpawnX", x);
            saved().setInteger("SpawnY", y);
            saved().setInteger("SpawnZ", z);
            return;
        }
        if (derived()) return;
        weather(l -> l.setDefaultSpawnPos(new net.minecraft.core.BlockPos(x, y, z), l.getSharedSpawnAngle()));
    }

    public void setSpawnX(int x) {
        setSpawnPosition(x, getSpawnY(), getSpawnZ());
    }

    public void setSpawnY(int y) {
        setSpawnPosition(getSpawnX(), y, getSpawnZ());
    }

    public void setSpawnZ(int z) {
        setSpawnPosition(getSpawnX(), getSpawnY(), z);
    }

    /** What the coremods' containers found in the level.dat of the running server's world ({@code WorldAccessContainer.readData}). */
    public static volatile java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase> mcc$properties;

    private java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase> mcc$additional;

    public void setAdditionalProperties(java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase> properties) {
        if (mcc$additional == null) this.mcc$additional = properties;
    }

    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase getAdditionalProperty(String name) {
        var properties = mcc$additional == null && level() instanceof net.minecraft.server.level.ServerLevel ? mcc$properties : mcc$additional;
        return properties == null ? null : properties.get(name);
    }

    private long mcc$sizeAt;
    private long mcc$size;

    /** The bytes the world's save folder takes on disk (counted at most every ten seconds); a detached info reports its saved {@code SizeOnDisk}. */
    public long getSizeOnDisk() {
        if (saved() != null) return saved().getLong("SizeOnDisk");
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0L;
        long now = System.currentTimeMillis();
        if (now - mcc$sizeAt < 10_000L) return mcc$size;
        long total = 0L;
        try (var files = java.nio.file.Files.walk(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT))) {
            for (var path : (Iterable<java.nio.file.Path>) files::iterator) {
                if (java.nio.file.Files.isRegularFile(path)) total += java.nio.file.Files.size(path);
            }
        } catch (java.io.IOException | RuntimeException e) {
            return mcc$size;
        }
        mcc$sizeAt = now;
        mcc$size = total;
        return total;
    }

    /** The level data with the given player compound under {@code Player} (1.7.10's {@code cloneNBTCompound}); left out when null. */
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound cloneNBTCompound(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound player) {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = getNBTTagCompound();
        if (player != null) tag.setTag("Player", player);
        else tag.removeTag("Player");
        return tag;
    }

    /** The player saved with a detached info (a single player world's owner), or null. */
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound getPlayerNBTTagCompound() {
        return saved() != null && saved().hasKey("Player", 10) ? saved().getCompoundTag("Player") : null;
    }

    /** When a detached info was last saved; a running world is being played now. */
    public long getLastTimePlayed() {
        return saved() != null ? saved().getLong("LastPlayed") : System.currentTimeMillis();
    }

    /** The level data as 1.7.10 saved it ({@code level.dat}'s Data compound): a copy of the detached data, or the live world's values. */
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound getNBTTagCompound() {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setLong("RandomSeed", getSeed());
        WorldType type = getTerrainType();
        tag.setString("generatorName", type.getWorldTypeName());
        tag.setInteger("generatorVersion", type.getGeneratorVersion());
        tag.setString("generatorOptions", getGeneratorOptions());
        tag.setInteger("GameType", getGameType().getID());
        tag.setLong("SizeOnDisk", getSizeOnDisk());
        tag.setLong("LastPlayed", System.currentTimeMillis());
        tag.setInteger("version", getSaveVersion());
        tag.setString("LevelName", getWorldName());
        tag.setLong("Time", getWorldTotalTime());
        tag.setLong("DayTime", getWorldTime());
        tag.setInteger("SpawnX", getSpawnX());
        tag.setInteger("SpawnY", getSpawnY());
        tag.setInteger("SpawnZ", getSpawnZ());
        tag.setBoolean("raining", isRaining());
        tag.setInteger("rainTime", getRainTime());
        tag.setBoolean("thundering", isThundering());
        tag.setInteger("thunderTime", getThunderTime());
        tag.setBoolean("hardcore", isHardcoreModeEnabled());
        tag.setBoolean("allowCommands", areCommandsAllowed());
        tag.setBoolean("MapFeatures", isMapFeaturesEnabled());
        tag.setBoolean("initialized", isInitialized());
        tag.setTag("GameRules", getGameRulesInstance().writeGameRulesToNBT());
        if (saved() != null && saved().hasKey("Player", 10)) tag.setTag("Player", saved().getCompoundTag("Player").copy());
        return tag;
    }

    // Members125 batch 1

    /** 1.2.5 {@code WorldData.getDefaultGamemode()}: the game type (0 survival, 1 creative) newly joined players start in. */
    public int mcc125$getDefaultGamemode() {
        return getGameType().getID();
    }
}
