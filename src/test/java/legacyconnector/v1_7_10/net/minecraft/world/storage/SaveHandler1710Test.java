package legacyconnector.v1_7_10.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The saved level data as 1.7.10's save handler reads it, and an info that belongs to no running world. */
class SaveHandler1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void save(Path file, String name) throws Exception {
        CompoundTag data = new CompoundTag(), generation = new CompoundTag(), rules = new CompoundTag(), root = new CompoundTag();
        data.putString("LevelName", name);
        data.putLong("Time", 700);
        data.putInt("SpawnX", 12);
        data.putInt("GameType", 1);
        generation.putLong("seed", 4711L);
        generation.putBoolean("generate_features", false);
        data.put("WorldGenSettings", generation);
        rules.putString("keepInventory", "true");
        data.put("GameRules", rules);
        root.put("Data", data);
        NbtIo.writeCompressed(root, file);
    }

    @Test
    void theFolderIsRead(@TempDir Path folder) throws Exception {
        var handler = new SaveHandler(folder.toFile(), "world");
        assertNull(handler.loadWorldInfo(), "never saved");
        save(folder.resolve("level.dat_old"), "Older");
        assertEquals("Older", handler.loadWorldInfo().getWorldName());
        Files.writeString(folder.resolve("level.dat"), "broken");
        assertEquals("Older", handler.loadWorldInfo().getWorldName(), "a broken file falls back to the older one");
        save(folder.resolve("level.dat"), "Newer");
        WorldInfo info = handler.loadWorldInfo();
        assertEquals("Newer", info.getWorldName());
        assertEquals(4711L, info.getSeed());
        assertFalse(info.isMapFeaturesEnabled());
        assertEquals(700, info.getWorldTotalTime());
        assertEquals(700, info.getWorldTime(), "the day's time is the total one when it was not saved");
        assertEquals(12, info.getSpawnX());
        assertTrue(info.areCommandsAllowed(), "not saved: allowed in creative");
        assertTrue(info.isInitialized());
        assertTrue(info.getGameRulesInstance().getGameRuleBooleanValue("keepInventory"));
        assertTrue(info.getGameRulesInstance().getGameRuleBooleanValue("mobGriefing"), "1.7.10's default");
        info.setWorldName("Mine");
        assertNotSame(info, handler.loadWorldInfo());
        assertEquals("Newer", handler.loadWorldInfo().getWorldName());
    }

    /** A mod's handler of another folder saves there; what only a modern world keeps in the file stays. */
    @Test
    void anotherFolderIsWritten(@TempDir Path folder) throws Exception {
        var handler = new SaveHandler(folder.toFile(), "world");
        NBTTagCompound given = new NBTTagCompound(), player = new NBTTagCompound();
        given.setString("LevelName", "copy");
        player.setString("who", "owner");
        handler.saveWorldInfoWithPlayer(new WorldInfo(given), player);
        assertEquals("copy", handler.loadWorldInfo().getWorldName());
        assertEquals("owner", handler.loadWorldInfo().getPlayerNBTTagCompound().getString("who"));
        CompoundTag data = new CompoundTag(), root = new CompoundTag();
        data.putInt("DataVersion", 3955);
        data.putString("Modern", "kept");
        root.put("Data", data);
        NbtIo.writeCompressed(root, folder.resolve("level.dat"));
        given.setString("LevelName", "again");
        handler.saveWorldInfo(new WorldInfo(given));
        CompoundTag saved = org.kylebeep.legacyconnector.core.LevelDataFiles.read(folder.toFile());
        assertEquals("again", saved.getString("LevelName"));
        assertEquals("kept", saved.getString("Modern"));
        assertEquals(3955, saved.getInt("DataVersion"));
        assertTrue(Files.exists(folder.resolve("level.dat_old")));
    }

    /** What a mod changes on its own info stays there and is saved with it. */
    @Test
    void anInfoOfItsOwnKeepsWhatItIsTold() {
        NBTTagCompound given = new NBTTagCompound();
        given.setString("LevelName", "given");
        WorldInfo info = new WorldInfo(given);
        info.setWorldName("changed");
        info.setWorldTime(6000);
        info.incrementTotalWorldTime(9000);
        info.setRaining(true);
        info.setRainTime(40);
        info.setThundering(true);
        info.setThunderTime(50);
        info.setSpawnPosition(1, 70, 3);
        info.setTerrainType(WorldType.FLAT);
        info.getGameRulesInstance().setOrCreateGameRule("doFireTick", "false");
        assertEquals("given", given.getString("LevelName"));
        WorldInfo again = new WorldInfo(info.getNBTTagCompound());
        assertEquals("changed", again.getWorldName());
        assertEquals(6000, again.getWorldTime());
        assertEquals(9000, again.getWorldTotalTime());
        assertTrue(again.isRaining() && again.isThundering());
        assertEquals(40, again.getRainTime());
        assertEquals(50, again.getThunderTime());
        assertEquals(70, again.getSpawnY());
        assertSame(WorldType.FLAT, again.getTerrainType());
        assertFalse(again.getGameRulesInstance().getGameRuleBooleanValue("doFireTick"));
        assertFalse(new WorldInfo(new WorldSettings(1L, WorldSettings.GameType.SURVIVAL, true, false, WorldType.DEFAULT), "new").isInitialized());
    }
}
