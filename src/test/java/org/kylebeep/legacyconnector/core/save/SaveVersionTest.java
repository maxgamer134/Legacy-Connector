package org.kylebeep.legacyconnector.core.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.WorldQuestion;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** The number of the layer's saved data: when it is read, written and raised, and which worlds are changed. */
class SaveVersionTest {
    private static final CompoundTag NOTHING = new CompoundTag();
    @TempDir
    Path dir;

    @BeforeEach
    @AfterEach
    void reset() {
        SaveWorlds.reset();
    }

    private static Tag mark(Path world) throws IOException {
        return SaveWorlds.level(world).get(SaveMark.KEY);
    }

    private static int number(Path world) throws IOException {
        return ((CompoundTag) mark(world)).getInt("Number");
    }

    // ------------------------------------------------------------------ nothing to change

    /** Today's case: worlds from before the number. */
    @Test
    void aWorldThatNeedsNoChangeOnlyGetsTheNumber() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        var before = SaveWorlds.bytes(world);
        CompoundTag root = SaveWorlds.level(world);
        SaveVersion.beforeRead(world, false);
        assertSame(root, SaveVersion.onLevelRead(root), "the others read what is there");
        assertNull(SaveVersion.takeAsk());
        assertNull(SaveVersion.agreed());
        assertEquals(before, SaveWorlds.bytes(world), "reading writes nothing");
        CompoundTag parts = SaveDraft.own(root);
        parts.put("somemod", root.get("somemod"));
        CompoundTag saved = SaveWorlds.save(world, world, parts);
        assertEquals(SaveVersion.CURRENT, number(world));
        saved.remove(SaveMark.KEY);
        assertTrue(SaveDraft.same(root, saved), "as before apart from the mark");
    }

    @Test
    void theNumberIsWrittenAgainWithEverySave() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        SaveWorlds.open(world);
        SaveWorlds.save(world, world, NOTHING);
        Tag first = mark(world);
        SaveWorlds.save(world, world, NOTHING);
        assertEquals(first, mark(world));
        SaveVersion.closed();
        SaveWorlds.open(world);
        SaveWorlds.save(world, world, NOTHING);
        assertEquals(first, mark(world), "and the path does not grow");
    }

    // ------------------------------------------------------------------ worlds nobody opened

    /** "Optimize World" writes level.dat from what the game knows, without the layer having read it. */
    @Test
    void aWorldThatIsNotOpenedKeepsItsMark() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path marked = SaveWorlds.make(dir.resolve("marked"), 2), bare = SaveWorlds.make(dir.resolve("bare"), -1), newer = SaveWorlds.make(dir.resolve("newer"), 9);
        SaveWorlds.save(marked, null, NOTHING);
        SaveWorlds.save(bare, null, NOTHING);
        SaveWorlds.save(newer, null, NOTHING);
        assertEquals(2, number(marked));
        assertNull(mark(bare), "not raised");
        assertEquals(9, number(newer));
        // the same while another world runs
        Path running = SaveWorlds.make(dir.resolve("running"), 3);
        SaveWorlds.open(running);
        SaveWorlds.save(marked, running, NOTHING);
        SaveWorlds.save(bare, running, NOTHING);
        assertEquals(2, number(marked));
        assertNull(mark(bare));
        SaveWorlds.save(running, running, NOTHING);
        assertEquals(3, number(running));
    }

    /** Read, a question or one of the game's own screens cancelled, then optimized. */
    @Test
    void aWorldThatWasReadAndNotStartedKeepsItsMark() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), 1);
        SaveWorlds.open(world);
        SaveWorlds.save(world, null, SaveDraft.own(SaveWorlds.level(world)));
        assertEquals(1, number(world));
        SaveWorlds.save(world, world, NOTHING);
        assertEquals(1, number(world), "and one that runs all the same, without an answer");
        // nothing to change in this one, so nothing was asked
        SaveWorlds.reset();
        Path bare = SaveWorlds.make(dir.resolve("bare"), -1);
        SaveWorlds.open(bare);
        SaveWorlds.save(bare, null, NOTHING);
        assertNull(mark(bare));
    }

    @Test
    void aRenameLeavesTheFileAsItIs() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        for (int number : new int[] {-1, 1, 9}) {
            Path world = SaveWorlds.make(dir.resolve("w" + number), number);
            CompoundTag root = SaveWorlds.level(world), before = root.copy();
            SaveVersion.onLevelWrite(root, world, null, false);
            assertTrue(SaveDraft.same(before, root), "number " + number);
        }
    }

    /** What was read of a world that was not started is this build's form of it, and other parts of the layer add it to every file. */
    @Test
    void aRenameTakesNothingFromThisBuild() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), 9);
        CompoundTag root = SaveWorlds.level(world), before = root.copy();
        root.put("legacyconnector_world", new CompoundTag());
        root.putString("legacyconnector_names", "of this build");
        SaveVersion.onLevelWrite(root, world, null, false);
        assertTrue(SaveDraft.same(before, root));
    }

    /** A newer build's world, written without being opened: it cannot be repaired later, so the first number has to do it right. */
    @Test
    void aNewerWorldThatIsNotOpenedKeepsWhatOnlyTheNewerBuildKnows() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS.subList(0, 1), 1);
        Path world = SaveWorlds.make(dir.resolve("w"), 2);
        CompoundTag file = SaveWorlds.level(world), parts = new CompoundTag();
        file.putString("legacyconnector_future", "kept");
        file.putString("legacyconnector_names", "form 2");
        SaveWorlds.write(world.resolve("level.dat"), file);
        parts.putString("legacyconnector_names", "form 1");
        parts.putString("legacyconnector_numbers", "of another world");
        parts.put("legacyconnector_world", new CompoundTag());
        CompoundTag saved = SaveWorlds.save(world, null, parts);
        CompoundTag mark = saved.getCompound(SaveMark.KEY);
        assertEquals(2, mark.getInt("Number"));
        assertArrayEquals(new int[] {1}, mark.getIntArray("WrittenBy"), "it says who wrote it");
        CompoundTag own = SaveDraft.own(saved), was = SaveDraft.own(file);
        own.remove(SaveMark.KEY);
        was.remove(SaveMark.KEY);
        assertTrue(SaveDraft.same(was, own), own.toString());
        // the same when another part has already put back what the file had
        SaveWorlds.write(world.resolve("level.dat"), file);
        saved = SaveWorlds.save(world, null, SaveDraft.own(file.copy()));
        assertArrayEquals(new int[] {1}, saved.getCompound(SaveMark.KEY).getIntArray("WrittenBy"));
        // the newer build looks at it from the lower number on
        List<Integer> ran = new ArrayList<>();
        SaveWorlds.steps(List.of(new SaveStep(0, 1, "a", draft -> ran.add(0)), new SaveStep(1, 2, "b", draft -> ran.add(1))), 2);
        SaveWorlds.open(world);
        assertEquals(List.of(1), ran);
    }

    /** An older or unmarked world is not raised, and gets nothing of this build's form either. */
    @Test
    void anOlderWorldThatIsNotOpenedStaysInItsForm() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        for (int number : new int[] {-1, 1, 3}) {
            Path world = SaveWorlds.make(dir.resolve("w" + number), number);
            CompoundTag before = SaveDraft.own(SaveWorlds.level(world)), parts = new CompoundTag();
            assertNull(SaveVersion.optimizing(world));
            parts.putString("legacyconnector_names", "today's form");
            assertTrue(SaveDraft.same(before, SaveDraft.own(SaveWorlds.save(world, null, parts))), "number " + number);
        }
    }

    /** The game leaves the loader's table of the original game out of the new file, so what was made from it has to be in there. */
    @Test
    void anOriginalWorldKeepsItsNumbers() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        CompoundTag parts = new CompoundTag();
        parts.putString("legacyconnector_original", "from the loader's table");
        assertEquals("from the loader's table", SaveWorlds.save(world, null, parts).getString("legacyconnector_original"));
        parts.putString("legacyconnector_original", "another");
        assertEquals("from the loader's table", SaveWorlds.save(world, null, parts).getString("legacyconnector_original"), "the file has its own by now");
    }

    @Test
    void optimizingANewerWorldIsAskedAboutFirst() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), 9);
        var before = SaveWorlds.bytes(world);
        SaveVersion.Ask ask = SaveVersion.optimizing(world);
        assertNotNull(ask);
        assertFalse(ask.refusal());
        assertNull(ask.preset());
        assertTrue(ask.message().getString().contains("save number 9, this one writes 3") && ask.message().getString().contains("Optimizing"), ask.message().getString());
        assertEquals(before, SaveWorlds.bytes(world));
        assertNull(SaveVersion.agreed(), "nothing else keeps it closed");
        SaveWorlds.save(world, null, NOTHING);
        assertNull(SaveVersion.optimizing(world), "asked about once");
        SaveWorlds.save(world, null, NOTHING);
        assertArrayEquals(new int[] {3}, SaveWorlds.level(world).getCompound(SaveMark.KEY).getIntArray("WrittenBy"));
        // a number that cannot be read may be a newer one
        CompoundTag root = SaveWorlds.level(world);
        root.putString(SaveMark.KEY, "?");
        SaveWorlds.write(world.resolve("level.dat"), root);
        ask = SaveVersion.optimizing(world);
        assertTrue(ask.message().getString().contains("cannot be read") && ask.message().getString().contains("Optimizing"), ask.message().getString());
        SaveWorlds.save(world, null, NOTHING);
        assertEquals(StringTag.valueOf("?"), mark(world), "and is asked about when the world is opened");
    }

    /** Read and left, then optimized: what was read counts for nothing. */
    @Test
    void optimizingForgetsWhatWasRead() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), 3);
        SaveWorlds.open(world);
        assertNull(SaveVersion.optimizing(world));
        CompoundTag parts = new CompoundTag();
        parts.putString("legacyconnector_names", "of this start");
        assertFalse(SaveWorlds.save(world, null, parts).contains("legacyconnector_names"));
    }

    @Test
    void anUnreadableFileDoesNotTurnIntoAnOldWorld() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), 9);
        Files.writeString(world.resolve("level.dat"), "broken");
        CompoundTag root = new CompoundTag();
        root.put("Data", new CompoundTag());
        SaveVersion.onLevelWrite(root, world, null, true);
        assertEquals(9, root.getCompound(SaveMark.KEY).getInt("Number"), "the older file has it");
        Files.writeString(world.resolve("level.dat_old"), "broken");
        root = new CompoundTag();
        root.put("Data", new CompoundTag());
        SaveVersion.onLevelWrite(root, world, null, true);
        assertTrue(SaveMark.read(root).damaged());
    }

    // ------------------------------------------------------------------ new worlds

    @Test
    void aNewWorldHasTodaysNumberFromTheStart() throws IOException {
        Path world = Files.createDirectories(dir.resolve("w"));
        SaveWorlds.save(world, null, NOTHING); // before its server starts
        assertEquals(SaveMark.of(SaveVersion.CURRENT), mark(world));
        SaveWorlds.save(world, world, NOTHING);
        assertEquals(SaveMark.of(SaveVersion.CURRENT), mark(world));
    }

    /** One was read, deleted and made again under its name; "recreate" makes a new folder. */
    @Test
    void aNewWorldHasNothingOfADeletedOne() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), 9);
        SaveWorlds.open(world);
        SaveVersion.takeAsk();
        assertNull(SaveVersion.agreed());
        try (var files = Files.walk(world)) {
            for (Path f : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(f);
        }
        Files.createDirectories(world);
        SaveWorlds.save(world, null, NOTHING);
        assertEquals(SaveMark.of(SaveVersion.CURRENT), mark(world));
    }

    /** Somebody deleted only level.dat: what is in the files can be of any age, so the steps have to look at it. */
    @Test
    void aNewFileForAnOldFolderDoesNotSayThatTheFolderIsNew() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        Files.delete(world.resolve("level.dat"));
        Files.delete(world.resolve("level.dat_old"));
        SaveWorlds.save(world, null, NOTHING);
        SaveWorlds.save(world, world, NOTHING);
        assertEquals(0, number(world));
        SaveVersion.closed();
        SaveWorlds.openAndAgree(world);
        assertEquals("rain!", SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said"));
        assertEquals(3, number(world));
    }

    // ------------------------------------------------------------------ steps

    @Test
    void theStepsWorkOnACopy() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        var before = SaveWorlds.bytes(world);
        CompoundTag root = SaveWorlds.level(world), input = root.copy();
        SaveVersion.beforeRead(world, false);
        CompoundTag now = SaveVersion.onLevelRead(root);
        assertTrue(SaveDraft.same(input, root), "what was read is not changed");
        assertEquals(2, now.getCompound("legacyconnector_world").getInt("Count"), "the other parts read today's form");
        assertTrue(SaveDraft.same(root.get("Data"), now.get("Data")));
        assertEquals(before, SaveWorlds.bytes(world), "nothing is written before the yes and the backup");
        // a crash, or a no, between backup and writing: the same again
        SaveVersion.closed();
        assertEquals(2, SaveWorlds.open(world).getCompound("legacyconnector_world").getInt("Count"));
        assertNotNull(SaveVersion.takeAsk());
        assertNull(SaveVersion.takeAsk(), "asked once");
        assertEquals(before, SaveWorlds.bytes(world));
    }

    @Test
    void noStepRunsTwice() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        for (int start = 0; start < 3; start++) {
            CompoundTag root = SaveWorlds.openAndAgree(world);
            SaveWorlds.save(world, null, SaveDraft.own(root)); // the client does, before the server starts
            SaveWorlds.save(world, world, SaveDraft.own(root));
            SaveVersion.closed();
            CompoundTag level = SaveWorlds.level(world);
            assertEquals(2, level.getCompound("legacyconnector_world").getInt("Count"));
            assertEquals("rain!", SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said"));
            assertEquals(3, number(world));
            assertEquals(3, level.getCompound(SaveMark.KEY).getList("Path", Tag.TAG_COMPOUND).size());
        }
    }

    @Test
    void onlyTheStepsFromItsNumberOn() throws IOException {
        List<String> ran = new ArrayList<>();
        List<SaveStep> steps = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String id = "s" + i;
            steps.add(new SaveStep(i, i + 1, id, draft -> ran.add(id)));
        }
        SaveWorlds.steps(steps, 4);
        for (int number = -1; number <= 4; number++) {
            ran.clear();
            SaveWorlds.open(SaveWorlds.make(dir.resolve("w" + number), number));
            assertEquals(List.of("s0", "s1", "s2", "s3").subList(Math.max(0, number), 4), ran);
        }
    }

    @Test
    void aStepThatFailsInTheMiddleChangesNothing() throws IOException {
        for (SaveStep.Work bad : List.<SaveStep.Work>of(draft -> {
            draft.level().getCompound("legacyconnector_world").putInt("Count", 99);
            throw new IllegalStateException("C:/secret/folder of Alex");
        }, draft -> {
            throw new StackOverflowError();
        }, draft -> draft.level().put("somemod", new CompoundTag()), draft -> draft.level().remove(SaveMark.KEY), draft -> draft.file("data/somemod.dat"),
                draft -> draft.file("playerdata/x.dat"), draft -> draft.file("data/legacyconnector_units.dat"), draft -> draft.file("../data/legacyconnector_x.dat"),
                draft -> draft.file(SaveWorlds.FILE, null))) {
            SaveWorlds.reset();
            SaveWorlds.steps(List.of(SaveWorlds.STEPS.get(0), SaveWorlds.STEPS.get(1), new SaveStep(2, 3, "bad", bad)), 3);
            Path world = SaveWorlds.make(dir.resolve("w"), 1);
            var before = SaveWorlds.bytes(world);
            CompoundTag root = SaveWorlds.level(world), input = root.copy();
            SaveVersion.beforeRead(world, false);
            assertSame(root, SaveVersion.onLevelRead(root));
            assertTrue(SaveDraft.same(input, root));
            SaveVersion.Ask ask = SaveVersion.takeAsk();
            assertTrue(ask.refusal());
            assertNull(ask.preset(), "no answer opens it");
            assertTrue(ask.message().getString().contains("step bad"), ask.message().getString());
            assertNotNull(SaveVersion.agreed());
            assertEquals(before, SaveWorlds.bytes(world));
            SaveWorlds.save(world, world, NOTHING);
            assertEquals(1, number(world));
            String report = String.join("\n", SaveVersion.reportLines());
            assertTrue(report.contains("Step bad (2 -> 3) failed"), report);
            assertFalse(report.contains("secret") || report.contains("Alex") || report.contains(dir.getFileName().toString()), report);
        }
    }

    @Test
    void aChainThatDoesNotFitClosesOlderWorldsOnly() throws IOException {
        SaveWorlds.steps(List.of(SaveWorlds.STEPS.get(0), SaveWorlds.STEPS.get(2)), 3);
        SaveWorlds.open(SaveWorlds.make(dir.resolve("old"), 1));
        assertTrue(SaveVersion.takeAsk().refusal());
        SaveWorlds.open(SaveWorlds.make(dir.resolve("now"), 3));
        assertNull(SaveVersion.takeAsk());
    }

    @Test
    void theReportTellsWhatHappened() throws IOException {
        SaveWorlds.steps(List.of(new SaveStep(0, 1, "leaves-out", draft -> {
            for (int i = 0; i < 500; i++) draft.skip("an entry of kind " + i % 50);
            draft.level().getCompound("legacyconnector_world").putInt("Count", 5);
        })), 1);
        SaveWorlds.openAndAgree(SaveWorlds.make(dir.resolve("w"), -1));
        List<String> report = SaveVersion.reportLines();
        String all = String.join("\n", report);
        assertTrue(all.contains("no number") && all.contains("this build writes number 1"), all);
        assertTrue(all.matches("(?s).*Step leaves-out \\(0 -> 1\\): \\d+ ms.*"), all);
        assertTrue(all.contains("an entry of kind 0 (10 times)") && all.contains("and 300 more"), all);
        assertEquals(SaveDraft.TOLD + 1, report.stream().filter(l -> l.contains("Not brought over")).count());
        assertTrue(all.contains("the world has number 1 now"), all);
        for (int i = 0; i < 100; i++) SaveWorlds.open(dir.resolve("w"));
        assertTrue(SaveVersion.reportLines().size() <= 200);
    }

    // ------------------------------------------------------------------ newer and damaged

    @Test
    void aNewerWorldIsAskedAboutAndKeepsItsNumber() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), 9);
        CompoundTag root = SaveWorlds.level(world);
        root.putString("legacyconnector_future", "kept");
        root.putBoolean("legacyconnector_numbers_earlier", true); // left out on purpose by the part that has it
        root.getCompound(SaveMark.KEY).putString("More", "kept too");
        SaveWorlds.write(world.resolve("level.dat"), root);
        assertEquals(1, SaveWorlds.open(world).getCompound("legacyconnector_world").getInt("Count"), "no step runs");
        SaveVersion.Ask ask = SaveVersion.takeAsk();
        assertFalse(ask.refusal());
        assertTrue(ask.message().getString().contains("save number 9, this one writes 3"));
        assertNull(SaveVersion.agreed());
        for (Path running : new Path[] {null, world, world}) {
            SaveWorlds.save(world, running, NOTHING);
            root = SaveWorlds.level(world);
            assertEquals("kept", root.getString("legacyconnector_future"));
            assertFalse(root.contains("legacyconnector_numbers_earlier"));
            assertEquals("kept too", root.getCompound(SaveMark.KEY).getString("More"));
            assertEquals(9, number(world));
            assertArrayEquals(new int[] {3}, root.getCompound(SaveMark.KEY).getIntArray("WrittenBy"));
        }
        // the next start of the same build does not ask again, another one does
        SaveVersion.closed();
        SaveWorlds.open(world);
        assertNull(SaveVersion.takeAsk());
        SaveWorlds.save(world, null, NOTHING);
        assertEquals("kept", SaveWorlds.level(world).getString("legacyconnector_future"));
        SaveWorlds.steps(SaveWorlds.STEPS.subList(0, 2), 2);
        SaveWorlds.open(world);
        assertNotNull(SaveVersion.takeAsk());
        assertNull(SaveVersion.agreed());
        SaveWorlds.save(world, world, NOTHING);
        assertArrayEquals(new int[] {2, 3}, SaveWorlds.level(world).getCompound(SaveMark.KEY).getIntArray("WrittenBy"));
        // back with the newer build: the steps look at everything the older ones may have written
        List<Integer> ran = new ArrayList<>();
        List<SaveStep> steps = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            int n = i;
            steps.add(new SaveStep(i, i + 1, "s" + i, draft -> ran.add(n)));
        }
        SaveWorlds.steps(steps, 9);
        SaveWorlds.open(world);
        assertEquals(List.of(2, 3, 4, 5, 6, 7, 8), ran);
        SaveWorlds.save(world, world, NOTHING);
        assertFalse(SaveWorlds.level(world).getCompound(SaveMark.KEY).contains("WrittenBy"));
    }

    @Test
    void aDamagedMarkIsAskedAboutAndKept() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        CompoundTag wrong = new CompoundTag(), negative = SaveMark.of(-4), by = SaveMark.of(3), high = SaveMark.of(3);
        wrong.putString("Number", "three");
        by.putString("WrittenBy", "x");
        high.put("WrittenBy", new IntArrayTag(new int[] {3}));
        int n = 0;
        for (Tag tag : new Tag[] {StringTag.valueOf("x"), IntTag.valueOf(3), new CompoundTag(), wrong, negative, by, high}) {
            Path world = SaveWorlds.make(dir.resolve("w" + n++), -1);
            CompoundTag root = SaveWorlds.level(world);
            root.put(SaveMark.KEY, tag);
            root.putString(SaveMark.UNREADABLE, "an earlier one");
            SaveWorlds.write(world.resolve("level.dat"), root);
            var before = SaveWorlds.bytes(world);
            SaveWorlds.open(world);
            SaveVersion.Ask ask = SaveVersion.takeAsk();
            assertFalse(ask.refusal());
            assertEquals("World with unclear data", ask.title().getString());
            assertEquals(before, SaveWorlds.bytes(world));
            assertNull(SaveVersion.agreed());
            SaveWorlds.save(world, world, NOTHING);
            root = SaveWorlds.level(world);
            assertEquals(3, number(world));
            assertEquals(tag, root.get(SaveMark.UNREADABLE + 2));
            assertEquals("an earlier one", root.getString(SaveMark.UNREADABLE));
            SaveVersion.closed();
            SaveWorlds.open(world);
            assertNull(SaveVersion.takeAsk(), "asked about once");
        }
    }

    // ------------------------------------------------------------------ one after the other

    /** What the reader of these notes cannot use would be written over with the next save. */
    @Test
    void notesThatCannotBeReadStayBesideTheNewOnes() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), 1);
        CompoundTag root = SaveWorlds.level(world), notes = root.getCompound("legacyconnector_world"), used = new CompoundTag();
        used.put("1.12.2", new IntArrayTag(new int[] {0, 5}));
        notes.put("UsedDimensions", used);
        assertNull(SaveVersion.damagedNotes(notes), "as it is written");
        used.put("1.7.10", StringTag.valueOf("?"));
        notes.put("GameRules", IntTag.valueOf(3));
        SaveWorlds.write(world.resolve("level.dat"), root);
        CompoundTag damaged = new CompoundTag();
        damaged.put("UsedDimensions", used.copy());
        damaged.put("GameRules", IntTag.valueOf(3));
        for (int start = 0; start < 2; start++) {
            SaveWorlds.open(world);
            CompoundTag parts = new CompoundTag();
            parts.put("legacyconnector_world", notes);
            CompoundTag saved = SaveWorlds.save(world, world, parts);
            assertEquals(damaged, saved.get("legacyconnector_world_unreadable"));
            assertFalse(saved.contains("legacyconnector_world_unreadable2"), "the same thing once");
            SaveVersion.closed();
        }
        SaveWorlds.open(world);
        CompoundTag parts = new CompoundTag();
        parts.put("legacyconnector_world", StringTag.valueOf("all of it"));
        SaveWorlds.save(world, world, parts);
        SaveWorlds.open(world);
        CompoundTag saved = SaveWorlds.save(world, world, NOTHING);
        assertEquals(damaged, saved.get("legacyconnector_world_unreadable"));
        assertEquals(StringTag.valueOf("all of it"), saved.get("legacyconnector_world_unreadable2"));
    }

    /** The game writes the file once before the world's server runs; a crash right after that, and again at the next start. */
    @Test
    void notesThatCannotBeReadAreInTheFirstSaveToo() throws IOException {
        for (int number : new int[] {-1, 1}) { // UNCHANGED and CURRENT
            Path world = SaveWorlds.make(dir.resolve("w" + number), number);
            CompoundTag root = SaveWorlds.level(world), parts = new CompoundTag();
            root.put("legacyconnector_world", StringTag.valueOf("damaged"));
            SaveWorlds.write(world.resolve("level.dat"), root);
            parts.put("legacyconnector_world", new CompoundTag());
            for (int start = 0; start < 3; start++) {
                SaveWorlds.open(world);
                CompoundTag saved = SaveWorlds.save(world, null, parts);
                assertEquals(StringTag.valueOf("damaged"), saved.get("legacyconnector_world_unreadable"), "number " + number + ", start " + start);
                assertEquals(new CompoundTag(), saved.get("legacyconnector_world"), "the world was read: what the others write stands");
                assertEquals(number >= 0, saved.contains(SaveMark.KEY), "not raised before the server runs");
                SaveVersion.closed();
            }
        }
    }

    @Test
    void twoWorldsInOneSession() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path first = SaveWorlds.make(dir.resolve("first"), 9), second = SaveWorlds.make(dir.resolve("second"), 1), third = dir.resolve("third");
        CompoundTag root = SaveWorlds.level(first);
        root.putString("legacyconnector_future", "of the first");
        SaveWorlds.write(first.resolve("level.dat"), root);
        SaveWorlds.openAndAgree(first);
        SaveWorlds.save(first, first, NOTHING);
        WorldStateReset.serverStopped();
        SaveWorlds.save(first, null, NOTHING); // optimized after it was left: as any world nobody has open
        assertEquals(9, number(first));
        SaveWorlds.openAndAgree(second);
        SaveWorlds.save(second, second, NOTHING);
        assertEquals(3, number(second));
        assertFalse(SaveWorlds.level(second).contains("legacyconnector_future"));
        assertFalse(((CompoundTag) mark(second)).contains("WrittenBy"));
        WorldStateReset.serverStopped();
        Files.createDirectories(third);
        SaveWorlds.save(third, null, NOTHING);
        assertEquals(SaveMark.of(3), mark(third));
    }

    @Test
    void theWorldIsForgottenWhenItIsLeft() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        Path world = SaveWorlds.make(dir.resolve("w"), 1);
        SaveWorlds.open(world);
        WorldStateReset.clientLoggedOut();
        assertNotNull(SaveVersion.takeAsk(), "the client's logout comes before the last save");
        SaveWorlds.open(world);
        WorldStateReset.serverStopped();
        assertNull(SaveVersion.takeAsk());
        assertNull(SaveVersion.agreed());
        SaveVersion.closed(); // with nothing read
        assertEquals(1, number(world));
    }

    // ------------------------------------------------------------------ answers

    @Test
    void theServerNeverWaits() throws IOException {
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        SaveWorlds.open(SaveWorlds.make(dir.resolve("old"), 1));
        SaveVersion.Ask older = SaveVersion.takeAsk();
        SaveWorlds.open(SaveWorlds.make(dir.resolve("new"), 9));
        SaveVersion.Ask newer = SaveVersion.takeAsk();
        for (var way : SaveVersion.NewerOnServer.values()) assertEquals(WorldQuestion.Answer.CONFIRM, older.server(way));
        assertEquals(WorldQuestion.Answer.CANCEL, newer.server(SaveVersion.NewerOnServer.REFUSE));
        assertEquals(WorldQuestion.Answer.CONFIRM, newer.server(SaveVersion.NewerOnServer.BACK_UP_AND_GO_ON));
    }
}
