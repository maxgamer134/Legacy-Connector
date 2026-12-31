package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.numbers.SavedNumbers;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;

/** The game writes level.dat of a world nobody opened: what it does not know stays as it was. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class UnreadWorldTest {
    @TempDir
    Path saves;

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
    }

    @BeforeEach
    @AfterEach
    void clean() {
        UnreadWorld.optimizing();
        MissingContent.resetNames();
    }

    private static CompoundTag tag(String key, String value) {
        CompoundTag t = new CompoundTag();
        t.putString(key, value);
        return t;
    }

    private static CompoundTag in(String key, CompoundTag inner) {
        CompoundTag t = new CompoundTag();
        t.put(key, inner);
        return t;
    }

    private static ListTag list(CompoundTag... entries) {
        ListTag l = new ListTag();
        l.addAll(List.of(entries));
        return l;
    }

    private static CompoundTag pair(String k, String v) {
        CompoundTag t = tag("K", k);
        t.putString("V", v);
        return t;
    }

    /** A world with everything the layer, Forge and coremods keep there. */
    private static CompoundTag full() {
        CompoundTag root = new CompoundTag();
        CompoundTag data = tag("LevelName", "one");
        CompoundTag rules = tag("doFireTick", "true");
        rules.putString("modRule", "7");
        data.put("GameRules", rules);
        data.put("DimensionData", in("-1", tag("boss", "slain")));
        root.put("Data", data);
        CompoundTag snapshot = new CompoundTag();
        snapshot.put("ids", list(tag("K", "gonemod:ore")));
        snapshot.put("aliases", list(pair("gonemod:old", "gonemod:ore")));
        CompoundTag fml = in("Registries", in("minecraft:block", snapshot));
        fml.put("LoadingModList", list(tag("ModId", "gonemod")));
        root.put("fml", fml);
        CompoundTag names = in("names", in("1.7.10", new CompoundTag()));
        names.getCompound("names").getCompound("1.7.10").put("item", list(tag("K", "gonemod:tool")));
        CompoundTag aliases = new CompoundTag();
        aliases.put("item", list(pair("gonemod:former", "minecraft:stick")));
        names.put("aliases", aliases);
        root.put(MissingContent.KEY, names);
        CompoundTag notes = in("GameRules", tag("otherRule", "x"));
        notes.put("DimensionData", in("7", tag("a", "b")));
        root.put(WorldNotes.KEY, notes);
        root.put("legacyconnector_units", tag("World", "one"));
        root.put("legacyconnector_of_a_later_build", tag("c", "d"));
        root.put("Forge", in("DimensionData", new CompoundTag()));
        root.put("somecoremod", tag("e", "f"));
        return root;
    }

    private Path world(String name, CompoundTag file) throws IOException {
        Path world = Files.createDirectories(saves.resolve(name));
        NbtIo.writeCompressed(file, world.resolve("level.dat"));
        return world;
    }

    private static CompoundTag file(Path world) throws IOException {
        return NbtIo.readCompressed(world.resolve("level.dat"), NbtAccounter.unlimitedHeap());
    }

    /** What the game does in saveDataTag, with the layer's hooks in their order. */
    private static CompoundTag write(Path world) throws IOException {
        UnreadWorld.writing(world, null);
        CompoundTag root = new CompoundTag();
        CompoundTag data = tag("LevelName", "one");
        data.put("GameRules", tag("doFireTick", "false"));
        root.put("Data", data);
        CompoundTag fml = new CompoundTag();
        fml.put("LoadingModList", list(tag("ModId", "today")));
        root.put("fml", fml);
        if (!UnreadWorld.keep(root)) {
            MissingMappings1201.onLevelWrite(root);
            MissingContent.onLevelWrite(root);
            UnitWorlds.onLevelWrite(root);
        }
        Path levelDat = world.resolve("level.dat");
        SavedNumbers.onLevelWrite(root, levelDat);
        OriginalIds.onLevelWrite(root, levelDat);
        WorldNotes.onLevelWrite(root, world, false);
        NbtIo.writeCompressed(root, levelDat);
        return file(world);
    }

    private static void read(Path world) throws IOException {
        CompoundTag root = file(world);
        MissingContent.onLevelRead(root);
        WorldNotes.onLevelRead(root, world);
        UnreadWorld.onLevelRead(world);
    }

    @Test
    void anUnopenedWorldKeepsEveryPart() throws IOException {
        CompoundTag before = full();
        CompoundTag after = write(world("one", before));
        for (String key : before.getAllKeys()) if (!key.equals("Data")) assertEquals(before.get(key), after.get(key), key);
        assertEquals(before.getAllKeys(), after.getAllKeys());
        CompoundTag rules = after.getCompound("Data").getCompound("GameRules");
        assertEquals("false", rules.getString("doFireTick"), "the game's own part is the new one");
        assertEquals("7", rules.getString("modRule"));
        assertEquals("slain", after.getCompound("Data").getCompound("DimensionData").getCompound("-1").getString("boss"));
        assertEquals(after, write(saves.resolve("one")), "a second time too");
    }

    @Test
    void itsAliasesAndNotesAreThereWhenItIsOpened() throws IOException {
        Path world = world("one", full());
        write(world);
        read(world);
        assertSame(Items.STICK, BuiltInRegistries.ITEM.get(ResourceLocation.parse("gonemod:former")));
        assertEquals(Map.of("otherRule", "x"), WorldNotes.rules());
    }

    @Test
    void aWorldOfTheOldVersionKeepsItsRules() throws IOException {
        CompoundTag old = full();
        for (String key : List.copyOf(old.getAllKeys())) if (key.startsWith("legacyconnector") || key.equals("fml")) old.remove(key);
        Path world = world("old", old);
        CompoundTag after = write(world);
        assertFalse(after.contains("fml"), "the list of this start's mods would say that they have opened it");
        assertFalse(after.contains(MissingContent.KEY));
        read(world);
        assertEquals("7", WorldNotes.rules().get("modRule"));
        assertEquals("slain", WorldNotes.dimension(-1).getString("boss"));
    }

    @Test
    void readAndCancelledIsNotOpened() throws IOException {
        CompoundTag before = full();
        Path world = world("one", before);
        read(world);
        UnreadWorld.optimizing();
        assertNull(WorldNotes.dimension(7));
        assertEquals(before.get(MissingContent.KEY), write(world).get(MissingContent.KEY));
    }

    @Test
    void anOpenedWorldIsWrittenByTheLayer() throws IOException {
        Path world = world("one", full());
        read(world);
        UnreadWorld.writing(world, null);
        assertFalse(UnreadWorld.keep(new CompoundTag()));
        UnreadWorld.writing(saves.resolve("two"), saves.resolve("two").resolve("."));
        assertFalse(UnreadWorld.keep(new CompoundTag()), "the running server's own");
        UnreadWorld.writing(world, saves.resolve("two"));
        assertFalse(UnreadWorld.keep(new CompoundTag()));
        UnreadWorld.onLevelRead(saves.resolve("two"));
        UnreadWorld.writing(world, saves.resolve("two"));
        assertTrue(UnreadWorld.keep(new CompoundTag()), "a world beside the running one");
    }

    @Test
    void aNewWorldGetsNothingOfTheOneReadBefore() throws IOException {
        read(world("one", full()));
        assertSame(Items.STICK, BuiltInRegistries.ITEM.get(ResourceLocation.parse("gonemod:former")));
        Path fresh = Files.createDirectories(saves.resolve("fresh"));
        CompoundTag after = write(fresh);
        assertFalse(after.getCompound(MissingContent.KEY).contains("aliases"));
        assertFalse(after.contains(WorldNotes.KEY));
        assertFalse(BuiltInRegistries.ITEM.containsKey(BuiltInRegistries.ITEM.resolve(ResourceLocation.parse("gonemod:former"))));
        UnreadWorld.writing(fresh, null);
        assertFalse(UnreadWorld.keep(new CompoundTag()), "it is known from its first write on");
    }

    /** A level.dat of the original 1.7.10, with FML's table. */
    private static CompoundTag original() {
        CompoundTag entry = tag("K", "\u0001gonemod:machine");
        entry.putInt("V", 200);
        CompoundTag root = in("Data", tag("LevelName", "one"));
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", list(entry));
        root.put("FML", fml);
        return root;
    }

    @Test
    void aCancelledOriginalWorldLeavesNoNumbers() throws IOException {
        Path world = world("one", original());
        OriginalIds.onLevelRead(file(world), world.resolve("level.dat"));
        assertEquals("gonemod:machine", OriginalIds.current().blocks().get(200));
        WorldQuestion.closed();
        assertNull(OriginalIds.current());
    }

    /** Also where nothing said that the world stays closed: the opening failed after the answer. */
    @Test
    void aNewWorldInTheFolderOfAnOriginalOneHasNoNumbers() throws IOException {
        Path world = world("one", original());
        OriginalIds.onLevelRead(file(world), world.resolve("level.dat"));
        read(world);
        Files.delete(world.resolve("level.dat"));
        CompoundTag fresh = write(world);
        assertNull(OriginalIds.current());
        assertEquals(java.util.Set.of(), fresh.getAllKeys().stream().filter(k -> k.contains("original")).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void anOriginalWorldKeepsItsNumbersThroughItsFirstWrite() throws IOException {
        Path world = world("one", original());
        OriginalIds.onLevelRead(file(world), world.resolve("level.dat"));
        read(world);
        write(world);
        assertEquals("gonemod:machine", OriginalIds.current().blocks().get(200));
    }

    @Test
    void theOlderFileStandsInForADamagedOne() throws IOException {
        CompoundTag before = full();
        Path world = world("one", before);
        Files.move(world.resolve("level.dat"), world.resolve("level.dat_old"));
        Files.write(world.resolve("level.dat"), new byte[] {1, 2, 3});
        CompoundTag after = write(world);
        assertEquals(before.get(MissingContent.KEY), after.get(MissingContent.KEY));
        assertEquals(before.get("fml"), after.get("fml"));
    }
}
