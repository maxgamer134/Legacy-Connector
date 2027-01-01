package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mod that makes a list of packs for a folder of its own gets the packs of that folder, as 1.12.2's constructor did. */
class OwnPackList1122Test {
    @TempDir
    Path dir;

    /** Counts how often the folder is looked through, as a mod's subclass can. */
    private static final class Counting extends ResourcePackRepository {
        private int looked;

        Counting(File folder) {
            super(folder, new File(folder, "server"), null, new MetadataSerializer(), new GameSettings());
        }

        @Override
        public void updateRepositoryEntriesAll() {
            looked++;
            super.updateRepositoryEntriesAll();
        }
    }

    private Path zip(String name, String meta) throws Exception {
        Path file = dir.resolve(name);
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(meta == null ? "readme.txt" : "pack.mcmeta"));
            zip.write((meta == null ? "nothing" : meta).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }

    private static String meta(int format, String text) {
        return "{\"pack\":{\"pack_format\":" + format + ",\"description\":\"" + text + "\"}}";
    }

    @Test
    void theFolderIsLookedThroughOnceAndItsPacksListed() throws Exception {
        zip("one.zip", meta(3, "the first"));
        zip("notes.txt", meta(3, "no zip by its name"));
        Files.createDirectories(dir.resolve("open"));
        Files.writeString(dir.resolve("open/pack.mcmeta"), meta(2, "a folder"));
        Files.createDirectories(dir.resolve("plain"));
        var list = new Counting(dir.toFile());
        assertEquals(1, list.looked);
        assertTrue(list.mcc$own());
        assertEquals(List.of("one.zip", "open"), list.getRepositoryEntriesAll().stream().map(ResourcePackRepository.Entry::getResourcePackName).sorted().toList());
        assertTrue(list.getRepositoryEntries().isEmpty(), "none is chosen");
        for (var e : list.getRepositoryEntriesAll()) {
            boolean one = e.getResourcePackName().equals("one.zip");
            assertEquals(one ? 3 : 2, e.getPackFormat());
            assertTrue(e.getTexturePackDescription().contains(one ? "the first" : "a folder"), e.getTexturePackDescription());
            assertEquals(one ? "one.zip:zip" : "open:folder", e.toString());
        }
    }

    @Test
    void aMissingFolderIsMade() {
        assertTrue(new Counting(dir.resolve("a/b").toFile()).getRepositoryEntriesAll().isEmpty());
        assertTrue(Files.isDirectory(dir.resolve("a/b")));
    }

    @Test
    void aKnownPackKeepsItsEntryAndAGoneOneLeaves() throws Exception {
        Path one = zip("one.zip", meta(3, "x"));
        var list = new Counting(dir.toFile());
        var first = list.getRepositoryEntriesAll().get(0);
        zip("two.zip", meta(3, "y"));
        list.updateRepositoryEntriesAll();
        assertEquals(2, list.getRepositoryEntriesAll().size());
        assertSame(first, list.getRepositoryEntriesAll().stream().filter(e -> e.getResourcePackName().equals("one.zip")).findFirst().orElseThrow());
        list.setRepositories(List.of(first));
        assertEquals(List.of(first), list.getRepositoryEntries());
        Files.delete(one); // possible only when the list keeps no file open
        list.updateRepositoryEntriesAll();
        assertEquals(List.of("two.zip"), list.getRepositoryEntriesAll().stream().map(ResourcePackRepository.Entry::getResourcePackName).toList());
    }
}
