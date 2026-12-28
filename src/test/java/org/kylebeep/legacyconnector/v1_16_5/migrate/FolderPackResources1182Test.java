package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1.18's folder pack reads (the members legacy mixins of FolderPackResources inject into and shadow): the depth-limited listing filters file names
 * and leaves .mcmeta files out, the 1.19.2 listing and 1.21.1's reads go through it, and a path outside the pack is no file of it.
 */
class FolderPackResources1182Test {
    @TempDir
    Path dir;

    private void write(String path) throws IOException {
        Path f = dir.resolve(path);
        Files.createDirectories(f.getParent());
        Files.writeString(f, path);
    }

    @Test
    void theOldListingIsWhat1211Reads() throws IOException {
        write("assets/ns/things/a.txt");
        write("assets/ns/things/deep/b.json");
        write("assets/ns/things/a.txt.mcmeta");
        FolderPackResources1165 pack = new FolderPackResources1165(dir.toFile());
        Set<String> all = new TreeSet<>();
        for (Identifier id : pack.getResources(PackType.CLIENT_RESOURCES, "ns", "things", Integer.MAX_VALUE, name -> true)) all.add(id.toString());
        assertEquals(Set.of("ns:things/a.txt", "ns:things/deep/b.json"), all);
        assertEquals(List.of("ns:things/a.txt"), pack.getResources(PackType.CLIENT_RESOURCES, "ns", "things", 0, name -> true).stream().map(Object::toString).toList());
        assertEquals(1, pack.getResources(PackType.CLIENT_RESOURCES, "ns", "things", Integer.MAX_VALUE, name -> name.endsWith(".json")).size());
        List<String> listed = new ArrayList<>();
        pack.listResources(PackType.CLIENT_RESOURCES, "ns", "things", (id, io) -> listed.add(id.toString()));
        assertEquals(all, new TreeSet<>(listed));
        assertTrue(pack.hasResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("ns", "things/a.txt")));
        assertFalse(pack.hasResource("../outside.txt"));
    }
}
