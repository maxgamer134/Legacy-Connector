package org.kylebeep.legacyconnector.core.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Changed data comes into a world as a whole or not at all, wherever it is cut short. */
class SaveCommitTest {
    @TempDir
    Path dir;

    /** Stops at one of its calls, as a crash or a full disk does; a write leaves half a file behind. */
    private static final class Breaks extends SaveCommit.Disk {
        int left;

        Breaks(int left) {
            this.left = left;
        }

        private void step() throws IOException {
            if (left-- == 0) throw new IOException("stopped");
            if (left < -1) throw new AssertionError("goes on after a failure");
        }

        @Override
        void write(Path file, byte[] content) throws IOException {
            if (left == 0) Files.write(file, Arrays.copyOf(content, content.length / 2));
            step();
            super.write(file, content);
        }

        @Override
        void move(Path from, Path to) throws IOException {
            step();
            super.move(from, to);
        }

        @Override
        void delete(Path file) throws IOException {
            step();
            super.delete(file);
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        SaveWorlds.reset();
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
    }

    private static int number(CompoundTag root) {
        return root.getCompound(SaveMark.KEY).getInt("Number");
    }

    /** 0: as it was; 1: all of it is in the new form. Anything between fails. */
    private static int form(Path world) throws IOException {
        CompoundTag root = SaveWorlds.level(world);
        int number = number(root), count = root.getCompound("legacyconnector_world").getInt("Count");
        String said = SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said");
        String all = number + " " + count + " " + said;
        assertTrue(all.equals("0 1 rain") || all.equals("3 2 rain!"), all);
        return number == 3 ? 1 : 0;
    }

    @Test
    void theChangeIsWrittenAndNothingElse() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        CompoundTag before = SaveWorlds.level(world);
        var files = SaveWorlds.bytes(world);
        SaveWorlds.openAndAgree(world);
        assertEquals(1, form(world));
        CompoundTag after = SaveWorlds.level(world);
        assertTrue(SaveDraft.same(before.get("Data"), after.get("Data")), "the game's part, NaN and all");
        assertEquals(before.get("somemod"), after.get("somemod"));
        assertEquals(before.getAllKeys().size() + 1, after.getAllKeys().size());
        var now = SaveWorlds.bytes(world);
        assertEquals(files.keySet(), now.keySet(), "nothing is left lying around");
        assertEquals(files.get("data/somemod.dat"), now.get("data/somemod.dat"));
        assertTrue(SaveDraft.same(after, SaveWorlds.read(world.resolve("level.dat_old"))), "the game may go back to it, and its files are changed");
        assertEquals(java.util.List.of("first-number", "count", "file"),
                after.getCompound(SaveMark.KEY).getList("Path", 10).stream().map(t -> ((CompoundTag) t).getString("Step")).toList());
    }

    /** Stopped at every single thing it does on the disk: the next start finds an old world, or finishes the new one. */
    @Test
    void aCrashAnywhereLeavesTheWorldOldOrNew() throws IOException {
        int stops = 0, old = 0, finished = 0;
        for (int at = 0; ; at++) {
            Path world = SaveWorlds.make(dir.resolve("w" + at), -1);
            SaveWorlds.open(world);
            assertNotNull(SaveVersion.takeAsk());
            Breaks breaks = new Breaks(at);
            SaveCommit.disk = breaks;
            boolean stopped = SaveVersion.agreed() != null;
            SaveWorlds.reset(); // the next start of the game
            SaveWorlds.steps(SaveWorlds.STEPS, 3);
            if (!stopped) break;
            stops++;
            SaveWorlds.open(world);
            assertFalse(Files.exists(world.resolve(SaveCommit.FOLDER)), "stop " + at);
            boolean asks = SaveVersion.takeAsk() != null;
            assertEquals(asks ? 0 : 1, form(world), "stop " + at);
            if (asks) old++;
            else finished++;
            assertNull(SaveVersion.agreed());
            assertEquals(1, form(world), "stop " + at + ": and each step ran once");
            assertEquals(3, number(SaveWorlds.read(world.resolve("level.dat_old"))), "stop " + at);
        }
        assertTrue(stops > 8 && old > 2 && finished > 4, stops + " stops, " + old + " old, " + finished + " finished");
    }

    /** The start after a crash may end the same way. */
    @Test
    void finishingCanBeCutShortToo() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        SaveWorlds.open(world);
        SaveCommit.disk = new SaveCommit.Disk() {
            @Override
            void move(Path from, Path to) throws IOException {
                if (!to.endsWith(SaveCommit.PLAN)) throw new IOException("stopped");
                super.move(from, to);
            }
        };
        assertTrue(SaveVersion.agreed().getString().contains("only in part"));
        for (int at = 0; at < 3; at++) {
            SaveCommit.disk = new Breaks(at);
            SaveWorlds.open(world);
            assertTrue(SaveVersion.takeAsk().refusal(), "closed until it is finished");
        }
        SaveCommit.disk = new SaveCommit.Disk();
        SaveWorlds.open(world);
        assertNull(SaveVersion.takeAsk());
        assertEquals(1, form(world));
    }

    /** A world whose change was begun, with nothing moved yet. */
    private Path begun(String name, int moves) throws IOException {
        return begun(SaveWorlds.make(dir.resolve(name), -1), moves);
    }

    private static Path begun(Path world, int moves) throws IOException {
        SaveWorlds.open(world);
        SaveCommit.disk = new SaveCommit.Disk() {
            int left = moves + 1; // the plan itself

            @Override
            void move(Path from, Path to) throws IOException {
                if (left-- == 0) throw new IOException("stopped");
                super.move(from, to);
            }
        };
        assertNotNull(SaveVersion.agreed());
        assertTrue(SaveCommit.begun(world));
        SaveCommit.disk = new SaveCommit.Disk();
        return world;
    }

    /** The player renames the world on the world list before opening it again: the game rewrites level.dat from what it read. */
    @Test
    void aRenameInBetweenStays() throws IOException {
        Path world = begun("w", 1);
        CompoundTag root = SaveWorlds.level(world);
        root.getCompound("Data").putString("LevelName", "Away");
        SaveWorlds.write(world.resolve("level.dat"), root);
        SaveWorlds.open(world);
        assertNull(SaveVersion.takeAsk());
        assertEquals(1, form(world));
        assertEquals("Away", SaveWorlds.level(world).getCompound("Data").getString("LevelName"));
    }

    /** "Optimize World" finishes the change before anything is written, or does not begin. */
    @Test
    void optimizingFinishesTheChangeFirst() throws IOException {
        for (int moved = 0; moved < 3; moved++) {
            Path world = begun("w" + moved, moved);
            assertNull(SaveVersion.optimizing(world), "today's number then");
            assertFalse(SaveCommit.begun(world));
            assertEquals(1, form(world));
        }
        Path world = begun("b", 1);
        CompoundTag root = SaveWorlds.level(world);
        root.getCompound("legacyconnector_world").putInt("Count", 50);
        SaveWorlds.write(world.resolve("level.dat"), root);
        var before = SaveWorlds.bytes(world);
        assertTrue(SaveVersion.optimizing(world).refusal());
        assertEquals(before, SaveWorlds.bytes(world));
    }

    /** Whatever else writes the file of a world nobody has opened must leave the plan fitting, also for a build that is older than the plan. */
    @Test
    void aWriteWithoutReadingLeavesTheChangeToBeFinished() throws IOException {
        for (int target : new int[] {3, 1}) for (int from : new int[] {-1, 2}) {
            SaveWorlds.steps(SaveWorlds.STEPS, 3);
            Path world = begun(SaveWorlds.make(dir.resolve("w" + target + from), from), 1);
            SaveWorlds.steps(SaveWorlds.STEPS.subList(0, target), target);
            CompoundTag parts = new CompoundTag();
            parts.putString("legacyconnector_names", "of this start");
            SaveVersion.closed();
            SaveWorlds.save(world, null, parts);
            assertTrue(SaveCommit.begun(world));
            SaveWorlds.steps(SaveWorlds.STEPS, 3);
            SaveWorlds.open(world);
            assertNull(SaveVersion.takeAsk());
            assertEquals(3, number(SaveWorlds.level(world)));
            assertEquals("rain!", SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said"));
        }
    }

    @Test
    void whatSomethingElseChangedIsNotOverwritten() throws IOException {
        // nothing was moved: the plan is dropped and the steps run on what is there now
        Path world = begun("a", 0);
        CompoundTag file = new CompoundTag();
        file.putString("Said", "snow");
        SaveWorlds.write(world.resolve(SaveWorlds.FILE), file);
        SaveWorlds.openAndAgree(world);
        assertEquals("snow!", SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said"));
        // one was moved: neither the old nor the new form
        world = begun("b", 1);
        CompoundTag root = SaveWorlds.level(world);
        root.getCompound("legacyconnector_world").putInt("Count", 50);
        SaveWorlds.write(world.resolve("level.dat"), root);
        var before = SaveWorlds.bytes(world);
        SaveWorlds.open(world);
        assertTrue(SaveVersion.takeAsk().refusal());
        assertNotNull(SaveVersion.agreed());
        assertEquals(before, SaveWorlds.bytes(world));
    }

    /** A plan in a world from elsewhere must not write outside of it. */
    @Test
    void aPlanCannotLeaveTheWorld() throws IOException {
        for (String path : new String[] {"../data/legacyconnector_x.dat", "data/../../data/legacyconnector_x.dat", "/data/legacyconnector_x.dat", "data/somemod.dat", "C:/data/legacyconnector_x.dat"}) {
            Path world = begun("w" + path.hashCode(), 0);
            Path plan = world.resolve(SaveCommit.FOLDER).resolve(SaveCommit.PLAN);
            CompoundTag tag = SaveWorlds.read(plan);
            ListTag files = tag.getList("Files", 10);
            files.getCompound(0).putString("Path", path);
            files.getCompound(0).remove("Old");
            SaveWorlds.write(plan, tag);
            var before = SaveWorlds.bytes(dir);
            SaveWorlds.open(world);
            assertTrue(SaveVersion.takeAsk().refusal(), path);
            assertEquals(before, SaveWorlds.bytes(dir), path);
        }
    }

    /** The server found level.dat broken and read the older file; the game puts that one in its place afterwards. */
    @Test
    void theOlderFileIsChangedWhenItWasRead() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        Files.writeString(world.resolve("level.dat"), "broken");
        SaveVersion.beforeRead(world, true);
        SaveVersion.onLevelRead(SaveWorlds.read(world.resolve("level.dat_old")));
        assertNotNull(SaveVersion.takeAsk());
        assertNull(SaveVersion.agreed());
        assertEquals("broken", Files.readString(world.resolve("level.dat")), "the game keeps it as corrupted");
        Files.move(world.resolve("level.dat_old"), world.resolve("level.dat"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        assertEquals(1, form(world));
    }

    @Test
    void aFileChangedWhileThePlayerThinksStopsIt() throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w"), -1);
        SaveWorlds.open(world);
        CompoundTag file = new CompoundTag();
        file.putString("Said", "snow");
        SaveWorlds.write(world.resolve(SaveWorlds.FILE), file);
        assertTrue(SaveVersion.agreed().getString().contains("Nothing in the world was changed"));
        assertEquals("snow", SaveWorlds.read(world.resolve(SaveWorlds.FILE)).getString("Said"));
        assertEquals(1, SaveWorlds.level(world).getCompound("legacyconnector_world").getInt("Count"));
    }
}
