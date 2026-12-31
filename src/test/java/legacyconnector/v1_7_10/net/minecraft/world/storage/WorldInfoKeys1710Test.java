package legacyconnector.v1_7_10.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Every key of a 1.7.10 level.dat through a world info: read, copied, written; and a running level's info beside its copy. */
class WorldInfoKeys1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NBTTagCompound saved() {
        NBTTagCompound player = new NBTTagCompound();
        player.setInteger("Score", 7);
        player.setInteger("Dimension", -1);
        NBTTagCompound rules = new NBTTagCompound();
        rules.setString("ownRule", "5");
        NBTTagCompound data = new NBTTagCompound();
        data.setLong("RandomSeed", 987654321L);
        data.setString("generatorName", "flat");
        data.setInteger("generatorVersion", 0);
        data.setString("generatorOptions", "2;7;1");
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
        data.setInteger("rainTime", 41);
        data.setBoolean("raining", true);
        data.setInteger("thunderTime", 42);
        data.setBoolean("thundering", true);
        data.setBoolean("hardcore", true);
        data.setBoolean("allowCommands", true);
        data.setBoolean("initialized", false);
        data.setTag("GameRules", rules);
        data.setTag("Player", player);
        return data;
    }

    @Test
    void aTagGoesThroughAndComesOutWhole() {
        NBTTagCompound data = saved();
        WorldInfo info = new WorldInfo(data);
        long before = System.currentTimeMillis();
        NBTTagCompound out = info.getNBTTagCompound();
        assertEquals(new HashSet<>(data.getKeySet()), new HashSet<>(out.getKeySet()));
        assertTrue(out.getLong("LastPlayed") >= before);
        for (String key : List.of("RandomSeed", "Time", "DayTime", "SizeOnDisk")) assertEquals(data.getLong(key), out.getLong(key), key);
        for (String key : List.of("generatorVersion", "GameType", "SpawnX", "SpawnY", "SpawnZ", "version", "rainTime", "thunderTime")) {
            assertEquals(data.getInteger(key), out.getInteger(key), key);
        }
        for (String key : List.of("MapFeatures", "raining", "thundering", "hardcore", "allowCommands", "initialized")) {
            assertEquals(data.getBoolean(key), out.getBoolean(key), key);
        }
        for (String key : List.of("generatorName", "generatorOptions", "LevelName")) assertEquals(data.getString(key), out.getString(key), key);
        assertEquals("5", out.getCompoundTag("GameRules").getString("ownRule"));
        assertEquals(7, out.getCompoundTag("Player").getInteger("Score"));
        assertEquals(-1, info.getVanillaDimension());
        assertFalse(info.cloneNBTCompound(null).hasKey("Player"));
    }

    @Test
    void aCopyKeepsTheLastPlayTheRulesAndTheDimension() {
        WorldInfo info = new WorldInfo(saved());
        WorldInfo copy = new WorldInfo(info);
        assertEquals(1234L, copy.getLastTimePlayed());
        assertSame(info.getGameRulesInstance(), copy.getGameRulesInstance());
        assertEquals(-1, copy.getVanillaDimension());
        assertEquals(19132, copy.getSaveVersion());
        assertSame(WorldType.FLAT, copy.getTerrainType());
        assertFalse(copy.isMapFeaturesEnabled());
        assertFalse(copy.isInitialized());
    }

    @Test
    void newSettingsAndAnEmptyTag() {
        WorldInfo made = new WorldInfo(new WorldSettings(5L, WorldSettings.GameType.CREATIVE, true, false, WorldType.DEFAULT), "new");
        assertSame(WorldType.DEFAULT, made.getTerrainType(), "not 1.1's default");
        assertEquals(0, made.getSpawnY());
        assertEquals(0, made.getSaveVersion());
        assertSame(WorldType.DEFAULT, new WorldInfo(made).getTerrainType());

        NBTTagCompound data = new NBTTagCompound();
        data.setString("generatorOptions", "lost");
        WorldInfo empty = new WorldInfo(data);
        assertEquals("", empty.getGeneratorOptions(), "read only beside a generator's name");
        assertEquals("", empty.getWorldName());
        assertEquals(0, empty.getSpawnY());
        assertEquals(0, empty.getSaveVersion());
    }

    @Test
    void aModsEmptyInfoKeepsWhatItIsTold() {
        WorldInfo own = new WorldInfo() {};
        assertFalse(own.isMapFeaturesEnabled());
        assertFalse(own.isInitialized());
        assertEquals(0, own.getSpawnY());
        own.setRainTime(5);
        own.setSpawnPosition(1, 2, 3);
        own.setTerrainType(WorldType.FLAT);
        assertEquals(5, own.getRainTime());
        assertEquals(2, own.getSpawnY());
        assertSame(WorldType.FLAT, own.getTerrainType());
    }

    @Test
    void aDerivedInfoDoesNotPassOnOptionsAndProperties() {
        WorldInfo behind = new WorldInfo(saved());
        behind.setAdditionalProperties(Map.of("key", new NBTTagCompound()));
        WorldInfo derived = new DerivedWorldInfo(behind);
        assertEquals("", derived.getGeneratorOptions());
        assertNull(derived.getAdditionalProperty("key"));
        derived.setGameType(WorldSettings.GameType.CREATIVE);
        assertSame(WorldSettings.GameType.ADVENTURE, derived.getGameType());
        assertSame(WorldSettings.GameType.ADVENTURE, behind.getGameType());
    }

    @Test
    void theRunningWorldsInfoStaysLiveAndItsCopyDoesNotReachIt() throws ReflectiveOperationException {
        var data = new ClientLevel.ClientLevelData(Difficulty.NORMAL, false, false);
        data.setSpawn(new net.minecraft.core.BlockPos(1, 70, 2), 0.0F);
        data.setDayTime(200L);
        var level = Allocated.of(ClientLevel.class);
        Allocated.set(level, Level.class, "levelData", data);
        Allocated.set(level, ClientLevel.class, "clientLevelData", data);
        Allocated.set(level, Level.class, "worldBorder", new WorldBorder());
        Allocated.set(level, Level.class, "dimensionTypeRegistration", net.minecraft.core.Holder.direct(
                new net.minecraft.world.level.dimension.DimensionType(java.util.OptionalLong.empty(), true, false, false, true, 1.0, true, false, -64, 384, 384,
                        net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD, net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0.0F,
                        new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, true, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        var world = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
        Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));

        WorldInfo view = new WorldInfo(world);
        WorldInfo copy = new WorldInfo(view);
        assertEquals(70, copy.getSpawnY());
        assertEquals(200L, copy.getWorldTime());
        copy.setSpawnPosition(9, 9, 9);
        copy.setWorldTime(5L);
        assertEquals(new net.minecraft.core.BlockPos(1, 70, 2), data.getSpawnPos());
        assertEquals(200L, data.getDayTime());
        data.setDayTime(500L);
        assertEquals(500L, view.getWorldTime());
        assertEquals(5L, copy.getWorldTime());
        assertEquals(70, view.getSpawnY());
    }

    /** 1.7.10 gave every other dimension a DerivedWorldInfo, whose setters are empty. */
    @Test
    void anotherDimensionsInfoSetsNothing() throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of());
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        var world = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
        Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));
        WorldInfo info = new WorldInfo(world);
        WorldType before = WorldInfo.mcc$overworldType;
        WorldType other = before == WorldType.FLAT ? WorldType.DEFAULT : WorldType.FLAT;
        try {
            info.setTerrainType(other);
            assertSame(before, WorldInfo.mcc$overworldType);
        } finally {
            WorldInfo.mcc$overworldType = before;
        }
        info.setSpawnPosition(1, 2, 3);
        assertNull(level.spawn);
    }

    /** World.setSpawnLocation wrote into the world's info too: the overworld's keeps it, another dimension's does not. */
    @Test
    void theWorldItselfSetsItsSpawnInTheOverworldOnly() throws ReflectiveOperationException {
        for (var dimension : List.of(Level.OVERWORLD, Level.NETHER)) {
            var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of());
            Allocated.set(level, Level.class, "dimension", dimension);
            var world = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
            Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));
            Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$askingSpawn", true); // as a provider without a spawn of its own calls it
            world.setSpawnLocation(1, 2, 3);
            assertEquals(dimension == Level.OVERWORLD ? new net.minecraft.core.BlockPos(1, 2, 3) : null, level.spawn, dimension.toString());
        }
    }
}
