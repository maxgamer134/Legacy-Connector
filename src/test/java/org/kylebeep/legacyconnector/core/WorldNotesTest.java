package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What old mods keep in level.dat: written with the world, and there again when it is opened. */
class WorldNotesTest {
    private static final Path WORLD = Path.of("saves", "one"), OTHER = Path.of("saves", "two");
    private Predicate<String> installed;
    private final Predicate<Path> there = WorldNotes.there;

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
    }

    @BeforeEach
    void start() {
        installed = WorldNotes.installed;
        WorldNotes.installed = version -> true;
        WorldNotes.there = world -> true;
        WorldNotes.clear();
    }

    @AfterEach
    void end() {
        WorldNotes.clear();
        WorldNotes.installed = installed;
        WorldNotes.there = there;
        WorldNotes.lane("test", new WorldNotes.Lane() {});
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$used(null);
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$used(null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
    }

    private static ServerLevel level() throws Exception {
        ServerLevel level = bare(ServerLevel.class);
        Field server = ServerLevel.class.getDeclaredField("server");
        server.setAccessible(true);
        server.set(level, bare(DedicatedServer.class));
        return level;
    }

    /** Saves the world, closes it and opens it again. */
    private static CompoundTag reopen() {
        CompoundTag file = new CompoundTag();
        file.put("Data", new CompoundTag());
        WorldNotes.onLevelWrite(file, WORLD, true);
        WorldNotes.clear();
        WorldNotes.onLevelRead(file.copy(), WORLD);
        WorldNotes.onServerStarting();
        return file;
    }

    @Test
    void aRuleOfA1122ModIsSavedWithTheWorld() throws Exception {
        var type = legacyconnector.v1_12_2.net.minecraft.world.GameRules.ValueType.NUMERICAL_VALUE;
        var server = bare(DedicatedServer.class);
        var rules = legacyconnector.v1_12_2.net.minecraft.world.GameRules.mcc$of(new net.minecraft.world.level.gamerules.GameRules(), server);
        rules.addGameRule("wnSpeed", "3", type);
        rules.setOrCreateGameRule("wnSpeed", "8");
        reopen();
        var again = legacyconnector.v1_12_2.net.minecraft.world.GameRules.mcc$of(new net.minecraft.world.level.gamerules.GameRules(), server);
        assertTrue(again.hasRule("wnSpeed"));
        assertEquals(8, again.getInt("wnSpeed"));
    }

    @Test
    void aRuleOfA1710ModIsSavedWithTheWorld() throws Exception {
        legacyconnector.v1_7_10.net.minecraft.world.GameRules.mcc$of(level()).setOrCreateGameRule("wnFire", "true");
        reopen();
        var again = legacyconnector.v1_7_10.net.minecraft.world.GameRules.mcc$of(level());
        assertTrue(again.hasRule("wnFire"));
        assertEquals("true", again.getGameRuleStringValue("wnFire"));
    }

    @Test
    void theTagOfADimensionIsTheOneThatIsSaved() throws Exception {
        ServerLevel overworld = level();
        WorldInfo info = WorldInfo.mcc$of(overworld);
        NBTTagCompound tag = new NBTTagCompound();
        info.setDimensionData(7, tag);
        tag.setInteger("boss", 3); // after it was handed over
        info.setDimensionData(8, new NBTTagCompound());
        CompoundTag file = reopen();
        assertFalse(file.getCompoundOrEmpty(WorldNotes.KEY).getCompoundOrEmpty("DimensionData").contains("8"), "1.12.2 left empty ones out");
        assertEquals(3, WorldInfo.mcc$of(level()).getDimensionData(7).getInteger("boss"));
        assertEquals(3, WorldInfo.mcc$of(overworld).getDimensionData(7).getInteger("boss"), "all worlds share it");
        assertFalse(WorldInfo.mcc$of(level()).getDimensionData(9).hasKey("boss"));
    }

    @Test
    void aNumberOfADimensionThatIsGoneIsNotGivenAgain() {
        for (String version : new String[] {"1.7.10", "1.12.2"}) {
            WorldNotes.lane(version, version.equals("1.7.10") ? new org.kylebeep.legacyconnector.v1_7_10.bridge.WorldNotes1710()
                    : new org.kylebeep.legacyconnector.v1_12_2.bridge.WorldNotes1122());
        }
        int old = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.getNextFreeDimId();
        int newer = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getNextFreeDimId();
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$used(new int[] {old});
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$used(new int[] {newer});
        reopen();
        assertTrue(legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.getNextFreeDimId() > old);
        assertTrue(legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getNextFreeDimId() > newer);
        WorldNotes.clear();
        WorldNotes.onServerStarting(); // a new world
        assertEquals(old, legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.getNextFreeDimId());
        assertEquals(newer, legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getNextFreeDimId());
    }

    @Test
    void aWorldOfTheOldVersionIsReadFromForgesPlaces() {
        CompoundTag rules = new CompoundTag(), dimensions = new CompoundTag(), seven = new CompoundTag(), data = new CompoundTag(), root = new CompoundTag();
        rules.putString("keepInventory", "true");
        rules.putString("wnFire", "true");
        seven.putInt("boss", 3);
        dimensions.put("7", seven);
        data.put("GameRules", rules);
        data.put("DimensionData", dimensions);
        root.put("Data", data);
        WorldNotes.onLevelRead(root, WORLD);
        assertEquals(Map.of("wnFire", "true"), WorldNotes.rules());
        assertEquals(3, WorldNotes.dimension(7).getIntOr("boss", 0));

        CompoundTag bits = new CompoundTag(), list = new CompoundTag();
        bits.putIntArray("DimensionArray", new int[] {1 | 1 << 31, 1 << 2});
        assertArrayEquals(new int[] {0, 31, 34}, WorldNotes.forgeDimensions(bits));
        list.putIntArray("UsedIDs", new int[] {100, 2});
        assertArrayEquals(new int[] {2, 100}, WorldNotes.forgeDimensions(list));
        assertNull(WorldNotes.forgeDimensions(new CompoundTag()));
    }

    /** Forge's compound has its mod id for a name: {@code Forge} in 1.7.10, {@code forge} in 1.12.2. */
    @Test
    void theNumbersOfBothForgesAreRead() {
        for (String forge : new String[] {"Forge", "forge"}) {
            int[][] given = {null};
            WorldNotes.lane("test", new WorldNotes.Lane() {
                @Override
                public void usedDimensions(int[] ids) {
                    given[0] = ids;
                }
            });
            CompoundTag ids = new CompoundTag(), own = new CompoundTag(), root = new CompoundTag(), out = new CompoundTag();
            if (forge.equals("Forge")) ids.putIntArray("DimensionArray", new int[] {1 | 1 << 7});
            else ids.putIntArray("UsedIDs", new int[] {0, 7});
            own.put("DimensionData", ids);
            root.put(forge, own);
            WorldNotes.onLevelRead(root, WORLD);
            WorldNotes.onLevelWrite(out, WORLD, false);
            assertFalse(out.contains(forge), "Forge's own is no coremod's");
            WorldNotes.onServerStarting();
            assertArrayEquals(new int[] {0, 7}, given[0], forge);
        }
    }

    @Test
    void aNewWorldInTheFolderOfADeletedOneStartsEmpty(@org.junit.jupiter.api.io.TempDir Path saves) throws Exception {
        WorldNotes.there = there;
        Path folder = java.nio.file.Files.createDirectory(saves.resolve("one"));
        CompoundTag file = new CompoundTag(), notes = new CompoundTag(), rules = new CompoundTag();
        rules.putString("wnFire", "true");
        notes.put("GameRules", rules);
        file.put(WorldNotes.KEY, notes);
        for (String left : new String[] {"level.dat", "level.dat_old", null}) {
            WorldNotes.onLevelRead(file, folder);
            if (left != null) java.nio.file.Files.createFile(folder.resolve(left));
            CompoundTag out = new CompoundTag();
            WorldNotes.onLevelWrite(out, folder, false);
            assertEquals(left != null, out.contains(WorldNotes.KEY), String.valueOf(left));
            if (left != null) java.nio.file.Files.delete(folder.resolve(left));
        }
    }

    @Test
    void aTagThatCannotBeCopiedDoesNotStopTheFile() {
        CompoundTag good = new CompoundTag(), first = new CompoundTag(), second = new CompoundTag();
        good.putInt("boss", 3);
        WorldNotes.dimension(7, good);
        WorldNotes.onLevelWrite(first, WORLD, true);
        WorldNotes.dimension(7, new CompoundTag() {
            @Override
            public CompoundTag copy() {
                throw new java.util.ConcurrentModificationException("test");
            }
        });
        WorldNotes.onLevelWrite(second, WORLD, true);
        assertEquals(first, second, "what was saved last stays");
        assertEquals(3, second.getCompoundOrEmpty(WorldNotes.KEY).getCompoundOrEmpty("DimensionData").getCompoundOrEmpty("7").getIntOr("boss", 0));
    }

    @Test
    void aWorldThatWasReadAndNotStartedLosesNothingAndGivesNothingAway() {
        CompoundTag file = new CompoundTag(), notes = new CompoundTag(), rules = new CompoundTag(), mod = new CompoundTag();
        file.put("Data", new CompoundTag());
        rules.putString("wnFire", "true");
        notes.put("GameRules", rules);
        file.put(WorldNotes.KEY, notes);
        mod.putInt("n", 5);
        file.put("wncoremod", mod);
        WorldNotes.onLevelRead(file, WORLD);
        CompoundTag same = new CompoundTag(), other = new CompoundTag();
        WorldNotes.onLevelWrite(same, WORLD, false);
        assertEquals(notes, same.getCompoundOrEmpty(WorldNotes.KEY));
        assertEquals(mod, same.getCompoundOrEmpty("wncoremod"));
        WorldNotes.onLevelWrite(other, OTHER, false); // a new world is made instead
        assertTrue(other.isEmpty(), other.toString());
        assertTrue(WorldNotes.rules().isEmpty());
    }

    @Test
    void theDataOfALaneIsNotWrittenOverSomethingElse() {
        CompoundTag tag = new CompoundTag(), taken = new CompoundTag(), root = new CompoundTag();
        tag.putInt("n", 5);
        WorldNotes.lane("test", new WorldNotes.Lane() {
            @Override
            public Map<String, CompoundTag> write() {
                return Map.of("wncoremod", tag, "Data", tag);
            }
        });
        root.put("Data", taken);
        WorldNotes.onLevelWrite(root, WORLD, true);
        assertSame(taken, root.get("Data"));
        assertEquals(List.of(5), List.of(root.getCompoundOrEmpty("wncoremod").getIntOr("n", 0)));
    }

    /** Mods write files of their own there: in one folder for all, the dimensions overwrote each other's. */
    @Test
    void eachDimensionHasAFolderOfItsOwn(@org.junit.jupiter.api.io.TempDir Path saves) throws Exception {
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("one")) {
            java.io.File[] folders = new java.io.File[2];
            for (int i = 0; i < 2; i++) {
                ServerLevel level = level();
                set(net.minecraft.world.level.Level.class, level, "dimension", i == 0 ? net.minecraft.world.level.Level.OVERWORLD : net.minecraft.world.level.Level.NETHER);
                set(net.minecraft.server.MinecraftServer.class, level.getServer(), "storageSource", access);
                var world = bare(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
                set(legacyconnector.v1_7_10.net.minecraft.world.World.class, world, "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));
                folders[i] = world.getChunkSaveLocation().toPath().normalize().toFile();
            }
            assertEquals(saves.resolve("one").toFile(), folders[0]);
            assertEquals(saves.resolve("one").resolve("DIM-1").toFile(), folders[1]);
        }
    }

    private static void set(Class<?> type, Object object, String field, Object value) throws Exception {
        Field f = type.getDeclaredField(field);
        f.setAccessible(true);
        f.set(object, value);
    }
}
