package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Forge 1.19.2-1.20.1's path pack read every file through {@code resolve(paths)}, and 1.19.2's through {@code getResource(name)}: a mod's subclass that
 * maps paths there (a pack inside an archive) or wraps the stream is read through them on 1.21.1 too; a plain pack keeps 1.21.1's own reads.
 */
class LegacyPathPackReads1192Test {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("gun", "data/a.json");

    private static String read(IoSupplier<InputStream> supplier) throws IOException {
        try (InputStream in = supplier.get()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    /** A pack whose files live in another folder than its source: it maps every path there, as a pack over an archive does. */
    static final class MappedPack extends PathPackResources {
        private final Path real;

        MappedPack(Path source, Path real) {
            super("mapped", source);
            this.real = real;
        }

        @Override
        public Path resolve(String... paths) {
            Path p = real;
            for (String s : paths) p = p.resolve(s);
            return p;
        }
    }

    /** A pack that wraps 1.19.2's stream read, as a mod decorating its files does. */
    static final class WrappingPack extends PathPackResources {
        WrappingPack(Path source) {
            super("wrapping", source);
        }

        @Override
        public InputStream getResource(String name) throws IOException {
            String text = new String(super.getResource(name).readAllBytes(), StandardCharsets.UTF_8);
            return new java.io.ByteArrayInputStream(("wrapped " + text).getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void aSubclassMappingPathsIsReadThroughIt(@TempDir Path dir) throws Exception {
        Path source = dir.resolve("empty");
        Files.createDirectories(source);
        Path real = dir.resolve("real");
        write(real.resolve("assets/gun/data/a.json"), "mapped");
        write(real.resolve("assets/gun/data/b/c.json"), "deep");
        write(real.resolve("assets/gun/data/b/c.json.mcmeta"), "{}");
        write(real.resolve("pack.mcmeta"), "{}");
        try (MappedPack pack = new MappedPack(source, real)) {
            assertEquals("mapped", read(pack.getResource(PackType.CLIENT_RESOURCES, ID)));
            assertNull(pack.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("gun", "none.json")));
            assertNotNull(pack.getRootResource("pack.mcmeta"));
            assertEquals(Set.of("gun"), pack.getNamespaces(PackType.CLIENT_RESOURCES));
            List<String> listed = new ArrayList<>();
            pack.listResources(PackType.CLIENT_RESOURCES, "gun", "data", (id, in) -> listed.add(id.toString()));
            listed.sort(null);
            assertEquals(List.of("gun:data/a.json", "gun:data/b/c.json"), listed);
        }
    }

    @Test
    void aSubclassWrappingTheStreamReadIsReadThroughIt(@TempDir Path source) throws Exception {
        write(source.resolve("assets/gun/data/a.json"), "plain");
        try (WrappingPack pack = new WrappingPack(source)) {
            assertEquals("wrapped plain", read(pack.getResource(PackType.CLIENT_RESOURCES, ID)));
        }
    }

    @Test
    void aPlainPackKeepsTheModernReads(@TempDir Path source) throws Exception {
        write(source.resolve("assets/gun/data/a.json"), "plain");
        try (PathPackResources pack = new PathPackResources("plain", source)) {
            assertEquals("plain", read(pack.getResource(PackType.CLIENT_RESOURCES, ID)));
            assertTrue(pack.getNamespaces(PackType.CLIENT_RESOURCES).contains("gun"));
        }
    }
}
