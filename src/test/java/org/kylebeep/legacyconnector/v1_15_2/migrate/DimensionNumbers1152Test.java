package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldNotes;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.core.original.OriginalDimensions;
import org.kylebeep.legacyconnector.core.original.OriginalPlayers;

/** {@code DimensionType.getId()} of a 1.13 to 1.15 mod's dimension is the world's: mods write it into their own data. */
class DimensionNumbers1152Test {
    private static final Path WORLD = Path.of("saves", "numbers1152");
    private final Supplier<Set<ResourceLocation>> levels = DimensionNumbers1152.levels;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() {
        WorldNotes.lane(WorldNotes.NUMBERED, new DimensionNumbers1152(() -> true));
        DimensionNumbers1152.levels = () -> null;
        WorldStateReset.serverStopped();
        WorldNotes.clear();
    }

    @AfterEach
    void end() {
        DimensionNumbers1152.levels = levels;
        WorldStateReset.serverStopped();
        WorldNotes.clear();
        WorldNotes.lane(WorldNotes.NUMBERED, new DimensionNumbers1152(() -> false));
    }

    private static LegacyDimensionType1152 type(String name) {
        return LegacyDimensionType1152.of(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(name)));
    }

    private static int number(String name) {
        return type(name).getId();
    }

    private static void open(CompoundTag file, String... dimensions) {
        WorldNotes.onLevelRead(file.copy(), WORLD);
        start(dimensions);
    }

    private static void start(String... dimensions) {
        Set<ResourceLocation> there = Stream.of(dimensions).map(ResourceLocation::parse).collect(Collectors.toSet());
        DimensionNumbers1152.levels = () -> there;
        DimensionNumbers1152.onServerStarting();
        WorldNotes.onServerStarting();
    }

    /** The player quits, the server saves and stops. */
    private static CompoundTag close() {
        CompoundTag file = new CompoundTag();
        file.put("Data", new CompoundTag());
        WorldStateReset.clientLoggedOut();
        WorldNotes.onLevelWrite(file, WORLD, true);
        WorldStateReset.serverStopped();
        WorldNotes.clear();
        DimensionNumbers1152.levels = () -> null;
        return file;
    }

    /** {@code level.dat} as Forge 31's {@code DimensionManager.writeRegistry} leaves it. */
    private static CompoundTag original(Object... idsAndNames) {
        ListTag entries = new ListTag();
        for (int i = 0; i < idsAndNames.length; i += 2) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("id", (Integer) idsAndNames[i]);
            entry.putString("name", (String) idsAndNames[i + 1]);
            if ((Integer) idsAndNames[i] > 2) {
                entry.putString("type", (String) idsAndNames[i + 1]);
                entry.putByteArray("data", new byte[0]);
                entry.putBoolean("sky_light", true);
            }
            entries.add(entry);
        }
        CompoundTag dims = new CompoundTag(), forge = new CompoundTag(), root = new CompoundTag(), data = new CompoundTag();
        dims.putInt("version", 1);
        dims.put("entries", entries);
        forge.put("dims", dims);
        root.put("forge", forge);
        data.putInt("DataVersion", 2230);
        root.put("Data", data);
        return root;
    }

    @Test
    void aWorldOfTheOriginalGameKeepsItsNumbers() {
        open(original(0, "minecraft:the_nether", 1, "minecraft:overworld", 2, "minecraft:the_end", 7, "lcnum:moon", 4, "lcnum:gone", 9, "lcnum:mars"),
                "lcnum:mars", "lcnum:moon", "aaa:first");
        assertEquals(6, number("lcnum:moon"));
        assertEquals(8, number("lcnum:mars"));
        assertSame(type("lcnum:moon"), LegacyDimensionType1152.getById(6));
        assertNull(LegacyDimensionType1152.getById(3), "its mod is missing");
        assertFalse(Set.of(3, 6, 8).contains(number("aaa:first")), "the missing mod's number is given to nobody else");
        assertEquals(-1, LegacyDimensionType1152.NETHER.getId());
        assertEquals(0, LegacyDimensionType1152.OVERWORLD.getId());
        assertEquals(1, LegacyDimensionType1152.THE_END.getId());
        int first = number("aaa:first");
        CompoundTag saved = close();
        assertFalse(saved.contains("forge"));
        open(saved, "aaa:first", "lcnum:gone");
        assertEquals(3, number("lcnum:gone"), "its mod is back");
        assertEquals(first, number("aaa:first"));
        CompoundTag again = close();
        open(again, "lcnum:mars");
        assertEquals(8, number("lcnum:mars"), "it was missing in between");
    }

    /** The world's list is kept while no mod of these versions is installed. */
    @Test
    void theListIsKeptWithoutTheMods() {
        WorldNotes.lane(WorldNotes.NUMBERED, new DimensionNumbers1152(() -> false));
        WorldNotes.onLevelRead(original(5, "lcnum:moon"), WORLD);
        WorldNotes.onServerStarting();
        CompoundTag saved = close();
        WorldNotes.lane(WorldNotes.NUMBERED, new DimensionNumbers1152(() -> true));
        open(saved, "lcnum:moon");
        assertEquals(4, number("lcnum:moon"));
    }

    /** The game writes the file of a world it has read before it starts it; a game that ends there must not have lost the list. */
    @Test
    void theListIsInAFileWrittenBeforeTheStart(@TempDir Path folder) throws java.io.IOException {
        Files.createFile(folder.resolve("level.dat"));
        for (boolean running : new boolean[] {true, false}) {
            Path world = running ? WORLD : folder;
            WorldNotes.onLevelRead(original(5, "lcnum:moon"), world);
            CompoundTag file = new CompoundTag();
            file.put("Data", new CompoundTag());
            WorldNotes.onLevelWrite(file, world, running);
            WorldNotes.clear();
            open(file, "lcnum:moon");
            assertEquals(4, number("lcnum:moon"));
            close();
        }
    }

    @Test
    void aNumberStaysWhenTheModsComeInAnotherOrder() {
        start("lcnum:b");
        int b = number("lcnum:b");
        CompoundTag saved = close();
        open(saved, "lcnum:a", "lcnum:b", "lcnum:c");
        assertEquals(b, number("lcnum:b"));
        Set<Integer> all = new HashSet<>(Set.of(number("lcnum:a"), b, number("lcnum:c")));
        assertEquals(3, all.size());
    }

    /** The objects mods hold live as long as the game, the numbers as long as the world. */
    @Test
    void twoWorldsOfOneSessionHaveTheirOwn() {
        LegacyDimensionType1152 held = type("lcnum:moon");
        open(original(5, "lcnum:moon"), "lcnum:moon");
        assertEquals(4, held.getId());
        close();
        open(original(12, "lcnum:moon", 5, "lcnum:mars"), "lcnum:moon", "lcnum:mars");
        assertEquals(11, held.getId());
        assertSame(held, LegacyDimensionType1152.getById(11));
        assertSame(type("lcnum:mars"), LegacyDimensionType1152.getById(4));
        CompoundTag second = close();
        assertEquals(Set.of(11, 4), Set.of(second.getCompound("legacyconnector_world").getCompound("ModernDimensions").getCompound(WorldNotes.NUMBERED).getInt("lcnum:moon"),
                second.getCompound("legacyconnector_world").getCompound("ModernDimensions").getCompound(WorldNotes.NUMBERED).getInt("lcnum:mars")));
    }

    /** The game reads the files of other worlds too; the running one keeps its numbers. */
    @Test
    void readingAnotherWorldLeavesTheRunningOneAlone() {
        open(original(5, "lcnum:moon"), "lcnum:moon");
        WorldNotes.clear();
        assertEquals(4, number("lcnum:moon"));
    }

    @Test
    void aClientUsesTheNumbersOfTheServerItJoins() {
        open(original(5, "lcnum:moon", 9, "lcnum:gone"), "lcnum:moon", "lcnum:mars");
        int mars = number("lcnum:mars");
        CompoundTag sent = WorldNotes.dimensionsToSend();
        assertEquals(Set.of("lcnum:moon", "lcnum:mars"), sent.getCompound(WorldNotes.NUMBERED).getAllKeys());
        close();
        number("lcnum:other"); // counted here before the server said anything
        WorldNotes.onServersDimensions(sent);
        assertEquals(4, number("lcnum:moon"));
        assertEquals(mars, number("lcnum:mars"));
        assertSame(type("lcnum:moon"), LegacyDimensionType1152.getById(4));
        assertFalse(Set.of(4, mars).contains(number("lcnum:other")));
        WorldStateReset.clientLoggedOut();
        assertNull(DimensionNumbers1152.name(4));
    }

    @Test
    void aDamagedListGivesNoNumberTwice() {
        open(original(5, "lcnum:moon", 5, "lcnum:mars", 6, "lcnum:moon", 0, "lcnum:low", 7, "Not A Name"), "lcnum:moon", "lcnum:mars", "lcnum:low");
        assertEquals(4, number("lcnum:moon"));
        assertNotEquals(4, number("lcnum:mars"));
        assertTrue(number("lcnum:low") >= 2);
        assertEquals(Map.of(), WorldNotes.originalDimensions(new CompoundTag()));
    }

    /** 1.14 and 1.15 kept a mod's dimension in {@code <namespace>/<path>} and its number with the player. */
    @Test
    void chunksAndPlayersOfTheOriginalWorldAreFound(@TempDir Path world) throws java.io.IOException {
        var key = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("lcnum:moon"));
        Path modern = world.resolve("dimensions/lcnum/moon"), old = world.resolve("lcnum/moon");
        assertEquals(modern, OriginalDimensions.folder(key, world, modern));
        Files.createDirectories(old.resolve("region"));
        assertEquals(old, OriginalDimensions.folder(key, world, modern));
        assertEquals(world, OriginalDimensions.folder(Level.OVERWORLD, world, world));
        Files.createDirectories(modern.resolve("region"));
        assertEquals(modern, OriginalDimensions.folder(key, world, modern), "chunks the game wrote itself are never left behind");

        CompoundTag file = original(5, "lcnum:moon");
        CompoundTag single = new CompoundTag();
        single.putInt("Dimension", 4);
        file.getCompound("Data").put("Player", single);
        OriginalPlayers.readLevel(file);
        assertEquals("lcnum:moon", OriginalDimensions.apply(file.getCompound("Data").getCompound("Player")).getString("Dimension"));

        WorldNotes.onLevelRead(original(5, "lcnum:moon"), WORLD);
        for (int number : new int[] {4, -1, 1, 6}) {
            CompoundTag player = new CompoundTag();
            player.putInt("Dimension", number);
            CompoundTag placed = OriginalDimensions.apply(OriginalPlayers.read(player));
            if (number == 4) assertEquals("lcnum:moon", placed.getString("Dimension"));
            else assertEquals(number, placed.getInt("Dimension"));
            assertEquals(1, placed.getAllKeys().size());
        }
    }
}
