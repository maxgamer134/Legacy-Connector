package org.kylebeep.legacyconnector.core.numbers;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** When the numbers are read, written, sent and given back. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class SavedNumbersTest {
    private static final class FakeLane implements SavedNumbers.Lane {
        List<WorldNumbers.Entry> entries = new ArrayList<>();
        Map<String, WorldNumbers> now;
        final List<String> told = new ArrayList<>();
        final List<Boolean> olders = new ArrayList<>();

        FakeLane with(String... names) {
            entries = new ArrayList<>();
            for (String n : names) entries.add(new WorldNumbers.Entry(n, false, 4096 + entries.size(), 4096 + entries.size(), WorldNumbers.Place.PLAIN));
            return this;
        }

        @Override
        public String version() {
            return "1.7.10";
        }

        @Override
        public Map<String, WorldNumbers> build(Map<String, WorldNumbers.Saved> saved, boolean older) {
            olders.add(older);
            var space = new WorldNumbers.Space(423, 4096, 32000, n -> false);
            return Map.of("item", WorldNumbers.build(space, entries, saved.getOrDefault("item", WorldNumbers.Saved.NONE), older, n -> false));
        }

        @Override
        public void use(Map<String, WorldNumbers> tables, boolean tell) {
            now = tables;
            if (tell) told.add(tables == null ? "start" : tables.get("item").moved().keySet().toString());
        }

        Map<String, Map<String, Integer>> growing = Map.of(), askedMeanwhile;

        @Override
        public Map<String, Map<String, Integer>> growing() {
            var now = growing;
            if (askedMeanwhile != null) {
                growing = askedMeanwhile;
                askedMeanwhile = null;
            }
            return now;
        }

        int number(int i) {
            return now == null ? 4096 + i : now.get("item").own(4096 + i);
        }
    }

    @TempDir
    Path dir;
    private final FakeLane lane = new FakeLane();

    @BeforeEach
    void start() {
        SavedNumbers.resetForTest();
        SavedNumbers.lanes = () -> List.of(lane);
    }

    @AfterEach
    void end() {
        SavedNumbers.resetForTest();
    }

    private Path file(String world) throws Exception {
        return java.nio.file.Files.createDirectories(dir.resolve(world)).resolve("level.dat");
    }

    private static CompoundTag written(boolean initialized) {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putBoolean("initialized", initialized);
        root.put("Data", data);
        return root;
    }

    private CompoundTag save(String world, boolean initialized) throws Exception {
        CompoundTag root = written(initialized);
        SavedNumbers.onLevelWrite(root, file(world));
        NbtIo.writeCompressed(root, file(world));
        return root;
    }

    private void open(String world) throws Exception {
        SavedNumbers.onLevelRead(NbtIo.readCompressed(file(world), net.minecraft.nbt.NbtAccounter.unlimitedHeap()), file(world));
        save(world, true); // the game does before it starts the server
    }

    @Test
    void aWorldKeepsItsNumbersAndTheStartsComeBack() throws Exception {
        lane.with("a:x", "b:y");
        CompoundTag first = save("one", false);
        assertTrue(first.contains(SavedNumbers.KEY), "in the file before the server starts");
        assertEquals(List.of("[]"), lane.told);
        SavedNumbers.onServerStopped();
        assertNull(lane.now);

        lane.with("new:n", "b:y", "a:x");
        open("one");
        assertEquals(4096, lane.number(2));
        assertEquals(4097, lane.number(1));
        assertEquals(4098, lane.number(0));
        SavedNumbers.onLeft(); // the game leaves its last world after it has read the next one
        assertNotNull(lane.now);
        SavedNumbers.onServerStopped();
        assertEquals(List.of("[]", "start", "[new:n, a:x]", "start"), lane.told);
        assertEquals(4096, lane.number(0));
    }

    /** A list that grows while the world is open is in the file as it is at that moment, and in what a client gets. */
    @Test
    void whatWasAskedForMeanwhileIsSaved() throws Exception {
        lane.with("a:x", "b:y");
        lane.growing = Map.of("shown", Map.of("a:x", 4096));
        CompoundTag first = save("one", false);
        assertEquals(java.util.Set.of("a:x"), shown(first.getCompound(SavedNumbers.KEY)));
        lane.growing = Map.of("shown", Map.of("a:x", 4096, "b:y", 4097));
        assertEquals(java.util.Set.of("a:x", "b:y"), shown(save("one", true).getCompound(SavedNumbers.KEY)));
        assertEquals(java.util.Set.of("a:x"), shown(first.getCompound(SavedNumbers.KEY)), "what another thread may still be writing stays as it was");
        assertEquals(java.util.Set.of("a:x", "b:y"), shown(SavedNumbers.toSend()));
        assertTrue(first.getCompound(SavedNumbers.KEY).getCompound("1.7.10").contains("item"));
    }

    private static java.util.Set<String> shown(CompoundTag tables) {
        return tables.getCompound("1.7.10").getCompound("shown").getCompound("numbers").getAllKeys();
    }

    @Test
    void aNewWorldAfterOneThatWasOnlyReadStartsAfresh() throws Exception {
        lane.with("a:x", "b:y");
        save("one", false);
        SavedNumbers.onServerStopped();
        lane.with("b:y", "a:x");
        open("one");
        save("two", false);
        assertEquals(4096, lane.number(0));
    }

    @Test
    void aWorldThatIsWrittenUnopenedKeepsItsList() throws Exception {
        lane.with("a:x", "b:y");
        CompoundTag one = save("one", false);
        SavedNumbers.onServerStopped();
        lane.with("b:y", "a:x");
        save("two", false);
        CompoundTag again = save("one", true);
        assertEquals(one.get(SavedNumbers.KEY), again.get(SavedNumbers.KEY));
        SavedNumbers.onServerStopped();
        assertEquals(one.get(SavedNumbers.KEY), save("one", true).get(SavedNumbers.KEY));
    }

    @Test
    void anUnreadableListIsKeptBesideTheNewOne() throws Exception {
        lane.with("a:x");
        CompoundTag root = written(true);
        root.put(SavedNumbers.KEY, StringTag.valueOf("broken"));
        NbtIo.writeCompressed(root, file("one"));
        open("one");
        CompoundTag after = save("one", true);
        assertEquals(StringTag.valueOf("broken"), after.get(SavedNumbers.UNREADABLE));
        assertTrue(after.get(SavedNumbers.KEY) instanceof CompoundTag);
        SavedNumbers.onServerStopped();
        open("one");
        assertEquals(StringTag.valueOf("broken"), save("one", true).get(SavedNumbers.UNREADABLE), "the next time as well");
        CompoundTag bad = NbtIo.readCompressed(file("one"), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        bad.getCompound(SavedNumbers.KEY).getCompound("1.7.10").getCompound("item").getCompound("numbers").putString("a:x", "?");
        SavedNumbers.onLevelRead(bad, file("one"));
        CompoundTag both = written(true);
        SavedNumbers.onLevelWrite(both, file("one"));
        assertTrue(both.contains(SavedNumbers.UNREADABLE) && both.contains(SavedNumbers.UNREADABLE + "2"));
    }

    @Test
    void theListOfAVersionWhoseModsAreGoneStays() throws Exception {
        lane.with("a:x", "b:y");
        CompoundTag one = save("one", false);
        SavedNumbers.onServerStopped();
        SavedNumbers.lanes = List::of;
        open("one");
        assertEquals(one.get(SavedNumbers.KEY), save("one", true).get(SavedNumbers.KEY));
    }

    @Test
    void aClientUsesTheServersNumbersUntilItLeaves() throws Exception {
        lane.with("a:x", "b:y");
        save("one", false);
        CompoundTag sent = SavedNumbers.toSend().copy();
        SavedNumbers.onServerStopped();
        lane.with("b:y", "a:x");
        SavedNumbers.onServersTable(sent);
        assertTrue(SavedNumbers.fromServer());
        SavedNumbers.onPlacesChanged();
        SavedNumbers.onJoined(false);
        assertEquals(4097, lane.number(0));
        assertTrue(SavedNumbers.toSend().isEmpty());
        SavedNumbers.onLeft(); // also when the join broke off
        assertEquals(4096, lane.number(0));
        assertFalse(SavedNumbers.fromServer());
    }

    @Test
    void onAServerWithoutAListTheNumbersOfTheStartCount() throws Exception {
        lane.with("a:x", "b:y");
        save("one", false);
        SavedNumbers.onServerStopped();
        lane.with("b:y", "a:x");
        open("one"); // read, but never entered
        SavedNumbers.onJoined(false);
        assertNull(lane.now);
        open("one");
        SavedNumbers.onJoined(true);
        assertNotNull(lane.now, "its own world");
    }

    @Test
    void sixtyThousandNamesArriveWhole() throws Exception {
        CompoundTag table = new CompoundTag(), version = new CompoundTag(), items = new CompoundTag(), numbers = new CompoundTag();
        var random = new java.util.Random(1);
        for (int i = 0; i < 60000; i++) numbers.putInt("some_mod_" + i % 300 + ":" + Long.toString(random.nextLong(), 36) + "_" + i, 4096 + i);
        items.put("numbers", numbers);
        version.put("item", items);
        table.put("1.7.10", version);
        var pieces = NumbersSync.pieces(table);
        assertTrue(pieces.size() > 1, "one payload holds a megabyte at most");
        var joiner = new NumbersSync.Joiner();
        assertNull(joiner.add(pieces.get(0))); // a join that broke off
        CompoundTag got = null;
        for (var piece : pieces) {
            assertNull(got);
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            NumbersSync.Piece.CODEC.encode(buf, piece);
            assertTrue(buf.readableBytes() < 1048576);
            got = joiner.add(NumbersSync.Piece.CODEC.decode(buf));
        }
        assertEquals(table, got);
        assertThrows(java.io.IOException.class, () -> joiner.add(pieces.get(1)));
    }

    @Test
    void dimensionNumbersArriveAsSent() {
        CompoundTag numbers = new CompoundTag(), version = new CompoundTag();
        version.putInt("mod:mars", 201);
        numbers.put("1.12.2", version);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        NumbersSync.Dimensions.CODEC.encode(buf, new NumbersSync.Dimensions(numbers));
        assertEquals(numbers, NumbersSync.Dimensions.CODEC.decode(buf).numbers());
        assertEquals(0, buf.readableBytes());
    }

    private static CompoundTag playedWith(String... mods) {
        CompoundTag root = written(true), fml = new CompoundTag();
        var list = new net.minecraft.nbt.ListTag();
        for (String mod : mods) {
            CompoundTag t = new CompoundTag();
            t.putString("ModId", mod);
            t.putString("ModVersion", "1");
            list.add(t);
        }
        fml.put("LoadingModList", list);
        root.put("fml", fml);
        return root;
    }

    /** Only a world that an earlier build of the layer has run has numbers of that build. */
    @Test
    void onlyAWorldPlayedWithAnEarlierBuildIsOlder() throws Exception {
        String layer = org.kylebeep.legacyconnector.LegacyConnector.MOD_ID;
        SavedNumbers.mods = () -> Map.of(layer, "2", "a", "1");
        lane.with("a:x");
        SavedNumbers.onLevelRead(playedWith(layer, "a", "gone"), file("one"));
        save("one", true);
        assertEquals(List.of(true), lane.olders);
        SavedNumbers.onServerStopped();
        lane.olders.clear();
        open("one");
        assertEquals(List.of(false), lane.olders, "from then on the saved table counts");
        SavedNumbers.onServerStopped();
        lane.olders.clear();
        SavedNumbers.onLevelRead(playedWith("a"), file("two"));
        save("two", true);
        assertEquals(List.of(false), lane.olders, "never had old mods");
    }

    @Test
    void oldModsThatComeLaterFindTheKindOfTheWorld() throws Exception {
        String layer = org.kylebeep.legacyconnector.LegacyConnector.MOD_ID;
        SavedNumbers.mods = () -> Map.of(layer, "2");
        lane.with("a:x");
        SavedNumbers.lanes = List::of;
        CompoundTag begun = save("new", false); // by this build, without old mods
        SavedNumbers.onServerStopped();
        begun.put("fml", playedWith(layer).get("fml"));
        NbtIo.writeCompressed(begun, file("new"));
        SavedNumbers.onLevelRead(playedWith(layer), file("old"));
        save("old", true);
        SavedNumbers.onServerStopped();
        SavedNumbers.lanes = () -> List.of(lane);
        open("new");
        assertEquals(List.of(false), lane.olders);
        SavedNumbers.onServerStopped();
        lane.olders.clear();
        CompoundTag old = NbtIo.readCompressed(file("old"), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        old.put("fml", playedWith(layer).get("fml")); // the game writes it each time
        SavedNumbers.onLevelRead(old, file("old"));
        assertEquals(List.of(true), lane.olders);
    }

    /** A number asked for while the file is being put together is not taken for written. */
    @Test
    void whatIsAskedForDuringTheWriteIsWrittenOnceMore() throws Exception {
        lane.with("a:x");
        save("one", false);
        lane.growing = Map.of("shown", Map.of("a:x", 4096));
        lane.askedMeanwhile = Map.of("shown", Map.of("a:x", 4096, "b:y", 4097));
        save("one", true);
        assertTrue(SavedNumbers.unwritten());
        save("one", true);
        assertFalse(SavedNumbers.unwritten());
    }
}
