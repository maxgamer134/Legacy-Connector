package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The question 1.12.2 mods ask for every column around a portal: was this chunk made before? */
public class SavedChunksTest {
    @TempDir
    Path folder;
    private File file;
    private String target;
    private SavedChunks chunks;

    @BeforeEach
    void aRegion() throws Exception {
        file = folder.resolve("r.0.0.mca").toFile();
        Files.write(file.toPath(), new byte[8192]);
        chunks = new SavedChunks(folder.toFile());
    }

    private void save(int x, int z, int sector, int time, String status) throws Exception {
        save(x, z, sector, time, status, x);
    }

    /** What the game's RegionFile.write leaves: the chunk, its place and the time in the table. */
    private void save(int x, int z, int sector, int time, String status, int saysX) throws Exception {
        save(file, target, x, z, sector, time, status, saysX);
    }

    public static void save(File file, String target, int x, int z, int sector, int time, String status, int saysX) throws Exception {
        save(file, target, x, z, sector, time, status, saysX, null);
    }

    /** @param attachments what the chunk carries of NeoForge's data, or null */
    public static void save(File file, String target, int x, int z, int sector, int time, String status, int saysX, CompoundTag attachments) throws Exception {
        var tag = new CompoundTag();
        if (attachments != null) tag.put("neoforge:attachments", attachments);
        var sections = new ListTag();
        for (int i = 0; i < 24; i++) sections.add(new CompoundTag());
        tag.put("sections", sections);
        if (status != null) tag.putString("Status", status);
        if (target != null) {
            var below = new CompoundTag();
            below.putString("target_status", target);
            tag.put("below_zero_retrogen", below);
        }
        tag.putInt("xPos", saysX);
        tag.putInt("zPos", z);
        var packed = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new DeflaterOutputStream(packed))) {
            NbtIo.write(tag, out);
        }
        try (var out = new RandomAccessFile(file, "rw")) {
            out.seek(sector * 4096L);
            out.writeInt(packed.size() + 1);
            out.writeByte(2);
            out.write(packed.toByteArray());
            int i = (x & 31) + (z & 31) * 32;
            out.seek(i * 4L);
            out.writeInt(sector << 8 | 1);
            out.seek(4096 + i * 4L);
            out.writeInt(time);
        }
    }

    @Test
    void aSavedChunkWasMade() throws Exception {
        save(3, 5, 2, 100, "minecraft:full");
        assertTrue(chunks.has(3, 5, 0));
        assertFalse(chunks.has(5, 3, 0));
        assertFalse(chunks.has(3 + 32, 5, 0), "no region file");
        assertFalse(chunks.has(3 - 32, 5, 0), "no region file on the other side of zero");
    }

    @Test
    void aHalfMadeChunkWasNot() throws Exception {
        save(0, 0, 2, 100, "minecraft:structure_starts");
        assertFalse(chunks.has(0, 0, 0));
        save(0, 0, 3, 200, "minecraft:full");
        assertFalse(chunks.has(0, 0, 0), "the table is read once in a tick");
        assertTrue(chunks.has(0, 0, 1));
    }

    @Test
    void aChunkOfAnOlderWorldWasMade() throws Exception {
        save(0, 0, 2, 100, null);
        assertTrue(chunks.has(0, 0, 0));
    }

    @Test
    void aFinishedChunkOfAnOlderWorldThatWaitsForItsPartBelowZeroWasMade() throws Exception {
        target = "minecraft:spawn";
        save(0, 0, 2, 100, "minecraft:empty");
        target = "heightmaps"; // saved by 1.18 or 1.19
        save(1, 0, 3, 100, "empty");
        target = "minecraft:noise";
        save(2, 0, 4, 100, "minecraft:empty");
        assertTrue(chunks.has(0, 0, 0));
        assertTrue(chunks.has(1, 0, 0));
        assertFalse(chunks.has(2, 0, 0), "it was not finished in the old world either");
    }

    @Test
    void onlyAFinishedChunkIsLoadedWithoutMakingAnything() throws Exception {
        save(0, 0, 2, 100, "minecraft:full");
        save(1, 0, 3, 100, "minecraft:initialize_light");
        save(2, 0, 4, 100, "minecraft:features");
        save(3, 0, 5, 100, null); // from before 1.18
        target = "minecraft:spawn";
        save(4, 0, 6, 100, "minecraft:empty");
        save(5, 0, 7, 100, "minecraft:full");
        var whole = new StringBuilder();
        var lit = new StringBuilder();
        for (int x = 0; x < 7; x++) {
            whole.append(chunks.whole(x, 0, 0) ? 'x' : '-');
            lit.append(chunks.lit(x, 0, 0) ? 'x' : '-');
        }
        assertEquals("x------", whole.toString());
        assertEquals("xx-----", lit.toString());
        chunks.finished(6, 0);
        assertTrue(chunks.whole(6, 0, 0) && chunks.lit(6, 0, 0), "finished in this session");
    }

    /** The generators of old mods are done with a chunk long before the game is: what they noted is saved with it. Nobody else may take it for a made one. */
    @Test
    void aChunkTheGeneratorsAreDoneWithIsPopulated() throws Exception {
        var notes = new CompoundTag();
        notes.put("legacyconnector:forge_chunk_capabilities_1122", new CompoundTag());
        var waits = notes.copy();
        waits.put("legacyconnector:late_population", new CompoundTag());
        save(file, null, 0, 0, 2, 100, "minecraft:carvers", 0, notes);
        save(file, null, 1, 0, 3, 100, "minecraft:features", 1, notes);
        save(file, null, 2, 0, 4, 100, "minecraft:features", 2, waits);
        save(file, null, 3, 0, 5, 100, "minecraft:features", 3, null);
        save(file, null, 4, 0, 6, 100, "minecraft:spawn", 4, notes);
        save(file, null, 5, 0, 7, 100, "minecraft:full", 5, notes);
        save(file, null, 6, 0, 8, 100, null, 6, null); // from before 1.18
        save(file, "minecraft:noise", 7, 0, 9, 100, "minecraft:features", 7, null); // not populated in the old world either
        var populated = new StringBuilder();
        var made = new StringBuilder();
        for (int x = 0; x < 9; x++) {
            populated.append(chunks.populated(x, 0, 0) ? 'x' : '-');
            made.append(chunks.has(x, 0, 0) ? 'x' : '-');
        }
        assertEquals("-x-xxxx--", populated.toString());
        assertEquals("-----xx--", made.toString());
        chunks.finished(8, 0);
        assertTrue(chunks.populated(8, 0, 0), "finished in this session");
    }

    @Test
    void theStateIsReadOnceForEachSave() throws Exception {
        save(0, 0, 2, 100, "minecraft:noise");
        assertFalse(chunks.has(0, 0, 0));
        try (var out = new RandomAccessFile(file, "rw")) {
            out.seek(2 * 4096L);
            out.write(new byte[64]); // read again, it could not be understood and would count as made
        }
        for (int tick = 0; tick < 3; tick++) assertFalse(chunks.has(0, 0, tick));
    }

    @Test
    void anotherChunkInItsPlaceSaysNothingOfIt() throws Exception {
        save(0, 0, 2, 100, "minecraft:noise", 17); // the game gave the place away between the look at the table and the read
        assertTrue(chunks.has(0, 0, 0));
        save(0, 0, 2, 100, "minecraft:noise");
        assertFalse(chunks.has(0, 0, 0), "that answer was not kept");
    }

    @Test
    void aFinishedChunkCountsBeforeItIsWritten() {
        assertFalse(chunks.has(-7, 9, 0));
        chunks.finished(-7, 9);
        assertTrue(chunks.has(-7, 9, 0));
    }

    @Test
    void theFilesStayAsTheyAre() throws Exception {
        save(1, 1, 2, 100, "minecraft:full");
        byte[] bytes = Files.readAllBytes(file.toPath());
        chunks.has(1, 1, 0);
        chunks.has(-1, -1, 0);
        assertArrayEquals(bytes, Files.readAllBytes(file.toPath()));
        assertEquals(1, folder.toFile().list().length, "no file is made for a region without one");
    }
}
