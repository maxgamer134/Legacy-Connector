package legacyconnector.v1_12_2.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldSettings;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Every key of a 1.12.2 level.dat through a world info: read, copied, written; and a running level's info beside its copy. */
class WorldInfoKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NBTTagCompound saved() {
        NBTTagCompound version = new NBTTagCompound();
        version.setString("Name", "1.12");
        version.setInteger("Id", 1139);
        version.setBoolean("Snapshot", true);
        NBTTagCompound player = new NBTTagCompound();
        player.setInteger("Score", 7);
        player.setInteger("Dimension", -1);
        NBTTagCompound rules = new NBTTagCompound();
        rules.setString("ownRule", "5");
        rules.setString("keepInventory", "true");
        NBTTagCompound seven = new NBTTagCompound();
        seven.setInteger("boss", 3);
        NBTTagCompound dimensions = new NBTTagCompound();
        dimensions.setTag("7", seven);
        dimensions.setTag("8", new NBTTagCompound());

        NBTTagCompound data = new NBTTagCompound();
        data.setTag("Version", version);
        data.setLong("RandomSeed", 987654321L);
        data.setString("generatorName", "flat");
        data.setString("generatorOptions", "3;7;1");
        data.setInteger("GameType", 2);
        data.setBoolean("MapFeatures", false);
        data.setInteger("SpawnX", 11);
        data.setInteger("SpawnY", 72);
        data.setInteger("SpawnZ", -13);
        data.setLong("Time", 5000L);
        data.setLong("DayTime", 6000L);
        data.setLong("SizeOnDisk", 99L);
        data.setLong("LastPlayed", 1234L);
        data.setString("LevelName", "Old");
        data.setInteger("version", 19132);
        data.setInteger("clearWeatherTime", 40);
        data.setInteger("rainTime", 41);
        data.setBoolean("raining", true);
        data.setInteger("thunderTime", 42);
        data.setBoolean("thundering", true);
        data.setBoolean("hardcore", true);
        data.setBoolean("allowCommands", true);
        data.setBoolean("initialized", false);
        data.setDouble("BorderCenterX", 12.5D);
        data.setDouble("BorderCenterZ", -8.5D);
        data.setDouble("BorderSize", 500.0D);
        data.setLong("BorderSizeLerpTime", 4000L);
        data.setDouble("BorderSizeLerpTarget", 80.0D);
        data.setDouble("BorderSafeZone", 1.0D);
        data.setDouble("BorderDamagePerBlock", 0.4D);
        data.setDouble("BorderWarningBlocks", 9.0D);
        data.setDouble("BorderWarningTime", 11.0D);
        data.setByte("Difficulty", (byte) 3);
        data.setBoolean("DifficultyLocked", true);
        data.setTag("GameRules", rules);
        data.setTag("DimensionData", dimensions);
        data.setTag("Player", player);
        return data;
    }

    private static void holdsWhatACopyTakes(WorldInfo info) {
        assertEquals(987654321L, info.getSeed());
        assertSame(WorldType.FLAT, info.getTerrainType());
        assertEquals("3;7;1", info.getGeneratorOptions());
        assertEquals(GameType.ADVENTURE, info.getGameType());
        assertFalse(info.isMapFeaturesEnabled());
        assertEquals(11, info.getSpawnX());
        assertEquals(72, info.getSpawnY());
        assertEquals(-13, info.getSpawnZ());
        assertEquals(5000L, info.getWorldTotalTime());
        assertEquals(6000L, info.getWorldTime());
        assertEquals(99L, info.getSizeOnDisk());
        assertEquals(1234L, info.getLastTimePlayed());
        assertEquals("Old", info.getWorldName());
        assertEquals(19132, info.getSaveVersion());
        assertEquals(41, info.getRainTime());
        assertTrue(info.isRaining());
        assertEquals(42, info.getThunderTime());
        assertTrue(info.isThundering());
        assertTrue(info.isHardcoreModeEnabled());
        assertTrue(info.areCommandsAllowed());
        assertFalse(info.isInitialized());
        assertEquals(12.5D, info.getBorderCenterX());
        assertEquals(-8.5D, info.getBorderCenterZ());
        assertEquals(500.0D, info.getBorderSize());
        assertEquals(4000L, info.getBorderLerpTime());
        assertEquals(80.0D, info.getBorderLerpTarget());
        assertEquals(1.0D, info.getBorderSafeZone());
        assertEquals(0.4D, info.getBorderDamagePerBlock());
        assertEquals(9, info.getBorderWarningDistance());
        assertEquals(11, info.getBorderWarningTime());
        assertEquals(EnumDifficulty.HARD, info.getDifficulty());
        assertTrue(info.isDifficultyLocked());
        assertEquals(5, info.getGameRulesInstance().getInt("ownRule"));
        assertTrue(info.getGameRulesInstance().getBoolean("keepInventory"));
        assertEquals(7, info.getPlayerNBTTagCompound().getInteger("Score"));
    }

    @Test
    void aTagGoesThroughAndComesOutWhole() {
        NBTTagCompound data = saved();
        WorldInfo info = new WorldInfo(data);
        holdsWhatACopyTakes(info);
        assertEquals("1.12", info.getVersionName());
        assertEquals(1139, info.getVersionId());
        assertTrue(info.isVersionSnapshot());
        assertEquals(40, info.getCleanWeatherTime());
        assertEquals(3, info.getDimensionData(7).getInteger("boss"));

        long before = System.currentTimeMillis();
        NBTTagCompound out = info.cloneNBTCompound(null);
        Set<String> keys = new HashSet<>(data.getKeySet());
        keys.add("DataVersion");
        keys.add("generatorVersion");
        keys.add("ForgeDataVersion");
        assertEquals(keys, new HashSet<>(out.getKeySet()));
        assertEquals("1.12.2", out.getCompoundTag("Version").getString("Name"), "the writer's own, not the one read");
        assertEquals(1343, out.getCompoundTag("Version").getInteger("Id"));
        assertFalse(out.getCompoundTag("Version").getBoolean("Snapshot"));
        assertEquals(1343, out.getInteger("DataVersion"));
        assertEquals(0, out.getInteger("generatorVersion"));
        assertTrue(out.getLong("LastPlayed") >= before);
        for (String key : List.of("RandomSeed", "Time", "DayTime", "SizeOnDisk", "BorderSizeLerpTime")) assertEquals(data.getLong(key), out.getLong(key), key);
        for (String key : List.of("GameType", "SpawnX", "SpawnY", "SpawnZ", "version", "clearWeatherTime", "rainTime", "thunderTime", "Difficulty")) {
            assertEquals(data.getInteger(key), out.getInteger(key), key);
        }
        for (String key : List.of("MapFeatures", "raining", "thundering", "hardcore", "allowCommands", "initialized", "DifficultyLocked")) {
            assertEquals(data.getBoolean(key), out.getBoolean(key), key);
        }
        for (String key : List.of("BorderCenterX", "BorderCenterZ", "BorderSize", "BorderSizeLerpTarget", "BorderSafeZone", "BorderDamagePerBlock",
                "BorderWarningBlocks", "BorderWarningTime")) {
            assertEquals(data.getDouble(key), out.getDouble(key), key);
            assertTrue(out.hasKey(key, 6), key + " is written as a double");
        }
        for (String key : List.of("generatorName", "generatorOptions", "LevelName")) assertEquals(data.getString(key), out.getString(key), key);
        assertEquals("5", out.getCompoundTag("GameRules").getString("ownRule"));
        assertEquals("true", out.getCompoundTag("GameRules").getString("keepInventory"));
        assertEquals(Set.of("7"), out.getCompoundTag("DimensionData").getKeySet(), "empty ones are left out");
        assertEquals(3, out.getCompoundTag("DimensionData").getCompoundTag("7").getInteger("boss"));
        assertEquals(-1, out.getCompoundTag("Player").getInteger("Dimension"));
    }

    @Test
    void aCopyTakesWhat1122Copied() {
        WorldInfo info = new WorldInfo(saved());
        WorldInfo copy = new WorldInfo(info);
        holdsWhatACopyTakes(copy);
        assertSame(info.getGameRulesInstance(), copy.getGameRulesInstance());
        assertEquals(0, copy.getCleanWeatherTime());
        assertEquals(0, copy.getVersionId());
        assertNull(copy.getVersionName());
        assertFalse(copy.getDimensionData(7).hasKey("boss"));
        copy.setRainTime(1);
        assertEquals(41, info.getRainTime());
    }

    @Test
    void anEmptyTagAndNewSettings() {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("generatorOptions", "lost");
        WorldInfo empty = new WorldInfo(data);
        assertEquals("", empty.getGeneratorOptions(), "read only beside a generator's name");
        assertNull(empty.getDifficulty());
        assertEquals(0, empty.getSaveVersion());
        assertFalse(empty.cloneNBTCompound(null).hasKey("Difficulty"));

        data.setString("generatorName", "default");
        assertSame(WorldType.DEFAULT_1_1, new WorldInfo(data).getTerrainType(), "version 0 of the default type is 1.1's");

        WorldInfo made = new WorldInfo(new WorldSettings(5L, GameType.CREATIVE, true, false, WorldType.DEFAULT), "new");
        assertSame(WorldType.DEFAULT, made.getTerrainType());
        assertEquals(0, made.getSpawnY());
        assertEquals(0, made.getSaveVersion());
        assertEquals(0, made.getVersionId());
        assertEquals(EnumDifficulty.NORMAL, made.getDifficulty());
        assertFalse(made.isInitialized());
        assertEquals(1, made.cloneNBTCompound(null).getInteger("generatorVersion"));
    }

    @Test
    void theGamesOwnSaveIsA1122World() {
        NBTTagCompound version = new NBTTagCompound();
        version.setString("Name", "1.21.1");
        version.setInteger("Id", 3955);
        NBTTagCompound data = new NBTTagCompound();
        data.setTag("Version", version);
        WorldInfo info = WorldInfo.mcc$ofHostSave(data);
        assertEquals(1343, info.getVersionId());
        assertEquals("1.12.2", info.getVersionName());
        assertEquals(3955, data.getCompoundTag("Version").getInteger("Id"), "the file's tag is not touched");
    }

    @Test
    void aDerivedInfoHasItsOwnOfWhat1122DidNotPassOn() {
        WorldInfo behind = new WorldInfo(saved());
        WorldInfo derived = new DerivedWorldInfo(behind);
        assertEquals(6.0E7D, derived.getBorderSize());
        assertEquals("", derived.getGeneratorOptions());
        assertEquals(0, derived.getCleanWeatherTime());
        derived.setCleanWeatherTime(5);
        assertEquals(5, derived.getCleanWeatherTime());
        assertEquals(40, behind.getCleanWeatherTime());
        assertEquals("3;7;1", derived.cloneNBTCompound(null).getString("generatorOptions"), "the tag is the overworld's");
    }

    @Test
    void theRunningWorldsInfoStaysLiveAndItsCopyDoesNotReachIt() throws ReflectiveOperationException {
        var data = new ClientLevel.ClientLevelData(Difficulty.HARD, true, false);
        data.setSpawn(new net.minecraft.core.BlockPos(1, 70, 2), 0.0F);
        data.setGameTime(100L);
        data.setDayTime(200L);
        var level = Allocated.of(ClientLevel.class);
        var border = new WorldBorder();
        Allocated.set(level, Level.class, "levelData", data);
        Allocated.set(level, ClientLevel.class, "clientLevelData", data);
        Allocated.set(level, Level.class, "worldBorder", border);

        WorldInfo view = WorldInfo.mcc$of(level);
        WorldInfo copy = new WorldInfo(view);
        assertNotSame(view, copy);
        assertEquals(70, copy.getSpawnY());
        assertEquals(200L, copy.getWorldTime());
        assertEquals(EnumDifficulty.HARD, copy.getDifficulty());
        assertTrue(copy.isHardcoreModeEnabled());
        double size = border.getSize();
        assertEquals(size, copy.getBorderSize());

        copy.setSpawn(new BlockPos(9, 9, 9));
        copy.setRaining(true);
        copy.setWorldTime(5L);
        copy.setBorderSize(10.0D);
        assertEquals(new net.minecraft.core.BlockPos(1, 70, 2), data.getSpawnPos());
        assertFalse(data.isRaining());
        assertEquals(200L, data.getDayTime());
        assertEquals(size, border.getSize());

        data.setGameTime(300L);
        assertEquals(300L, view.getWorldTotalTime());
        assertEquals(100L, copy.getWorldTotalTime());

        NBTTagCompound out = view.cloneNBTCompound(null);
        assertEquals(70, out.getInteger("SpawnY"));
        assertEquals(300L, out.getLong("Time"));
        assertEquals(3, out.getByte("Difficulty"));
        assertSame(view, WorldInfo.mcc$of(level));
        assertEquals(1343, view.getVersionId());
    }

    /** 1.12.2 gave every other dimension a DerivedWorldInfo, whose setDifficulty is empty. */
    @Test
    void anotherDimensionsInfoDoesNotSetTheServersDifficulty() throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of());
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        WorldInfo info = WorldInfo.mcc$of(level);
        // the level has no server: a setter that asked for it would throw
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> info.setDifficulty(EnumDifficulty.PEACEFUL));
    }

    /** World.setSpawnPoint wrote into the world's info too: the overworld's keeps it, another dimension's does not. */
    @Test
    void theWorldItselfSetsItsSpawnInTheOverworldOnly() throws ReflectiveOperationException {
        for (var dimension : List.of(Level.OVERWORLD, Level.NETHER)) {
            var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of());
            Allocated.set(level, Level.class, "dimension", dimension);
            var world = Allocated.of(legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class);
            Allocated.set(world, legacyconnector.v1_12_2.net.minecraft.world.World.class, "level", level);
            var field = legacyconnector.v1_12_2.net.minecraft.world.World.class.getDeclaredField("ASKING_SPAWN");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var asking = (ThreadLocal<legacyconnector.v1_12_2.net.minecraft.world.World>) field.get(null);
            asking.set(world); // as a provider without a spawn of its own calls it
            try {
                world.setSpawnPoint(new BlockPos(1, 2, 3));
            } finally {
                asking.remove();
            }
            assertEquals(dimension == Level.OVERWORLD ? new net.minecraft.core.BlockPos(1, 2, 3) : null, level.spawn, dimension.toString());
        }
    }
}
