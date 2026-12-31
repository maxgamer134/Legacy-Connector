package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.save.SaveStep;
import org.kylebeep.legacyconnector.core.save.SaveVersion;
import org.kylebeep.legacyconnector.core.save.SaveWorlds;

/** The form of the layer's own data and the other questions about a world: one after the other, one backup, and nothing written before it. */
class SaveVersionQuestionTest {
    private static final List<String> PROPERTIES = List.of("fml.queryResult", "fml.doNotBackup", org.kylebeep.legacyconnector.core.flags.Flags.OPEN_NEWER_WORLD.property());
    private final Map<String, String> were = new java.util.HashMap<>();
    @TempDir
    Path dir;
    private int backups;

    /** A console nobody may read from. */
    private static final InputStream NO_CONSOLE = new InputStream() {
        @Override
        public int read() {
            throw new AssertionError("waits for the console");
        }
    };

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
    }

    @BeforeEach
    void start() {
        for (String p : PROPERTIES) were.put(p, System.clearProperty(p));
        SaveWorlds.reset();
        SaveWorlds.steps(SaveWorlds.STEPS, 3);
        WorldQuestion.begin();
    }

    @AfterEach
    void end() {
        were.forEach((p, value) -> {
            if (value == null) System.clearProperty(p);
            else System.setProperty(p, value);
        });
        WorldQuestion.closed();
        WorldQuestion.begin();
        SaveWorlds.reset();
    }

    /** {@code level.dat} is read, as {@code LevelStorageAccess.readAdditionalLevelSaveData} does. */
    private Path open(int number) throws IOException {
        Path world = SaveWorlds.make(dir.resolve("w" + number), number);
        CompoundTag root = SaveWorlds.open(world);
        assertNotNull(root);
        WorldQuestion.begin();
        return world;
    }

    private WorldQuestion.Backup backup(Path world) throws IOException {
        var before = SaveWorlds.bytes(world);
        return () -> {
            assertEquals(before, SaveWorlds.bytes(world), "the backup is of the world as it was");
            backups++;
            return Path.of("x.zip");
        };
    }

    private boolean server(WorldQuestion q, Path world, InputStream console) throws IOException {
        return q.askServer(console, backup(world)) && SaveVersion.agreed() == null;
    }

    private static int count(Path world) throws IOException {
        return SaveWorlds.read(world.resolve("level.dat")).getCompound("legacyconnector_world").getInt("Count");
    }

    @Test
    void anOlderWorldOnAServerIsBackedUpAndOpenedWithoutAnAnswer() throws IOException {
        System.setProperty("fml.doNotBackup", "true"); // not for a world that is rewritten
        Path world = open(1);
        assertTrue(server(WorldQuestion.take(), world, NO_CONSOLE));
        assertEquals(1, backups);
        assertEquals(2, count(world));
        assertNull(WorldQuestion.take());
    }

    @Test
    void withoutABackupTheWorldStaysAsItWas() throws IOException {
        Path world = open(1);
        assertFalse(WorldQuestion.take().askServer(NO_CONSOLE, () -> {
            throw new IOException("disk full");
        }));
        assertEquals(1, count(world));
    }

    @Test
    void aWorldThatNeedsNothingIsNotAskedAbout() throws IOException {
        Path world = open(3);
        var before = SaveWorlds.bytes(world);
        assertNull(WorldQuestion.take());
        assertNull(SaveVersion.agreed());
        assertEquals(before, SaveWorlds.bytes(world));
    }

    @Test
    void missingContentIsAskedAboutAfterwardsWithOneBackup() throws IOException {
        Path world = open(1);
        WorldQuestion.gone("item", "wtest:lost");
        System.setProperty("fml.doNotBackup", "true");
        WorldQuestion q = WorldQuestion.take();
        assertEquals("World from an older Legacy Connector", q.title().getString());
        assertFalse(q.message(true).getString().contains("backup"), "said with the last question");
        assertTrue(q.next().message(q.next().backs()).getString().contains("A backup of the world is made first."));
        assertFalse(server(q, world, console("/fml cancel\n")));
        assertEquals(0, backups);
        assertEquals(1, count(world), "a no to the second question leaves the first undone");
        world = open(1);
        WorldQuestion.gone("item", "wtest:lost");
        assertTrue(server(WorldQuestion.take(), world, console("/fml confirm\n")));
        assertEquals(1, backups);
        assertEquals(2, count(world));
    }

    private static InputStream console(String text) {
        return new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void aWorldAModRefusesIsNotAskedAboutMore() throws IOException {
        Path world = open(1);
        WorldQuestion.refused("item", "wtest:lost");
        WorldQuestion q = WorldQuestion.take();
        assertTrue(q.isRefusal());
        assertFalse(server(q, world, NO_CONSOLE));
        assertEquals(1, count(world));
    }

    @Test
    void aFailedStepClosesTheWorldWhateverWasPreset() throws IOException {
        for (String p : PROPERTIES) System.setProperty(p, p.equals("fml.queryResult") ? "confirm" : "true");
        SaveWorlds.steps(List.of(new SaveStep(0, 1, "bad", draft -> {
            throw new IOException("no");
        })), 1);
        Path world = open(-1);
        WorldQuestion.gone("item", "wtest:lost");
        WorldQuestion q = WorldQuestion.take();
        assertTrue(q.isRefusal());
        assertNull(q.next());
        assertFalse(server(q, world, NO_CONSOLE));
        assertEquals(0, backups);
    }

    /** With the choice as it stands; both ways are in SaveVersionTest. */
    @Test
    void aNewerWorldOnAServer() throws IOException {
        Path world = open(9);
        System.setProperty("fml.queryResult", "confirm"); // a yes to missing content is none to this
        WorldQuestion q = WorldQuestion.take();
        assertNull(q.preset());
        q.askServer(NO_CONSOLE, backup(world)); // whichever way: it does not wait
        backups = 0;
        System.clearProperty("fml.queryResult");
        org.kylebeep.legacyconnector.core.flags.Flags.OPEN_NEWER_WORLD.set("true");
        world = open(9);
        assertTrue(server(WorldQuestion.take(), world, NO_CONSOLE));
        assertEquals(1, backups);
        System.setProperty("fml.queryResult", "cancel");
        world = open(9);
        assertFalse(server(WorldQuestion.take(), world, NO_CONSOLE));
    }

    /** "Optimize World": this question alone, always with a backup, and nothing of a world that was read before. */
    @Test
    void aWorldThatIsOnlyOptimized() throws IOException {
        assertNull(WorldQuestion.unopened(SaveVersion.optimizing(SaveWorlds.make(dir.resolve("old"), 1))));
        System.setProperty("fml.doNotBackup", "true");
        open(1);
        WorldQuestion.gone("item", "wtest:lost");
        WorldQuestion q = WorldQuestion.unopened(SaveVersion.optimizing(SaveWorlds.make(dir.resolve("new"), 9)));
        assertFalse(q.isRefusal());
        assertNull(q.next());
        assertNull(q.preset());
        assertTrue(q.backs());
        assertTrue(q.message(true).getString().endsWith("A backup of the world is made first."), q.message(true).getString());
        assertNull(SaveVersion.agreed());
    }

    @Test
    void aWorldThatStaysClosedIsForgotten() throws IOException {
        open(1);
        WorldQuestion.closed();
        assertNull(SaveVersion.agreed());
        assertNull(WorldQuestion.take());
        WorldQuestion.closed(); // with nothing read
    }
}
